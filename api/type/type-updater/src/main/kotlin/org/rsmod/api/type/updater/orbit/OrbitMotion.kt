package org.rsmod.api.type.updater.orbit

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.rsmod.api.cache.types.anim.AnimBase
import org.rsmod.api.cache.types.anim.AnimFrame
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedOrbit.Pace

/**
 * Moves the pieces of a ring along their ovals. Every piece has joints of its own for that: it is
 * turned around its pivot first, and then moved to its place.
 */
internal object OrbitMotion {
    private const val JOINTS_PER_PIECE = 3

    /** Rings with fewer pieces use the same joints and frames. The client skips the others. */
    val base: AnimBase = run {
        val pieces = OrbitRing.all.values.maxOf { it.pieces.size }
        AnimBase(
            (0 until pieces).flatMap { label ->
                listOf(AnimBase.PIVOT, AnimBase.TURN, AnimBase.MOVE).map {
                    AnimBase.Joint(it, listOf(label))
                }
            }
        )
    }

    /**
     * A point in time of an animation.
     *
     * @property phase the part of the loop that has passed.
     * @property rush see [OrbitRing.pose].
     */
    data class Moment(val phase: Double, val rush: Double)

    /**
     * All frames that a ring needs for one [pace], see [FortifiedOrbit.frames]. For [Pace.Calm] and
     * [Pace.Running] that is the whole loop: the first frame comes after the last one. The other
     * two have one tick of frames for each tick of the loop that they can start at. They start and
     * end exactly where the loops are at that time.
     */
    fun frames(ring: OrbitRing, pace: Pace): List<AnimFrame> {
        val joints = OrbitPlates.create(ring, ring.groups.size).joints
        return moments(pace).map { (phase, rush) ->
            val changes =
                joints.flatMapIndexed { index, joint ->
                    joint.moveTo(ring.pose(index, phase, rush))
                }
            check(changes.size == joints.size * JOINTS_PER_PIECE)
            AnimFrame(FortifiedOrbit.BASE, changes)
        }
    }

    fun moments(pace: Pace): List<Moment> =
        List(FortifiedOrbit.frames(pace)) {
            val tick = it / FortifiedOrbit.TICK_FRAMES
            val frame = it % FortifiedOrbit.TICK_FRAMES
            val passed = frame.toDouble() / FortifiedOrbit.TICK_FRAMES
            val eased = passed * passed * (3 - 2 * passed)
            when (pace) {
                Pace.Calm -> moment(it, rush = 0.0)
                Pace.Running -> moment(it * pace.speed, rush = 1.0)
                Pace.SpeedingUp -> moment(tick, frame * pace.speed, rush = eased)
                Pace.SlowingDown -> moment(tick, frame * pace.speed, rush = 1 - eased)
            }
        }

    private fun moment(tick: Int, frame: Int, rush: Double): Moment =
        moment(tick * FortifiedOrbit.TICK_FRAMES + frame, rush)

    private fun moment(frame: Int, rush: Double): Moment {
        val loop = FortifiedOrbit.LOOP_TICKS * FortifiedOrbit.TICK_FRAMES
        return Moment((frame % loop).toDouble() / loop, rush)
    }

    private fun OrbitPlates.Joint.moveTo(pose: OrbitRing.Pose): List<AnimFrame.Change> {
        val turn = Turn.between(axes, PlateAxes.of(pose.facing, pose.lean, pose.roll))
        // The pivot is not exactly in the middle of the piece. It has to follow the turn that the
        // client is going to do, which is rounded, so that the middle still ends up on the oval.
        val pivotTo = pose.middle * OrbitMesh.GRID.toDouble() + turn.apply(pivot - middle)
        val move = pivotTo - pivot
        return listOf(
            AnimFrame.Change(),
            change(turn.x, turn.y, turn.z),
            change(move.x.roundToInt(), move.y.roundToInt(), move.z.roundToInt()),
        )
    }

    private fun change(x: Int, y: Int, z: Int): AnimFrame.Change =
        AnimFrame.Change(x.takeIf { it != 0 }, y.takeIf { it != 0 }, z.takeIf { it != 0 })

    /** A turn in the steps of the client. The client turns around z first, then x and then y. */
    private data class Turn(val x: Int, val y: Int, val z: Int) {
        fun apply(point: Vector): Vector {
            val aroundZ =
                Vector(
                    point.x * cos(z) + point.y * sin(z),
                    point.y * cos(z) - point.x * sin(z),
                    point.z,
                )
            val aroundX =
                Vector(
                    aroundZ.x,
                    aroundZ.y * cos(x) - aroundZ.z * sin(x),
                    aroundZ.y * sin(x) + aroundZ.z * cos(x),
                )
            return Vector(
                aroundX.x * cos(y) + aroundX.z * sin(y),
                aroundX.y,
                aroundX.z * cos(y) - aroundX.x * sin(y),
            )
        }

        private fun cos(steps: Int): Double = cos(steps * STEP)

        private fun sin(steps: Int): Double = sin(steps * STEP)

        companion object {
            private const val STEP = 2 * PI / AnimBase.TURN_STEPS

            /** Returns the turn that gets a plate from one position to the other. */
            fun between(from: PlateAxes, to: PlateAxes): Turn {
                // Where each of the three directions of the model ends up.
                fun turned(direction: Vector): Vector =
                    to.across * (from.across dot direction) +
                        to.down * (from.down dot direction) +
                        to.out * (from.out dot direction)
                val x = turned(Vector(1.0, 0.0, 0.0))
                val y = turned(Vector(0.0, 1.0, 0.0))
                val z = turned(Vector(0.0, 0.0, 1.0))
                return Turn(
                    x = steps(asin((-z.y).coerceIn(-1.0, 1.0))),
                    y = steps(atan2(z.x, z.z)),
                    z = steps(atan2(-x.y, y.y)),
                )
            }

            /** From -128 to 127, because small numbers take up less space. */
            private fun steps(radians: Double): Int = (radians / STEP).roundToInt().toByte().toInt()
        }
    }
}
