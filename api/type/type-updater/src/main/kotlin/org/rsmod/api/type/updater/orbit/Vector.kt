package org.rsmod.api.type.updater.orbit

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A point or a direction. Up is negative `y`, and the front of the player is negative `z`. */
internal data class Vector(val x: Double, val y: Double, val z: Double) {
    val length: Double
        get() = sqrt(this dot this)

    operator fun plus(other: Vector): Vector = Vector(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: Vector): Vector = Vector(x - other.x, y - other.y, z - other.z)

    operator fun times(factor: Double): Vector = Vector(x * factor, y * factor, z * factor)

    operator fun unaryMinus(): Vector = this * -1.0

    infix fun dot(other: Vector): Double = x * other.x + y * other.y + z * other.z

    infix fun cross(other: Vector): Vector =
        Vector(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x)

    fun unit(): Vector = if (length == 0.0) this else this * (1 / length)

    companion object {
        val ZERO: Vector = Vector(0.0, 0.0, 0.0)
        val DOWN: Vector = Vector(0.0, 1.0, 0.0)

        /** The level direction at an [angle] in degrees. `0` is the front of the player. */
        fun outward(angle: Double): Vector {
            val radians = Math.toRadians(angle)
            return Vector(sin(radians), 0.0, -cos(radians))
        }
    }
}
