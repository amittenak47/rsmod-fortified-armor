package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec

/** The part of a thread that is on one [face], from the [top] to the [bottom]. */
internal class Crossing(val face: ClothFace, val top: Vec, val bottom: Vec) {
    /** Threads go down the armor. A part that goes sideways would look like a loose end. */
    val isSideways: Boolean
        get() {
            val length = bottom - top
            return length.y < STEEPEST_SIDEWAYS * kotlin.math.sqrt(length dot length)
        }

    companion object {
        /** Half the width of a thread, so that it is not cut off where two faces meet. */
        private const val REACH = 0.8

        private const val STEEPEST_SIDEWAYS = 0.5

        /** Anything shorter than this can not be seen. */
        private const val SHORTEST = 0.5

        /**
         * Returns where the thread with this [value] is on the [face], or `null` if it is not.
         *
         * @param values the value of each corner. It changes evenly from one to another.
         */
        fun of(face: ClothFace, values: List<Double>, value: Double): Crossing? {
            val slope = slope(face, values) ?: return null
            val steepness = slope dot slope
            val reach = REACH * kotlin.math.sqrt(steepness)
            val lowest = values.min()
            val highest = values.max()
            if (value < lowest - reach || value > highest + reach) {
                return null
            }
            // Next to the edge of the face, the thread is as long as the face is there.
            val inside = value.coerceIn(lowest, highest)
            val ends = crossedEdges(face, values, inside)
            val top = ends.minWithOrNull(compareBy({ it.y }, { it.z }, { it.x })) ?: return null
            val bottom = ends.maxWith(compareBy({ it.y }, { it.z }, { it.x }))
            val length = bottom - top
            if ((length dot length) < SHORTEST * SHORTEST) {
                return null
            }
            val offset = slope * ((value - inside) / steepness)
            return Crossing(face, top + offset, bottom + offset)
        }

        private fun crossedEdges(face: ClothFace, values: List<Double>, value: Double): List<Vec> =
            face.corners.indices.flatMap { from ->
                val to = (from + 1) % face.corners.size
                val first = values[from] - value
                val second = values[to] - value
                when {
                    first == 0.0 && second == 0.0 -> listOf(face.corners[from], face.corners[to])
                    first == 0.0 -> listOf(face.corners[from])
                    first * second < 0 -> {
                        val share = first / (first - second)
                        listOf(face.corners[from] + (face.corners[to] - face.corners[from]) * share)
                    }
                    else -> emptyList()
                }
            }

        /** Returns how the values change on the face, for every unit in each direction. */
        private fun slope(face: ClothFace, values: List<Double>): Vec? {
            val (first, second, third) = face.corners
            val a = second - first
            val b = third - first
            val area = (a dot a) * (b dot b) - (a dot b) * (a dot b)
            if (area < 1e-6) {
                return null
            }
            val toSecond = values[1] - values[0]
            val toThird = values[2] - values[0]
            val alongA = (toSecond * (b dot b) - toThird * (a dot b)) / area
            val alongB = (toThird * (a dot a) - toSecond * (a dot b)) / area
            return (a * alongA + b * alongB).takeIf { (it dot it) > 1e-9 }
        }
    }
}

/**
 * A straight line through all [crossings], which are one part of a thread.
 *
 * @property start a point on the line.
 * @property down the direction that the thread runs in.
 * @property across from one side of the thread to the other.
 * @property outward away from the body.
 */
internal class ThreadLine
private constructor(
    val crossings: List<Crossing>,
    val start: Vec,
    val down: Vec,
    val across: Vec,
    val outward: Vec,
    private val farthestAcross: Double,
    private val farthestOutward: Double,
) {
    val ends: List<Vec> = crossings.flatMap { listOf(it.top, it.bottom) }

    val top: Vec
        get() = crossings.first().top

    val length: Double
        get() = ends.maxOf { it dot down } - ends.minOf { it dot down }

    fun isStraight(tolerance: Double): Boolean {
        val isFlat = crossings.all { (it.face.normal dot outward) >= FLATTEST }
        return isFlat &&
            farthestAcross <= tolerance &&
            farthestOutward <= tolerance * DEPTH_TOLERANCE
    }

    companion object {
        private const val FLATTEST = 0.8

        /** It is hard to see if a texture is a little above or below the face that it is on. */
        private const val DEPTH_TOLERANCE = 2.5

        fun through(crossings: List<Crossing>): ThreadLine {
            val top = crossings.first().top
            val ends = crossings.flatMap { listOf(it.top, it.bottom) }
            val end = ends.maxBy { (it - top) dot (it - top) }
            val down = (end - top).unit().let { if (it.y < 0) it * -1.0 else it }
            val normals = crossings.fold(Vec.ZERO) { sum, it -> sum + it.face.normal }
            val outward = (normals - down * (normals dot down)).unit()
            val across = down cross outward
            val sideways = ends.map { (it - top) dot across }
            val depths = ends.map { (it - top) dot outward }
            val middleAcross = (sideways.min() + sideways.max()) / 2
            val middleOutward = (depths.min() + depths.max()) / 2
            return ThreadLine(
                crossings = crossings,
                start = top + across * middleAcross + outward * middleOutward,
                down = down,
                across = across,
                outward = outward,
                farthestAcross = sideways.maxOf { abs(it - middleAcross) },
                farthestOutward = depths.maxOf { abs(it - middleOutward) },
            )
        }

        /** Cuts a thread into parts that are straight enough, from the top to the bottom. */
        fun split(crossings: List<Crossing>, tolerance: Double): List<ThreadLine> {
            val sorted = crossings.sortedWith(compareBy({ it.top.y + it.bottom.y }, { it.top.x }))
            val lines = ArrayList<ThreadLine>()
            for (crossing in sorted) {
                val longer = lines.lastOrNull()?.let { through(it.crossings + crossing) }
                if (longer != null && longer.isStraight(tolerance)) {
                    lines[lines.lastIndex] = longer
                } else {
                    lines += through(listOf(crossing))
                }
            }
            return lines
        }
    }
}
