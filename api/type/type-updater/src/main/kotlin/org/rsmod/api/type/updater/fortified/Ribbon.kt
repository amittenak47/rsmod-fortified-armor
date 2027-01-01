package org.rsmod.api.type.updater.fortified

import kotlin.math.max
import kotlin.math.sqrt

/** Returns the point over the body at this place, where `lift` is the distance to the armor. */
internal typealias OverBody = (across: Double, down: Double, lift: Double) -> Vec

internal object Ribbon {
    /**
     * Returns the grid of a slim line that lies on the body along a [path]. It should be used with
     * [Rims] on the long sides only.
     *
     * @param width the distance from the middle to each side.
     * @param step how long each part of the line is, so that it can follow the body.
     */
    fun grid(
        path: List<Pair<Double, Double>>,
        width: Double,
        overBody: OverBody,
        lift: Double = 1.0,
        step: Double = 4.5,
    ): List<List<Vec>> {
        val points = ArrayList<Pair<Double, Double>>()
        points += path.first()
        for ((from, to) in path.zipWithNext()) {
            val x = to.first - from.first
            val y = to.second - from.second
            val parts = max(1, PlateMath.round(sqrt(x * x + y * y) / step))
            for (i in 1..parts) {
                points += (from.first + x * i / parts) to (from.second + y * i / parts)
            }
        }
        return points.mapIndexed { index, (x, y) ->
            val from = points[max(index - 1, 0)]
            val to = points[minOf(index + 1, points.lastIndex)]
            val alongX = to.first - from.first
            val alongY = to.second - from.second
            val length = sqrt(alongX * alongX + alongY * alongY)
            var sideX = alongY / length
            var sideY = -alongX / length
            // Always from the left to the right, so the line does not flip over in a bend.
            if (sideX < 0 || (sideX == 0.0 && sideY < 0)) {
                sideX = -sideX
                sideY = -sideY
            }
            listOf(
                overBody(x - sideX * width, y - sideY * width, lift),
                overBody(x + sideX * width, y + sideY * width, lift),
            )
        }
    }
}
