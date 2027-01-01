package org.rsmod.api.type.updater.fortified

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Measures how far the worn models reach out of a limb, at every height and in every direction.
 * Directions are in degrees: 0 is to the front, and 90 is away from the middle of the body.
 */
internal class Limb(piece: WornPiece, private val place: Place) {
    /**
     * @property x the middle of the limb.
     * @property side `-1.0` for limbs on the right of the player, and otherwise `1.0`.
     * @property farthest anything farther out than this does not belong to the limb.
     * @property bare how far out the limb itself is. This is used where nothing is worn on it.
     * @property labels only faces with two corners on these joints count, so that an arm is never
     *   measured up to the belly next to it. All faces count if this is empty.
     */
    data class Place(
        val x: Double,
        val z: Double,
        val side: Double,
        val farthest: Double = 20.0,
        val bare: Double = 6.0,
        val labels: Set<Int> = emptySet(),
    )

    private class Line(val x: Double, val z: Double, val toX: Double, val toZ: Double)

    private val triangles =
        piece.triangles.filter { triangle ->
            place.labels.isEmpty() || triangle.labels.count { it in place.labels } >= 2
        }

    private val lines = HashMap<Double, List<Line>>()
    private val measured = HashMap<Pair<Int, Double>, Double>()

    /** Returns the distance at the [height], or zero if nothing is worn there. */
    fun measure(degrees: Double, height: Double): Double {
        val angle = Math.floorMod(PlateMath.round(degrees), 360)
        val level = PlateMath.round(height * 2) / 2.0
        return measured.getOrPut(angle to level) { measure(angle, level) }
    }

    private fun measure(angle: Int, level: Double): Double {
        val sin = PlateMath.sin(angle.toDouble())
        val outX = place.side * sin
        val outZ = -PlateMath.cos(angle.toDouble())
        // Never past the middle of the body, where the other leg is.
        val isInward = place.x != 0.0 && sin < -0.05
        val middle = if (isInward) (abs(place.x) - 1) / -sin else place.farthest
        val farthest = min(place.farthest, middle)
        var best = 0.0
        for (line in lines.getOrPut(level) { linesAt(level) }) {
            val turn = outX * line.toZ - outZ * line.toX
            if (abs(turn) < 1e-9) {
                continue
            }
            val distance = (line.x * line.toZ - line.z * line.toX) / turn
            val share = (line.x * outZ - line.z * outX) / turn
            if (share in -1e-6..1 + 1e-6 && best < distance && distance < farthest) {
                best = distance
            }
        }
        return best
    }

    /** Returns the lines in which the worn faces cross this height, from the middle of the limb. */
    private fun linesAt(height: Double): List<Line> =
        triangles.mapNotNull { triangle ->
            val corners = triangle.corners
            if (corners.minOf { it.y } > height || corners.maxOf { it.y } < height) {
                return@mapNotNull null
            }
            val crossings = ArrayList<Pair<Double, Double>>(3)
            for (i in corners.indices) {
                val from = corners[i]
                val to = corners[(i + 1) % 3]
                if ((from.y - height) * (to.y - height) <= 0 && from.y != to.y) {
                    val share = (height - from.y) / (to.y - from.y)
                    val x = from.x + (to.x - from.x) * share - place.x
                    val z = from.z + (to.z - from.z) * share - place.z
                    crossings += x to z
                }
            }
            if (crossings.size < 2) {
                return@mapNotNull null
            }
            val (x, z) = crossings.first()
            val end =
                crossings.drop(1).maxBy { (endX, endZ) ->
                    (endX - x) * (endX - x) + (endZ - z) * (endZ - z)
                }
            if (end.first == x && end.second == z) {
                return@mapNotNull null
            }
            Line(x, z, end.first - x, end.second - z)
        }

    /** Returns the largest distance in a small area, or zero if nothing is worn there. */
    fun reach(degrees: Double, height: Double, area: Double = 2.0): Double {
        var largest = 0.0
        for (angle in listOf(degrees - 10, degrees, degrees + 10)) {
            for (level in listOf(height - area, height, height + area)) {
                largest = max(largest, measure(angle, level))
            }
        }
        return largest
    }

    /** Returns how far out a plate has to be at least, so that nothing sticks through it. */
    fun distance(degrees: Double, height: Double, area: Double = 2.0): Double {
        val reach = reach(degrees, height, area)
        return if (reach > 0) reach else place.bare
    }

    fun point(degrees: Double, height: Double, distance: Double): Vec =
        Vec(
            place.x + place.side * PlateMath.sin(degrees) * distance,
            height,
            place.z - PlateMath.cos(degrees) * distance,
        )

    fun outward(point: Vec): Vec = Vec(point.x - place.x, 0.0, point.z - place.z)

    /**
     * One row of a plate around a limb.
     *
     * @property lift the distance between the plate and the armor.
     * @property bumps moves the points of single columns out and down.
     */
    class Row(val height: Double, val lift: Double, val bumps: List<Bump> = emptyList())

    class Bump(val out: Double, val down: Double = 0.0)

    /** Returns the grid of a plate that lies around the limb, with a column for each angle. */
    fun wrap(angles: List<Double>, rows: List<Row>): List<List<Vec>> =
        rows.map { row ->
            angles.mapIndexed { column, angle ->
                val bump = row.bumps.getOrNull(column)
                val distance = distance(angle, row.height) + row.lift + (bump?.out ?: 0.0)
                point(angle, row.height + (bump?.down ?: 0.0), distance)
            }
        }
}
