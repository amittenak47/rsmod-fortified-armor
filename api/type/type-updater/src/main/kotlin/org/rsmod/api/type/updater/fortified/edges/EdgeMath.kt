package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.floor
import kotlin.math.sqrt
import org.rsmod.api.type.updater.fortified.Vec

/**
 * The numbers that metal is cut out of armor with.
 *
 * Armor is the same on both sides of the body, so two choices are often equally good, and then the
 * very last digit of a number decides. The previews that the design was approved with were made by
 * another program. So everything here is added and rounded in the same order as it was there, and
 * it comes out the same on every computer.
 */
internal object EdgeMath {
    /** Lists up to this size are added in eight columns. Longer ones are divided first. */
    private const val LONGEST_BLOCK = 128
    private const val COLUMNS = 8

    fun sum(values: DoubleArray): Double = sum(values, 0, values.size)

    private fun sum(values: DoubleArray, start: Int, count: Int): Double {
        if (count < COLUMNS) {
            var sum = 0.0
            for (i in start until start + count) sum += values[i]
            return sum
        }
        if (count > LONGEST_BLOCK) {
            val half = count / 2
            val first = half - half % COLUMNS
            return sum(values, start, first) + sum(values, start + first, count - first)
        }
        val columns = DoubleArray(COLUMNS) { values[start + it] }
        val rows = count / COLUMNS
        for (row in 1 until rows) {
            for (column in 0 until COLUMNS) {
                columns[column] += values[start + row * COLUMNS + column]
            }
        }
        val left = (columns[0] + columns[1]) + (columns[2] + columns[3])
        val right = (columns[4] + columns[5]) + (columns[6] + columns[7])
        var sum = left + right
        for (i in start + rows * COLUMNS until start + count) sum += values[i]
        return sum
    }

    /** Returns [count] numbers from [start] to [end] that are equally far apart. */
    fun steps(start: Double, end: Double, count: Int): List<Double> {
        val step = (end - start) / (count - 1)
        return List(count) { if (it == count - 1) end else it * step + start }
    }

    /** Halves are rounded to the even number. */
    fun nearest(value: Double): Int = Math.rint(value).toInt()

    /** Returns `0.0` up to [from], `1.0` after [to], and a straight line between them. */
    fun ramp(value: Double, from: Double, to: Double): Double =
        ((value - from) / (to - from)).coerceIn(0.0, 1.0)

    /**
     * Returns the angle between two directions with this [cos], in radians. It is rounded a little,
     * as the last digit of it is not the same on every system.
     */
    fun angle(cos: Double): Double =
        floor(StrictMath.acos(cos.coerceIn(-1.0, 1.0)) * ANGLE_STEPS + 0.5) / ANGLE_STEPS

    private const val ANGLE_STEPS = 4_294_967_296.0

    /** Two numbers that belong to a turn by [degrees]. */
    class Turn(degrees: Double) {
        private val angle = degrees * (Math.PI / 180)
        val cos: Double = StrictMath.cos(angle)

        /** At 45 degrees the other program did not have the closest number there is. */
        val sin: Double = if (degrees == 45.0) sqrt(0.5) else StrictMath.sin(angle)

        /** Returns where somebody looks after this turn to one [side], beginning at the front. */
        fun direction(side: Int = 1): Vec = Vec(side * sin, 0.0, -cos)
    }
}

internal operator fun Vec.div(divisor: Double): Vec = Vec(x / divisor, y / divisor, z / divisor)

internal operator fun Vec.unaryMinus(): Vec = Vec(-x, -y, -z)

internal fun Vec.length(): Double = sqrt(this dot this)

/** Returns the same place on the other side of the body. */
internal fun Vec.mirrored(): Vec = Vec(-x, y, z)

/** Lengths that are divided by are never smaller than this. */
internal const val TINY: Double = 1e-9

/** The same as [Vec.dot], but without rounding between the steps. See [EdgeMath]. */
internal infix fun Vec.fusedDot(other: Vec): Double =
    Math.fma(z, other.z, Math.fma(y, other.y, x * other.x))

/** The same as [fusedDot] in another order. */
internal infix fun Vec.fusedDotFromY(other: Vec): Double =
    Math.fma(z, other.z, Math.fma(x, other.x, y * other.y))

/** The space that some points need. */
internal class Box(val low: Vec, val high: Vec) {
    val size: Vec = high - low
    val middle: Vec = (low + high) / 2.0

    companion object {
        fun around(points: List<Vec>): Box =
            Box(
                low = Vec(points.minOf { it.x }, points.minOf { it.y }, points.minOf { it.z }),
                high = Vec(points.maxOf { it.x }, points.maxOf { it.y }, points.maxOf { it.z }),
            )
    }
}

/** Returns the value that is there most often. Of two that are, this is the lowest one. */
internal fun <T : Comparable<T>> List<T>.mostCommon(): T =
    distinct().sorted().maxBy { value -> count { it == value } }

internal fun List<Vec>.sum(): Vec = fold(Vec.ZERO, Vec::plus)

/** Makes `-0.0` the same as `0.0`, which is not the case when numbers are sorted. */
internal fun Double.comparable(): Double = this + 0.0
