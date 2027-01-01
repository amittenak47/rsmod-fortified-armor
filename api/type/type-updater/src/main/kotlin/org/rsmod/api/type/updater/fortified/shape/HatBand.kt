package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.max
import kotlin.math.min
import org.rsmod.api.type.updater.fortified.Limb
import org.rsmod.api.type.updater.fortified.Vec

/**
 * Finds where a band fits on something that is worn on the head. That is normally on the forehead.
 * It goes higher if there is a brim or the hat is wide there, and a little lower if the hat does
 * not reach down that far.
 */
internal class HatBand(private val wearer: Wearer) {
    private val normalHeight = if (wearer.isWoman) -191.5 else -194.5

    /** The head, which is farther back on a woman. */
    val head: Limb =
        wearer.piece.limb(
            Limb.Place(
                x = 0.0,
                z = if (wearer.isWoman) -4.0 else -7.0,
                side = 1.0,
                farthest = 30.0,
                bare = 11.0,
            )
        )

    /** The height of the middle of the band. */
    val height: Double = findHeight()

    /** How wide the hat is there. */
    val radius: Double = radiusAt(height)

    /** If the band had to move up. This is the case for hoods, and for hats with a brim. */
    val isHigh: Boolean = height < normalHeight

    val priority: Int

    /** Some hats are drawn late, so that plates have to be farther away from them. */
    private val extraLift: Double

    init {
        val piece = wearer.piece
        val late =
            piece.triangles.count { triangle ->
                val (first, second, third) = triangle.corners.map { it.y }
                val middle = (first + second + third) / 3
                middle > height - 6 && middle < height + 8 && triangle.priority > NORMAL_PRIORITY
            }
        val isLate = late >= 4
        priority = if (isLate) NORMAL_PRIORITY + 1 else NORMAL_PRIORITY
        extraLift = if (isLate) 1.4 else 0.0
    }

    private fun findHeight(): Double {
        // Some helmets end above the forehead, or only have a spike there.
        val lower =
            listOf(0.0, 1.5, 3.0, 4.5, 6.0)
                .map { normalHeight + it }
                .firstOrNull { coveredAt(it) >= 8 && radiusAt(it) >= 7.5 }
        var height = lower ?: normalHeight
        while (height > -209 && (radiusAt(height) > 20 || radiusAt(height + 5) > 23)) {
            height -= 1.5
        }
        return height
    }

    /** Returns the radius that the hat stays under in half of all directions. */
    fun radiusAt(y: Double): Double {
        val distances = AROUND.map { head.distance(it, y) }.sorted()
        return (distances[4] + distances[5]) / 2
    }

    /** Returns in how many of ten directions the hat covers the head. */
    fun coveredAt(y: Double): Int = AROUND.count { head.measure(it, y) > 0 }

    /** Returns `true` if the hat stands out behind the head, so nothing can hang down there. */
    fun hasBrim(width: Double = 9.0): Boolean =
        listOf(6.0, 9.0, 12.0).any { down ->
            val behind = listOf(144.0, 180.0, 216.0).map { head.distance(it, height + down) }
            behind.sorted()[1] > radius + width
        }

    /** Spikes and flaps of the hat do not pull a band out of its round shape. */
    private fun roundDistance(degrees: Double, down: Double, widest: Double): Double {
        val distance = head.distance(degrees, height + down)
        return min(max(distance, radius * 0.8), radius * widest + 1)
    }

    /**
     * Returns the points of one row of a band.
     *
     * @param down the height below the middle of the band.
     * @param widest how much wider than the hat it can be, where `1.0` is the normal width.
     */
    fun row(
        angles: List<Double>,
        down: Double,
        lift: Double,
        bumps: List<Limb.Bump> = emptyList(),
        widest: Double = 1.3,
    ): List<Vec> =
        angles.mapIndexed { column, angle ->
            val bump = bumps.getOrNull(column) ?: NO_BUMP
            val distance = roundDistance(angle, down, widest) + lift + extraLift + bump.out
            head.point(angle, height + down + bump.down, distance)
        }

    /**
     * Returns the points of the upper edge of a band. It closes over the hat, so that the band
     * never stands out like a crown.
     */
    fun topRow(angles: List<Double>, down: Double, lift: Double = 0.0): List<Vec> =
        angles.map { angle ->
            val reach = head.reach(angle, height + down)
            val band = roundDistance(angle, down = 0.0, widest = 1.3)
            val edge = if (reach > 0) min(reach, band - 0.5) else band * 0.75
            head.point(angle, height + down, edge + 0.3 + extraLift + lift)
        }

    /**
     * Returns the points of one row that lies right on the hat, also where that is not round.
     *
     * @param farthest how far out the row can be at most, without its [lift].
     */
    fun looseRow(
        angles: List<Double>,
        down: Double,
        lift: Double,
        tip: (column: Int) -> Double = { 0.0 },
        farthest: Double = Double.MAX_VALUE,
        area: Double = 2.0,
    ): List<Vec> =
        angles.mapIndexed { column, angle ->
            val distance = min(head.distance(angle, height + down, area), farthest)
            head.point(angle, height + down + tip(column), distance + lift + extraLift)
        }

    companion object {
        /** Ten directions all around the head. */
        val AROUND: List<Double> = circle(step = 36)

        private const val NORMAL_PRIORITY = 8

        private val NO_BUMP = Limb.Bump(0.0)
    }
}
