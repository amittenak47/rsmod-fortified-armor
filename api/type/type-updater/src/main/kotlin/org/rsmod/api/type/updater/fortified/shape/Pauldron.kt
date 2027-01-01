package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMath
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Vec

/**
 * A raised plate over the shoulder, with an edge that stands up at the neck. It also covers the
 * back of the shoulder, where players see themselves most of the time.
 *
 * @property bulk how far it stands out from the armor, where `1.0` is for the thickest ones.
 * @property size how much of the shoulder it covers, where `1.0` is all of it.
 * @property isFine if it has more faces and is also closed on the inside.
 */
internal class Pauldron(
    private val bulk: Double = 1.0,
    private val size: Double = 1.0,
    private val isFine: Boolean = true,
    private val hasStuds: Boolean = true,
    private val material: Material = Material.METAL,
) {
    private val isFull = size == 1.0

    /** From the front to the back, where `1.0` is the back of the arm. */
    private val columns =
        if (isFine) {
            listOf(-1.0, -0.72, -0.38, 0.0, 0.4, 0.78, 1.06, 1.3)
        } else {
            listOf(-1.0, -0.5, 0.0, 0.5, 1.0, 1.3)
        }

    private val rows = if (isFine) Row.entries else Row.entries - Row.Inner

    /**
     * The rows from the neck to the arm. All but the last two lie on top of the shoulder.
     *
     * @property droop how far the front and the back hang down.
     * @property smallDroop is added to that for plates that do not cover the whole shoulder.
     * @property depth how far the row reaches to the front and the back.
     * @property backPull how far the part behind the arm is pulled in to the body.
     * @property backDroop how far the part behind the arm hangs down.
     * @property backDepth how much farther back the part behind the arm is.
     */
    private enum class Row(
        val droop: Double,
        val smallDroop: Double,
        val depth: Double,
        val backPull: Double,
        val backDroop: Double,
        val backDepth: Double,
    ) {
        Edge(0.7, 0.0, 1.02, 0.0, 3.5, 0.0),
        Inner(0.8, 0.0, 1.05, 0.0, 3.5, 0.6),
        Top(0.9, 0.0, 1.07, 0.25, 3.0, 1.8),
        Outer(0.7, -0.12, 1.07, 0.42, 3.0, 2.6),
        Side(0.15, -0.1, 1.05, 0.44, 3.5, 2.4),
        Bottom(-0.45, 0.42, 1.0, 0.40, 4.5, 1.0),
    }

    /** How far the armor reaches at the shoulder. */
    private class Reach(val out: Double, val top: Double, val front: Double, val back: Double)

    /** A few loose points do not count, like spikes. */
    private fun measure(wearer: Wearer, side: BodySide): Reach {
        val points =
            wearer.piece.usedPoints.filter { it.x * side.sign > 15 && it.y > -182 && it.y < -142 }
        if (points.size < 4) {
            return Reach(34 - wearer.armsIn, -164 + 1.5 * wearer.armsDown, -10.0, 10.0)
        }
        val depths = points.map { it.z }.sorted()
        return Reach(
            out = PlateMath.share(points.map { it.x * side.sign }.sorted(), 0.92),
            top = PlateMath.share(points.map { it.y }.sorted(), 0.08),
            front = PlateMath.share(depths, 0.06),
            back = PlateMath.share(depths, 0.94),
        )
    }

    /** Adds the plate for one shoulder to the [mesh]. */
    fun draw(mesh: PlateMesh, wearer: Wearer, side: BodySide) {
        val reach = measure(wearer, side)
        val armsIn = wearer.armsIn
        val lower = 1.5 * wearer.armsDown
        val armorOut = min(max(reach.out, 31 - armsIn), 44 - 0.6 * armsIn)
        val armorTop = max(min(reach.top, -163 + lower), -176 + lower)
        val middleZ = (reach.front + reach.back) / 2
        val halfDepth = min(max((reach.back - reach.front) / 2, 11.0), 19.0) + 2.5 * bulk
        val depth = (halfDepth + 1) * (1 - (1 - size) * 0.35)

        // The middle of the joint, which everything is bent around.
        val jointX = 18 - 0.6 * armsIn
        val jointY = lower - 146 - (1 - size) * 17

        val top = armorTop - 3.4 * bulk - 1
        val out = armorOut + 4.5 * bulk
        val edge = 12 + (1 - size) * 14 - 0.4 * armsIn
        val middle = 26 - 0.8 * armsIn
        // Where each row is when it is seen from the front: how far out, and the height.
        val profile =
            mapOf(
                Row.Edge to (edge to top - 2.5 + (1 - size) * 3),
                Row.Inner to (edge + (middle - edge) * 0.5 to top - 1.2),
                Row.Top to (middle to top + 0.6),
                Row.Outer to (0.3 * middle + 0.7 * out to top + 6),
                Row.Side to (out + 0.6 to (top + jointY) / 2 + 2),
                Row.Bottom to (out + 1.6 to jointY + 1),
            )

        fun point(row: Row, column: Double): Vec {
            val (x, y) = profile.getValue(row)
            val bow = PlateMath.pow(min(abs(column), 1.0), 2.2)
            val droop = bow * 8
            // Goes from 0 to 1 over the part behind the arm.
            val behind = max(column - 0.78, 0.0) / 0.52
            val pull = 0.24 * bow + behind * row.backPull
            val height =
                y +
                    droop * row.droop +
                    behind * row.backDroop * (if (isFull) 1.0 else 0.55) +
                    (if (isFull) 0.0 else row.smallDroop * droop)
            return Vec(
                side.sign * (x - max(x - jointX, 0.0) * pull),
                height,
                middleZ + min(column, 1.0) * depth * row.depth + behind * row.backDepth,
            )
        }

        fun outward(point: Vec): Vec =
            Vec(point.x - side.sign * 15, point.y - (jointY + 4), (point.z - middleZ) * 0.8)

        val grid = rows.map { row -> columns.map { point(row, it) } }
        mesh.slab(
            grid = grid,
            outward = ::outward,
            labels = label(side.upperArm),
            priority = ARM_PRIORITY,
            material = material,
            back = if (isFine) 1 else 0,
        )
        if (hasStuds) {
            val (upper, lowerRow) = grid.takeLast(3)
            for (column in listOf(1, columns.size - 3)) {
                val place = Vec.middle(upper[column], lowerRow[column])
                mesh.stud(place, outward(place), side.upperArm, LAST_PRIORITY, 1.9, 1.5)
            }
        }
    }
}
