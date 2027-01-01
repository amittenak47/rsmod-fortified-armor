package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.min
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Surface
import org.rsmod.api.type.updater.fortified.Vec

/**
 * A boss in the middle of the shield first, then a band above it, then one below it. Something
 * small only gets a low boss, like a book, and things like orbs get nothing at all.
 */
internal object ShieldPlates : PieceShape {
    /** A place on the shield, with the distance to it. */
    private class Place(val x: Double, val y: Double, val lift: Double)

    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        val side = outside(wearer)
        if (side.area < SMALLEST_AREA) {
            return
        }
        val isSmall = side.area < SMALLEST_AREA_FOR_BANDS
        val extent = side.extent()
        val width = extent.columns.count()
        val height = extent.rows.count()
        val middleY = extent.middleY
        addBoss(side, extent.middleX, middleY, width, isSmall)
        if (plates > 1 && !isSmall) {
            addBand(side, extent, middleY - height * 0.36, middleY - height * 0.24)
        }
        if (plates > 2 && !isSmall) {
            addBand(side, extent, middleY + height * 0.17, middleY + height * 0.28)
        }
    }

    /** Most shields are held so that they look to the left, and some look to the front. */
    private fun outside(wearer: Wearer): Surface =
        listOf(Surface.View.Left to 1.6, Surface.View.Front to 1.0, Surface.View.Right to 1.0)
            .map { (view, weight) -> wearer.piece.surface(view) to weight }
            .maxBy { (side, weight) -> side.area * weight }
            .first

    private fun PlateMesh.addBoss(
        side: Surface,
        middleX: Double,
        middleY: Double,
        width: Int,
        isSmall: Boolean,
    ) {
        val size = min(13.0, width * 0.2) * (if (isSmall) 1.3 else 1.0)
        // The distance to the shield at the edge, above and below the middle, and in the middle.
        val (edge, ridge, middle) = if (isSmall) listOf(1.2, 1.6, 3.0) else listOf(1.6, 2.4, 6.5)
        val between = edge + 0.4 * (ridge - edge)
        fun place(x: Double, y: Double, lift: Double) =
            Place(middleX + x * size, middleY + y * size * 1.1, lift)
        val grid =
            addPanel(
                side,
                listOf(
                    listOf(
                        place(-1.0, -0.8, edge),
                        place(0.0, -1.1, ridge),
                        place(1.0, -0.8, edge),
                    ),
                    listOf(
                        place(-1.05, 0.2, between),
                        place(0.0, 0.0, middle),
                        place(1.05, 0.2, between),
                    ),
                    listOf(place(-0.6, 0.9, edge), place(0.0, 1.25, ridge), place(0.6, 0.9, edge)),
                ),
            )
        if (grid != null) {
            stud(grid[1][1], side.outward, Joints.SHIELD, LAST_PRIORITY, 2.0, 1.5)
        }
    }

    private fun PlateMesh.addBand(
        side: Surface,
        extent: Surface.Extent,
        top: Double,
        bottom: Double,
    ) {
        val columns =
            if (extent.columns.count() < 135) {
                listOf(-1.0, -0.5, 0.0, 0.5, 1.0)
            } else {
                listOf(-1.0, -0.667, -0.333, 0.0, 0.333, 0.667, 1.0)
            }
        val rows = listOf(top to 1.6, (top + bottom) / 2 to 3.0, bottom to 1.6)
        val places =
            rows.map { (y, lift) ->
                val covered = side.columnsAt(y) ?: extent.columns
                val middle = (covered.first + covered.last) / 2.0
                val reach = (covered.last - covered.first) * 0.45
                columns.map { Place(middle + reach * it, y, lift) }
            }
        val row = addPanel(side, places)?.get(1)
        if (row != null) {
            for (end in listOf(row.first(), row.last())) {
                // A little away from the end of the band.
                val point = end * 0.82 + row[row.size / 2] * 0.18
                stud(point, side.outward, Joints.SHIELD, LAST_PRIORITY, 1.8, 1.5)
            }
        }
    }

    /** Adds nothing where most of the shield is open, because it would hang in the air. */
    private fun PlateMesh.addPanel(side: Surface, rows: List<List<Place>>): List<List<Vec>>? {
        val depths = rows.map { row -> row.map { side.closest(it.x, it.y, distance = 1.0) } }
        val known = depths.flatten().filterNotNull()
        if (known.size * 10 < 6 * rows.sumOf { it.size }) {
            return null
        }
        val grid =
            rows.zip(depths) { row, rowDepths ->
                val closest = rowDepths.filterNotNull().minOrNull() ?: known.min()
                row.zip(rowDepths) { place, depth ->
                    side.point(place.x, place.y, (depth ?: closest) - place.lift)
                }
            }
        slab(grid, { side.outward }, label(Joints.SHIELD), LAST_PRIORITY)
        return grid
    }

    /** Counted in whole places of the side that is looked at. */
    private const val SMALLEST_AREA = 1_000
    private const val SMALLEST_AREA_FOR_BANDS = 2_000
}
