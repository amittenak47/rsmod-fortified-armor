package org.rsmod.api.type.updater.fortified

import org.rsmod.api.type.updater.fortified.shape.Joints

/**
 * Joints for points that are added to armor next to one of the [PlateShapes.PIVOTS].
 *
 * The client turns parts of the body around the average place of these, so new points must not use
 * them. But for each of them there is another joint that the client moves in the same way, and
 * turns nothing around.
 */
internal object JointPartners {
    private val partners: Map<Int, Int> =
        mapOf(
            0 to 137,
            // The chest, and the shoulders and hips from the chest down.
            2 to 8,
            3 to 1,
            6 to 4,
            9 to 8,
            10 to 8,
            13 to 15,
            14 to 16,
            29 to 4,
            86 to 8,
            // The elbow, shoulder and hand of each arm.
            17 to 20,
            21 to 20,
            27 to Joints.RIGHT_HAND,
            23 to 26,
            25 to 26,
            28 to Joints.SHIELD,
            // The knee, ankle and hip of each leg.
            31 to 83,
            34 to 44,
            42 to 166,
            48 to 32,
            35 to 43,
            37 to 82,
            40 to 43,
            47 to 38,
            39 to 57,
        )

    init {
        check(partners.keys == PlateShapes.PIVOTS)
        check(partners.values.none { it in PlateShapes.PIVOTS })
    }

    fun of(joint: Int): Int = partners[joint] ?: joint
}
