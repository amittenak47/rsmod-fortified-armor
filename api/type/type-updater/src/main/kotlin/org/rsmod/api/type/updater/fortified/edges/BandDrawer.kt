package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE

/** Draws bands on places where the armor has no edge, by looking at it from the outside. */
internal class BandDrawer(private val surface: ArmorSurface) {
    /**
     * The band goes through the place where this line first meets the armor.
     *
     * @property width how wide the band is there.
     */
    class Ray(val from: Vec, val direction: Vec, val width: Double)

    /**
     * @property calmness how much of the band is on the same sheet.
     * @property onLongSkirt how many of its points are on a skirt that hides the legs.
     */
    class Drawn(val band: EdgeBand, val calmness: Double, val onLongSkirt: Int)

    /** @param sheets the numbers of all sheets that can become metal for this band. */
    fun draw(rays: List<Ray>, plate: Int, zone: BandZone, sheets: List<Int>, side: Int = 0): Drawn {
        val hits = rays.map { surface.shape.hit(it.from, it.direction.unit()) }
        val onPlain = hits.map { hit -> hit?.takeIf { surface.isPlain(it.face) } }
        val cells =
            rays.indices.drop(1).mapNotNull { i ->
                val from = onPlain[i - 1]?.place ?: return@mapNotNull null
                val to = onPlain[i]?.place ?: return@mapNotNull null
                EdgeBand.Cell(from, to, rays[i - 1].width, rays[i].width).takeIf {
                    it.length < LONGEST_GAP
                }
            }
        val length = cells.fold(0.0) { sum, cell -> sum + cell.length }
        val own = hits.map { if (it == null) NONE else surface.sheetOf[it.face] }
        val largest = own.filter { it != NONE }.groupingBy { it }.eachCount().values.maxOrNull()
        val band =
            EdgeBand(
                plate = plate,
                zone = zone,
                sheets = sheets,
                cells = cells,
                middle =
                    if (cells.isEmpty()) Vec.ZERO
                    else cells.map { it.from }.sum() / cells.size.toDouble(),
                width = rays.maxOf { it.width },
                length = length,
                visible = if (cells.isEmpty()) 0.0 else visibleShare(onPlain.filterNotNull()),
                side = side,
                isMade = true,
            )
        band.score = band.width * band.length
        return Drawn(
            band = band,
            calmness = (largest ?: 0) / own.size.toDouble(),
            onLongSkirt = own.count { surface.sheets[it]?.isLongSkirt == true },
        )
    }

    /**
     * Returns where a sheet ends, by looking at it from each of the [directions]. There is no
     * number for the ones where it is not found.
     *
     * @param heights what to try, beginning at the lowest place.
     * @param mostDownward faces that look further down than this are below the end.
     */
    fun ends(
        sheet: Int,
        middle: Vec,
        directions: List<Vec>,
        heights: List<Double>,
        mostDownward: Double,
    ): List<Double> =
        directions.mapNotNull { direction ->
            val from = middle + direction * DISTANCE
            heights.firstOrNull { y ->
                val hit = surface.shape.hit(from.copy(y = y), -direction)
                hit != null &&
                    surface.sheetOf[hit.face] == sheet &&
                    surface.faces.normals[hit.face].y < mostDownward
            }
        }

    private fun visibleShare(hits: List<ArmorShape.Hit>): Double {
        val seen =
            surface.sides.seen(
                points = hits.map { it.place },
                normals = hits.map { surface.faces.normals[it.face] },
            )
        return seen.count { it > 0.5 } / seen.size.toDouble()
    }

    companion object {
        /** Lines start so far away from the armor. */
        const val DISTANCE: Double = 60.0
        val TO_BACK: Vec = Vec(0.0, 0.0, 1.0)
        val TO_FRONT: Vec = Vec(0.0, 0.0, -1.0)

        /** Bands do not go over gaps that are larger than this. */
        private const val LONGEST_GAP = 14.0
    }
}
