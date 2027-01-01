package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import kotlin.math.sqrt
import org.rsmod.api.type.updater.fortified.PlateMath
import org.rsmod.api.type.updater.fortified.Vec

/**
 * Three points that put the texture of a thread on a line, see `TextureFrame`.
 *
 * Points can only have whole numbers, which would bend the threads if they were just rounded. So
 * this tries all points that are close enough. The thread is at one sixth of the texture. Its place
 * is almost exact, because the error of [right] only counts for one sixth there as well.
 */
internal class ThreadFrame
private constructor(val origin: Vec, val right: Vec, val down: Vec, private val score: Double) {
    val points: List<Vec>
        get() = listOf(origin, right, down)

    companion object {
        private const val LENGTH = ThreadTextures.LENGTH.toDouble()

        /** On the top of a boot or a hat, so that the texture does not reach far out of it. */
        private const val SHORT_LENGTH = LENGTH / 2

        /** From the left side of the texture to the thread. The width of the thread follows it. */
        private const val CLOSEST = 1.25
        private const val FARTHEST = 2.1

        /** How far the texture can be tilted. */
        private const val HIGHEST = 0.6
        private const val LOWEST_DOWN = 2.0

        /** Threads that are steeper than this go from the top to the bottom. */
        private const val STEEP = 0.5

        private val CLOSE = -3..3

        /**
         * The client takes the size of a player from all points, so they stay close to the body.
         */
        private const val FARTHEST_OUT = 60.0
        private const val HIGHEST_POINT = -190.0

        /**
         * @param phase when the light runs over this thread, from `0` to `1`.
         * @param isFree if nothing that moves with another joint is at the same place.
         */
        fun on(
            line: ThreadLine,
            width: Double,
            phase: Double,
            isFree: (Vec) -> Boolean,
        ): ThreadFrame? =
            starts(line, phase)
                .asSequence()
                .mapNotNull { (start, length) -> closest(line, start, length, width, isFree) }
                .firstOrNull()

        /**
         * Returns where the texture can start, and how long it is there, with the best one first.
         */
        private fun starts(line: ThreadLine, phase: Double): List<Pair<Vec, Vec>> {
            val starts =
                if (line.down.y >= STEEP) {
                    val length = line.down * (LENGTH / line.down.y)
                    (-4..-1).map { number ->
                        val height = (number + phase) * LENGTH - line.start.y
                        line.start + line.down * (height / line.down.y) to length
                    }
                } else {
                    val length = line.down * SHORT_LENGTH
                    val start = line.top - length * phase
                    listOf(start to length, start + length to length, start - length to length)
                }
            return starts.sortedBy { (start, length) ->
                val along = line.ends.maxOf { abs((it - start) dot length) / (length dot length) }
                val out =
                    listOf(start, start + length).maxOf {
                        val above = HIGHEST_POINT - it.y
                        maxOf(abs(it.x) - FARTHEST_OUT, abs(it.z) - FARTHEST_OUT, it.y, above)
                    }
                along + maxOf(out, 0.0)
            }
        }

        private fun closest(
            line: ThreadLine,
            start: Vec,
            length: Vec,
            width: Double,
            isFree: (Vec) -> Boolean,
        ): ThreadFrame? {
            val downs = downs(line, length)
            val corner = start.rounded()
            var best: ThreadFrame? = null
            for (x in CLOSE) {
                for (y in CLOSE) {
                    for (z in CLOSE) {
                        val origin = corner + Vec(x.toDouble(), y.toDouble(), z.toDouble())
                        val toThread = start - origin
                        val across = abs(toThread dot line.across)
                        val tilt = abs(toThread dot line.outward)
                        val isClose =
                            across in CLOSEST..FARTHEST &&
                                tilt <= HIGHEST &&
                                abs(toThread dot line.down) <= LOWEST_DOWN &&
                                isFree(origin)
                        if (!isClose) {
                            continue
                        }
                        val right = (origin + toThread * (1 / ThreadTextures.MIDDLE)).rounded()
                        if (!isFree(right)) {
                            continue
                        }
                        for (step in downs) {
                            val down = origin + step
                            val wrongWidth = abs(across * WIDTH_PER_UNIT - width)
                            val error = error(line, origin, right, down)
                            val score = error + wrongWidth * 0.2 + tilt * 0.1
                            if (score < (best?.score ?: Double.MAX_VALUE) && isFree(down)) {
                                best = ThreadFrame(origin, right, down, score)
                            }
                        }
                    }
                }
            }
            return best
        }

        private const val WIDTH_PER_UNIT = ThreadTextures.WIDTH / ThreadTextures.MIDDLE

        /** A texture that is a little longer or shorter can follow the line much better. */
        private fun downs(line: ThreadLine, length: Vec): List<Vec> {
            val whole = sqrt(length dot length)
            return CLOSE.map { length * (1 + it / whole) }
                .map { it.rounded() }
                .distinct()
                .sortedBy { abs(it dot line.across) }
                .take(3)
        }

        /** Returns how far the thread is away from the line, at the end where that is the most. */
        private fun error(line: ThreadLine, origin: Vec, right: Vec, down: Vec): Double {
            val a = right - origin
            val b = down - origin
            val ab = a dot b
            val aa = a dot a
            val bb = b dot b
            val area = aa * bb - ab * ab
            if (area < 1) {
                return Double.MAX_VALUE
            }
            val width = sqrt(area / bb)
            return line.ends.maxOf { end ->
                val place = end - origin
                val x = ((place dot a) * bb - (place dot b) * ab) / area
                abs(x - ThreadTextures.MIDDLE) * width
            }
        }

        private fun Vec.rounded(): Vec =
            Vec(
                PlateMath.round(x).toDouble(),
                PlateMath.round(y).toDouble(),
                PlateMath.round(z).toDouble(),
            )
    }
}
