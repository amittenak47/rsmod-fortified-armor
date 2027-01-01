package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.Limb
import org.rsmod.api.type.updater.fortified.PlateShapes.Sex
import org.rsmod.api.type.updater.fortified.WornPiece

/** The joints in the middle of the body that plates follow in animations. */
internal object Joints {
    const val HEAD = 1
    const val HIPS = 41
    const val CHEST = 59
    const val SHIELD = 194

    /** Moves in the same way as the right hand. Armor itself does not use it. */
    const val RIGHT_HAND = 200

    /** Some shields have a joint of their own. Plates do not use it, but have to avoid it. */
    const val LARGE_SHIELD = 161
}

/**
 * The two halves of the body, with the joints that plates follow there.
 *
 * @property sign the right half is where `x` is below zero.
 * @property arm all joints of the worn models that are a part of this arm. The client turns other
 *   parts around some of them, so plates only follow [upperArm] and [forearm].
 */
internal enum class BodySide(
    val sign: Double,
    val upperArm: Int,
    val forearm: Int,
    val thigh: Int,
    val shin: Int,
    val toes: Int,
    val arm: Set<Int>,
) {
    Right(-1.0, 20, 19, 44, 83, 45, setOf(17, 18, 19, 20, 21, 27)),
    Left(1.0, 26, 22, 43, 82, 46, setOf(22, 23, 24, 25, 26, 28));

    private val joints = setOf(upperArm, forearm, thigh, shin, toes)

    companion object {
        /** Returns the side that a [joint] belongs to, or `null` if that is the middle. */
        fun of(joint: Int): BodySide? = entries.firstOrNull { joint in it.joints }
    }
}

/** A [piece] of armor together with the body of the man or the woman who wears it. */
internal class Wearer(val piece: WornPiece, sex: Sex) {
    val isWoman: Boolean = sex == Sex.Woman

    /** The arms of a woman are closer to the body by this much. */
    val armsIn: Double = if (isWoman) 5.0 else 0.0

    /** The elbows and wrists of a woman are lower by this much. */
    val armsDown: Double = if (isWoman) 4.0 else 0.0

    /** See [Limb.Place] for the numbers. */
    fun arm(side: BodySide, x: Double, z: Double, farthest: Double, bare: Double): Limb =
        piece.limb(Limb.Place(side.sign * (x - armsIn), z, side.sign, farthest, bare, side.arm))

    /** The whole arm, for sleeves that reach over the elbow. */
    fun arm(side: BodySide): Limb = arm(side, x = 27.0, z = 1.2, farthest = 17.0, bare = 5.8)

    /** The arm close to the hand, for gloves. */
    fun wrist(side: BodySide): Limb = arm(side, x = 28.5, z = 1.0, farthest = 14.0, bare = 5.0)

    fun leg(side: BodySide, z: Double, farthest: Double, bare: Double): Limb =
        piece.limb(Limb.Place(side.sign * 9, z, side.sign, farthest, bare))

    fun thigh(side: BodySide): Limb = leg(side, z = 0.0, farthest = 22.0, bare = 8.0)

    fun hip(side: BodySide): Limb = leg(side, z = 0.0, farthest = 30.0, bare = 10.0)

    fun shin(side: BodySide, farthest: Double = 18.0): Limb =
        leg(side, z = 2.0, farthest = farthest, bare = 7.0)

    fun foot(side: BodySide): Limb = leg(side, z = 1.0, farthest = 18.0, bare = 7.0)
}
