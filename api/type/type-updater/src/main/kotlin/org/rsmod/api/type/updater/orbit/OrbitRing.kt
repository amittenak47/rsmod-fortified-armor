package org.rsmod.api.type.updater.orbit

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tan
import org.rsmod.game.type.obj.Wearpos

/**
 * The outline of a piece of metal, as points from `-1` to `1` around its middle. They are uneven on
 * purpose, as if every piece was broken off of something.
 */
internal class Outline(private vararg val points: Pair<Double, Double>) :
    List<Pair<Double, Double>> by points.asList()

/**
 * The way of one piece of metal: an oval around the player that is tilted to one side. No two
 * pieces have the same one.
 *
 * @property angle where the piece is on the oval when the loop starts, in degrees.
 * @property turns how often it goes around in one loop. It goes the other way if this is negative.
 * @property length half of the length of the oval.
 * @property width half of the width of the oval.
 * @property direction where the long side of the oval points, in degrees.
 * @property tilt how far the oval is tilted, in degrees.
 * @property tiltTo the side that it is tilted towards, in degrees.
 * @property lower how far its middle is below the middle of the ring.
 */
internal data class OrbitPath(
    val angle: Double,
    val turns: Int,
    val length: Double,
    val width: Double,
    val direction: Double,
    val tilt: Double,
    val tiltTo: Double,
    val lower: Double,
)

/**
 * One piece of metal in a ring.
 *
 * @property width half of its width.
 * @property height half of its height.
 * @property roll how far it is turned in its own plane, in degrees.
 */
internal data class OrbitPiece(
    val outline: Outline,
    val width: Double,
    val height: Double,
    val roll: Double,
    val path: OrbitPath,
) {
    val isLarge: Boolean
        get() = width > 10

    val isSmall: Boolean
        get() = width <= 6

    val sway: OrbitSway
        get() = if (isLarge) OrbitSway.Large else if (isSmall) OrbitSway.Small else OrbitSway.Medium
}

/**
 * How much a piece of metal strays from its oval, which is less for the large ones. Everything that
 * says how often is for one loop, so that the end of the loop runs into the start of it.
 *
 * @property uneven how far it gets ahead on one side of the oval and falls behind on the other.
 * @property bobs how often it goes up and down, for a slow and a fast movement at the same time.
 * @property bob how far it goes up and down with each of the two.
 * @property facing how far it turns away from facing outwards, in degrees.
 * @property lean how far it swings like something that hangs from a hook, in degrees.
 * @property roll how far it turns in its own plane, in degrees.
 * @property rushes the same as [bobs] for what is only there while the player is running.
 * @property rushAlong how far it jumps ahead and falls back, in degrees.
 * @property rushUp how far it is thrown up and down.
 * @property rushOut how far it is thrown outwards.
 */
internal enum class OrbitSway(
    val uneven: Double,
    val bobs: Pair<Int, Int>,
    val bob: Pair<Double, Double>,
    val facing: Double,
    val lean: Double,
    val roll: Double,
    val rushes: Pair<Int, Int>,
    val rushAlong: Pair<Double, Double>,
    val rushUp: Pair<Double, Double>,
    val rushOut: Double,
) {
    Large(16.0, 3 to 5, 3.0 to 1.5, 12.0, 9.0, 11.0, 7 to 11, 8.0 to 4.0, 9.0 to 4.0, 7.0),
    Medium(20.0, 4 to 7, 4.5 to 2.5, 18.0, 14.0, 16.0, 8 to 13, 10.0 to 4.0, 11.0 to 4.0, 9.0),
    Small(24.0, 5 to 8, 6.0 to 3.5, 30.0, 24.0, 20.0, 8 to 13, 13.0 to 5.0, 14.0 to 5.0, 11.0),
}

/**
 * The pieces of metal that one piece of armor sends around the player.
 *
 * @property groups the pieces that each plate on the armor adds.
 * @property y the height of the middle. Up is negative.
 * @property z how far the middle is behind the player.
 * @property lift how much higher it is around players who run, to keep it out of the ground.
 */
