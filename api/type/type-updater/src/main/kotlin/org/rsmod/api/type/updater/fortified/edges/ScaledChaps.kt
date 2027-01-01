package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.DISTANCE
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.TO_BACK
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Ray
import org.rsmod.api.type.updater.fortified.edges.EdgeBand.Companion.HAS_OWN_LIMIT

/**
 * Chaps with scales are a hide without any edge. Metal frames the large scale on each knee like a
 * stone: its upper edge comes first, and its lower edge with the last plate. With the second plate
 * there is an edge over the hips, from the waist in front down to the side.
 */
internal class ScaledChaps(private val design: ArmorDesign) {
    private val surface = design.surface
    private val shape = surface.shape
    private val faces = surface.faces
    private val drawer = BandDrawer(surface)
    private val sheets = surface.sheets.keys.sorted()

    /**
     * A point that a band goes through.
     *
     * @property across for points that are seen from the front how far they are from the middle of
     *   the body, and for all others how far they are from its front.
     */
    private class Point(val view: View, val across: Double, val down: Double)

    private enum class View {
        Front,
        Outside,
        Inside,
    }

    fun create(): List<EdgeBand> {
        val stone = findStone()
        design.framedScales = stone
        val corners =
            if (stone.isEmpty()) USUAL_STONE
            else stone.flatMap { face -> faces.placesOf[face].map { faces.places[it].y } }
        val top = corners.min()
        val low = corners.max()
        val (start, end) = span(top + 5)
        // On the thinner legs of women the frame is flatter, or its sides would touch.
        val flat = if (end - start < 12.5) 4.5 else 0.0
        return line(1, BandZone.Knee, 2.2, frame(top - 2.9 - flat / 6, top + 6 - flat)) +
            line(3, BandZone.Shin, 2.1, frame(low + 2.9, top + 9 - flat / 3)) +
            line(2, BandZone.Hip, 2.9, hip())
    }

    /** Returns all scales that belong to the large ones on the knees. */
    private fun findStone(): Set<Int> {
        var stone =
            (0 until faces.count)
                .filter {
                    val down = faces.middles[it].y
                    shape.scaleOn[it] != NONE &&
                        faces.normals[it].z < -0.8 &&
                        down > -58 &&
                        down < -36 &&
                        faces.areas[it] > 15
                }
                .toSet()
        repeat(ROUNDS) {
            val around = stone.flatMap { surface.neighbours[it].toList() }
            stone = stone + around.filter { it != NONE && shape.scaleOn[it] != NONE }
        }
        return stone.toSortedSet()
    }

    /** Returns from where to where one leg goes at a height, seen from the front. */
    private fun span(down: Double): Pair<Double, Double> {
        val onLeg =
            ACROSS.filter { across ->
                val hit = shape.hit(Vec(-across, down, -DISTANCE), TO_BACK)
                hit != null && surface.isPlain(hit.face) && faces.normals[hit.face].z < -0.6
            }
        return if (onLeg.isEmpty()) USUAL_SPAN else onLeg.first() to onLeg.last()
    }

    /** Over the front like a gable, and a little way around both corners of the leg. */
    private fun frame(edge: Double, end: Double): List<Point> {
        val front =
            EdgeMath.steps(-1.0, 1.0, count = 9).map { t ->
                val down = edge + (end - edge) * maxOf(0.0, abs(t) - 0.3) / 0.7
                val (a, b) = span(down)
                Point(View.Front, (a + b) / 2 + t * (b - a) / 2, down)
            }
        return listOf(Point(View.Inside, -5.0, end)) +
            front +
            listOf(Point(View.Outside, -5.0, end), Point(View.Outside, -1.0, end))
    }

    private fun hip(): List<Point> {
        val front =
            listOf(0.08, 0.25, 0.42, 0.58, 0.71, 0.83, 1.0).map { t ->
                val down = -103 + 18 * t
                Point(View.Front, 4 + t * (span(down).second - 4), down)
            }
        val side = listOf(-7.0 to -83.5, -3.0 to -81.5, 1.0 to -81.0, 5.0 to -82.0, 8.0 to -83.5)
        return front + side.map { (across, down) -> Point(View.Outside, across, down) }
    }

    private fun line(
        plate: Int,
        zone: BandZone,
        width: Double,
        points: List<Point>,
    ): List<EdgeBand> {
        val last = points.lastIndex
        val widths =
            points.indices.map { width * minOf(1.0, 0.7 + 2.0 * minOf(it, last - it) / last) }
        val (right, left) =
            listOf(-1, 1).map { side ->
                val rays = points.zip(widths).map { (point, own) -> ray(point, own, side) }
                val band = drawer.draw(rays, plate, zone, sheets, side).band
                band.cells = band.cells.map(::withWidthAsLimit)
                band.widest = HAS_OWN_LIMIT
                band
            }
        return EdgeBand.pair(right, left)
    }

    private fun ray(point: Point, width: Double, side: Int): Ray {
        val (across, down) = point.across to point.down
        return when (point.view) {
            View.Front -> Ray(Vec(side * across, down, -DISTANCE), TO_BACK, width)
            View.Outside ->
                Ray(Vec(side * DISTANCE, down, across), Vec(-side.toDouble(), 0.0, 0.0), width)
            View.Inside -> Ray(Vec(0.0, down, across), Vec(side.toDouble(), 0.0, 0.0), width)
        }
    }

    /** The width is the same with every number of plates, as the lines are so close together. */
    private fun withWidthAsLimit(cell: EdgeBand.Cell): EdgeBand.Cell =
        EdgeBand.Cell(
            from = cell.from,
            to = cell.to,
            fromWidth = 1.4 * cell.fromWidth,
            toWidth = 1.4 * cell.toWidth,
            fromLimit = cell.fromWidth,
            toLimit = cell.toWidth,
        )

    private companion object {
        /** How many scales the large one on the knee can have next to it in each direction. */
        const val ROUNDS = 3
        val ACROSS = List(41) { 0.5 + 0.5 * it }

        /** If nothing is found, these are the upper and lower end of the scale, and the leg. */
        val USUAL_STONE = listOf(-56.0, -35.0)
        val USUAL_SPAN = 1.0 to 17.0
    }
}
