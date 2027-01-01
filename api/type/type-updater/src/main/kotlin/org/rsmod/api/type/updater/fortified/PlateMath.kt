package org.rsmod.api.type.updater.fortified

import kotlin.math.floor
import kotlin.math.sqrt

/** A point or a direction. The numbers have the same meaning as in [WornModel]. */
internal data class Vec(val x: Double, val y: Double, val z: Double) {
    operator fun plus(other: Vec): Vec = Vec(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: Vec): Vec = Vec(x - other.x, y - other.y, z - other.z)

    operator fun times(scale: Double): Vec = Vec(x * scale, y * scale, z * scale)

    infix fun dot(other: Vec): Double = x * other.x + y * other.y + z * other.z

    infix fun cross(other: Vec): Vec =
        Vec(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x)

    /** Returns the same direction with a length of one. */
    fun unit(): Vec {
        val length = sqrt(this dot this)
        return if (length > 0) Vec(x / length, y / length, z / length) else this
    }

    companion object {
        val ZERO = Vec(0.0, 0.0, 0.0)

        /** Returns the point with this [index] in a [model]. */
        fun of(model: WornModel, index: Int): Vec = model.point(index)

        fun middle(vararg points: Vec): Vec {
            val sum = points.reduce(Vec::plus)
            val count = points.size
            return Vec(sum.x / count, sum.y / count, sum.z / count)
        }
    }
}

/**
 * The numbers that plates are built with. Models have to come out the same on every computer, and
 * the same as in the previews that the shapes were designed with. Only the basic operations are
 * exact everywhere, so the results of all others are rounded to 1/65,536.
 */
internal object PlateMath {
    const val RADIANS_PER_DEGREE: Double = Math.PI / 180

    /** Halves are always rounded up, also for negative numbers. */
    fun round(value: Double): Int = floor(value + 0.5).toInt()

    private fun rounded(value: Double): Double = floor(value * 65_536 + 0.5) / 65_536

    fun sin(degrees: Double): Double = rounded(StrictMath.sin(degrees * RADIANS_PER_DEGREE))

    fun cos(degrees: Double): Double = rounded(StrictMath.cos(degrees * RADIANS_PER_DEGREE))

    /** Returns the angle of this direction in radians, where `0` is straight along [y]. */
    fun angle(x: Double, y: Double): Double = rounded(StrictMath.atan2(x, y))

    fun pow(base: Double, exponent: Double): Double = rounded(StrictMath.pow(base, exponent))

    /** Returns the value at [position] on straight lines between [positions] and their [values]. */
    fun table(position: Double, positions: List<Double>, values: List<Double>): Double {
        if (position <= positions.first()) {
            return values.first()
        }
        for (i in 1 until positions.size) {
            if (position <= positions[i]) {
                val step = values[i] - values[i - 1]
                val length = positions[i] - positions[i - 1]
                return values[i - 1] + step * (position - positions[i - 1]) / length
            }
        }
        return values.last()
    }

    /** Returns the value that is this [share] of the way through a [sorted] list. */
    fun share(sorted: List<Double>, share: Double): Double {
        val position = (sorted.size - 1) * share
        val index = floor(position).toInt()
        if (index + 1 >= sorted.size) {
            return sorted[index]
        }
        return sorted[index] + (sorted[index + 1] - sorted[index]) * (position - index)
    }
}