internal data class OrbitRing(
    val groups: List<List<OrbitPiece>>,
    val y: Double,
    val z: Double,
    val lift: Double = 0.0,
) {
    val pieces: List<OrbitPiece> = groups.flatten()

    /**
     * Where a piece is and how it is turned.
     *
     * @property facing the angle that it faces, in degrees.
     * @property lean how far its lower end sticks out, in degrees.
     * @property roll how far it is turned in its own plane, in degrees.
     */
    data class Pose(val middle: Vector, val facing: Double, val lean: Double, val roll: Double)

    /**
     * @param phase the part of the loop that has passed, from `0` to `1`.
     * @param rush `0` for players who stand still or walk, `1` for the ones who run.
     */
    fun pose(index: Int, phase: Double, rush: Double): Pose {
        val piece = pieces[index]
        val path = piece.path
        val sway = piece.sway
        // Keeps the pieces from doing the same thing at the same time.
        val number = index + 1
        fun wave(times: Int, shift: Int): Double =
            sin(2 * PI * (times * phase + number * 0.37 * shift))

        val (slow, fast) = sway.bobs
        val (slowRush, fastRush) = sway.rushes
        val even = path.angle + 360 * path.turns * phase
        val angle =
            even +
                sway.uneven * sin(Math.toRadians(even - 90)) +
                rush * sway.rushAlong.first * wave(slowRush, 2) +
                rush * sway.rushAlong.second * wave(fastRush, 5)
        val size = 1 + 0.06 * wave(1 + number % 2, 1)
        val thrown = sin(2 * PI * (slowRush * phase + number * 0.37 * 3 + 0.25))
        val out = rush * (4 + sway.rushOut * thrown)
        val (point, facing) = path.at(angle, path.length * size + out, path.width * size + out)

        val bob = sway.bob.first * wave(slow, 1) + sway.bob.second * wave(fast, 3)
        val up = sway.rushUp.first * wave(slowRush, 4) + sway.rushUp.second * wave(fastRush, 7)
        val height = y + path.lower + point.y + bob + rush * (up - lift)
        // Players lean forward while they run, and everything around them does the same.
        val ahead = rush * max(0.0, -0.22 * height - 9)
        val roll =
            if (piece.isSmall) {
                val spins = if (number % 2 == 1) 2 else -2
                360 * spins * phase + sway.roll * wave(slow, 1)
            } else {
                sway.roll * wave(slow - 1, 6) * (1 + 0.8 * rush)
            }
        return Pose(
            middle = Vector(point.x, height, point.z + z - ahead),
            facing = facing + sway.facing * wave(slow, 5) * (1 + 0.5 * rush),
            lean = PlateAxes.LEAN + sway.lean * wave(slow - 1, 2) * (1 + 0.5 * rush),
            roll = piece.roll + roll,
        )
    }

    /** Returns the point of an oval at this [angle], and which way is out there. */
    private fun OrbitPath.at(angle: Double, length: Double, width: Double): Pair<Vector, Double> {
        val radians = Math.toRadians(angle)
        val flat = Vector(length * sin(radians), 0.0, -width * cos(radians)).turned(direction)
        val out = Vector(sin(radians) / length, 0.0, -cos(radians) / width).turned(direction)
        val lowered = tan(Math.toRadians(tilt)) * (flat dot Vector.outward(tiltTo))
        return flat + Vector.DOWN * lowered to Math.toDegrees(atan2(out.x, -out.z))
    }

    private fun Vector.turned(degrees: Double): Vector {
        val radians = Math.toRadians(degrees)
        return Vector(x * cos(radians) - z * sin(radians), y, x * sin(radians) + z * cos(radians))
    }

    companion object {
        private val KITE =
            Outline(
                -0.78 to -0.92,
                0.1 to -1.0,
                0.86 to -0.72,
                1.0 to 0.1,
                0.58 to 0.78,
                -0.12 to 1.0,
                -0.84 to 0.6,
                -1.0 to -0.24,
            )
        private val SLAB =
            Outline(
                -0.86 to -0.94,
                0.5 to -1.0,
                1.0 to -0.66,
                0.9 to 0.55,
                0.3 to 1.0,
                -0.66 to 0.84,
                -1.0 to 0.1,
            )
        private val TALL =
            Outline(
                -0.5 to -1.0,
                0.62 to -0.86,
                1.0 to -0.2,
                0.6 to 0.72,
                -0.1 to 1.0,
                -0.9 to 0.5,
                -1.0 to -0.5,
            )
        private val SPLINTER =
            Outline(-0.5 to -1.0, 0.7 to -0.7, 1.0 to 0.2, 0.1 to 1.0, -0.9 to 0.4)
        private val CHIP =
            Outline(-0.95 to -0.6, 0.15 to -1.0, 0.9 to -0.25, 0.45 to 0.85, -0.45 to 0.95)

        // The ovals below were picked out of thousands of random ones. They keep clear of the head,
        // the body and the robes, they rarely get close to each other, and the large pieces do not
        // cover the face.
        private val torso =
            listOf(
                listOf(
                    OrbitPiece(
                        KITE,
                        14.0,
                        22.0,
                        -5.0,
                        OrbitPath(348.0, 2, 67.0, 44.0, 2.0, 34.0, 301.0, -1.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        4.6,
                        6.4,
                        20.0,
                        OrbitPath(160.0, 3, 67.0, 42.0, -7.0, 39.0, 198.0, 2.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        SLAB,
                        15.5,
                        18.0,
                        9.0,
                        OrbitPath(235.0, 2, 65.0, 43.0, -5.0, 27.0, 23.0, -7.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        5.4,
                        4.6,
                        -16.0,
                        OrbitPath(163.0, -3, 66.0, 42.0, -16.0, 48.0, 149.0, -6.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        TALL,
                        9.0,
                        15.0,
                        -9.0,
                        OrbitPath(90.0, -1, 64.0, 41.0, -2.0, 43.0, 262.0, -7.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        6.6,
                        8.0,
                        32.0,
                        OrbitPath(37.0, -2, 67.0, 42.0, 9.0, 42.0, 82.0, -6.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        4.0,
                        5.4,
                        10.0,
                        OrbitPath(169.0, 3, 66.0, 42.0, -8.0, 49.0, 125.0, 6.0),
                    ),
                ),
            )
        private val legs =
            listOf(
                listOf(
                    OrbitPiece(
                        SLAB,
                        13.0,
                        17.0,
                        -8.0,
                        OrbitPath(49.0, -2, 65.0, 40.0, 36.0, 19.0, 2.0, -4.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        4.4,
                        5.4,
                        24.0,
                        OrbitPath(114.0, 3, 67.0, 44.0, -3.0, 30.0, 57.0, -6.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        TALL,
                        11.0,
                        19.0,
                        6.0,
                        OrbitPath(141.0, -2, 67.0, 42.0, 9.0, 21.0, 322.0, -6.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        5.0,
                        6.2,
                        -18.0,
                        OrbitPath(290.0, -3, 66.0, 45.0, 37.0, 29.0, 74.0, -6.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        KITE,
                        8.0,
                        12.5,
                        10.0,
                        OrbitPath(268.0, 1, 66.0, 44.0, 13.0, 22.0, 12.0, -7.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        6.4,
                        5.2,
                        -12.0,
                        OrbitPath(42.0, 2, 67.0, 45.0, -16.0, 28.0, 26.0, 0.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        3.8,
                        5.2,
                        8.0,
                        OrbitPath(61.0, -3, 66.0, 42.0, 26.0, 26.0, 331.0, 3.0),
                    ),
                ),
            )
        private val hat =
            listOf(
                listOf(
                    OrbitPiece(
                        KITE,
                        7.6,
                        10.0,
                        -6.0,
                        OrbitPath(339.0, -2, 34.0, 24.0, -40.0, 21.0, 24.0, 4.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        3.0,
                        4.0,
                        20.0,
                        OrbitPath(178.0, 3, 35.0, 24.0, 12.0, 24.0, 198.0, -2.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        SLAB,
                        7.0,
                        7.4,
                        10.0,
                        OrbitPath(23.0, -2, 35.0, 24.0, -18.0, 35.0, 4.0, -8.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        3.4,
                        3.0,
                        -14.0,
                        OrbitPath(341.0, -3, 34.0, 23.0, 23.0, 25.0, 301.0, -7.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        TALL,
                        5.0,
                        8.4,
                        8.0,
                        OrbitPath(301.0, 1, 34.0, 24.0, 0.0, 25.0, 346.0, -2.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        3.6,
                        4.6,
                        30.0,
                        OrbitPath(63.0, 3, 34.0, 23.0, -42.0, 31.0, 120.0, -6.0),
                    ),
                ),
            )
        private val shield =
            listOf(
                listOf(
                    OrbitPiece(
                        KITE,
                        7.0,
                        9.6,
                        -6.0,
                        OrbitPath(187.0, 2, 67.0, 45.0, 22.0, 43.0, 56.0, 7.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        3.2,
                        4.2,
                        20.0,
                        OrbitPath(152.0, -3, 67.0, 43.0, 8.0, 38.0, 169.0, -8.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        SLAB,
                        6.6,
                        7.0,
                        10.0,
                        OrbitPath(297.0, 2, 67.0, 44.0, 29.0, 34.0, 268.0, 2.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        3.2,
                        3.0,
                        -14.0,
                        OrbitPath(121.0, 3, 66.0, 41.0, 1.0, 54.0, 339.0, -1.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        TALL,
                        4.6,
                        7.6,
                        8.0,
                        OrbitPath(232.0, -1, 67.0, 40.0, -10.0, 49.0, 341.0, -2.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        3.6,
                        3.2,
                        30.0,
                        OrbitPath(222.0, -3, 65.0, 44.0, 18.0, 47.0, 31.0, 4.0),
                    ),
                ),
            )
        private val gloves =
            listOf(
                listOf(
                    OrbitPiece(
                        KITE,
                        7.0,
                        9.6,
                        -6.0,
                        OrbitPath(161.0, -2, 60.0, 41.0, 20.0, 35.0, 233.0, -7.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        3.2,
                        4.2,
                        20.0,
                        OrbitPath(81.0, 3, 67.0, 41.0, 16.0, 42.0, 31.0, -1.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        SLAB,
                        6.6,
                        7.0,
                        10.0,
                        OrbitPath(113.0, -2, 66.0, 45.0, 15.0, 39.0, 105.0, 6.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        3.2,
                        3.0,
                        -14.0,
                        OrbitPath(272.0, -3, 63.0, 43.0, -38.0, 38.0, 318.0, -5.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        TALL,
                        4.6,
                        7.6,
                        8.0,
                        OrbitPath(118.0, 1, 65.0, 41.0, -42.0, 51.0, 327.0, -3.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        3.6,
                        3.2,
                        30.0,
                        OrbitPath(289.0, 3, 65.0, 44.0, -6.0, 45.0, 21.0, 2.0),
                    ),
                ),
            )
        private val boots =
            listOf(
                listOf(
                    OrbitPiece(
                        KITE,
                        7.0,
                        9.6,
                        -6.0,
                        OrbitPath(274.0, 2, 60.0, 41.0, 23.0, 11.0, 118.0, -2.0),
                    ),
                    OrbitPiece(
                        SPLINTER,
                        3.2,
                        4.2,
                        20.0,
                        OrbitPath(206.0, -3, 59.0, 41.0, 22.0, 11.0, 1.0, -7.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        SLAB,
                        6.6,
                        7.0,
                        10.0,
                        OrbitPath(72.0, 2, 59.0, 40.0, 34.0, 19.0, 7.0, -7.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        3.2,
                        3.0,
                        -14.0,
                        OrbitPath(244.0, 3, 59.0, 38.0, 34.0, 14.0, 19.0, -8.0),
                    ),
                ),
                listOf(
                    OrbitPiece(
                        TALL,
                        4.6,
                        7.6,
                        8.0,
                        OrbitPath(178.0, -1, 58.0, 38.0, 34.0, 17.0, 106.0, -5.0),
                    ),
                    OrbitPiece(
                        CHIP,
                        3.6,
                        3.2,
                        30.0,
                        OrbitPath(333.0, -3, 55.0, 37.0, 39.0, 13.0, 80.0, -7.0),
                    ),
                ),
            )

        val all: Map<Wearpos, OrbitRing> =
            mapOf(
                Wearpos.Torso to OrbitRing(torso, y = -138.0, z = 0.0),
                Wearpos.Legs to OrbitRing(legs, y = -66.0, z = 2.0),
                Wearpos.LeftHand to OrbitRing(shield, y = -100.0, z = 0.0),
                Wearpos.Hat to OrbitRing(hat, y = -213.0, z = -6.0),
                Wearpos.Hands to OrbitRing(gloves, y = -106.0, z = 0.0),
                Wearpos.Feet to OrbitRing(boots, y = -26.0, z = 2.0, lift = 12.0),
            )
    }
}
