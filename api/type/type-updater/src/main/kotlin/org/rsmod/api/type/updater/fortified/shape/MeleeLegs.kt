package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.Limb.Row
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh

/** Raised knees first, then plates over the hips, then closed guards around the shins. */
internal object MeleeLegs : PieceShape {
    private val thin = Material.METAL.withThickness(1.8)

    private val front = degrees(-36, -14, 8, 36, 62)
    private val flat = bumps(-0.4, 0.3, 1.4, 0.4, -0.4)
    private val raised = bumps(-1.6, 1.2, 4.2, 1.4, -1.4)

    /** Shins are fuller at the back. */
    private val calf = listOf(2.2, 1.0, 0.0, 0.3, 1.3, 1.3, 0.3, 0.0, 1.0)

    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        val skirt = Skirt.of(wearer)
        for (side in BodySide.entries) {
            addKnee(wearer, side)
            if (plates > 1) {
                addHip(wearer, side)
                if (skirt == Skirt.None) {
                    addBackOfThigh(wearer, side)
                }
                val hip = wearer.hip(side)
                for (angle in degrees(16, 64)) {
                    stud(hip, angle, -105.0, 2.4, Joints.HIPS, 4, width = 1.7, length = 1.4)
                }
            }
            if (plates > 2 && skirt != Skirt.Long) {
                addShin(wearer, side)
            }
        }
        if (plates > 2 && skirt == Skirt.Long) {
            MiddlePlate.draw(this, wearer)
        }
    }

    private fun PlateMesh.addKnee(wearer: Wearer, side: BodySide) {
        val leg = wearer.thigh(side)
        val aboveKnee = listOf(Row(-75.0, 0.8, flat), Row(-69.0, 2.2, flat))
        wrap(leg, front, aboveKnee, side.thigh, 2, thin)
        val knee =
            listOf(
                Row(-68.0, 1.8, flat),
                Row(-63.0, 3.4, raised),
                Row(-58.0, 4.6, raised),
                Row(-52.0, 1.8, flat),
            )
        wrap(leg, front, knee, side.thigh, 3)
        // A small wing on the outside of the knee.
        val wing = listOf(Row(-65.0, 1.0), Row(-60.0, 3.0, bumps(0.0, 1.2, 0.0)), Row(-55.0, 1.0))
        wrap(leg, degrees(52, 76, 100), wing, side.thigh, 3, thin)
        stud(leg, 8.0, -59.0, 9.0, side.thigh, 4, width = 1.8, length = 1.4)
    }

    /** One large plate over each hip, and another one behind it. */
    private fun PlateMesh.addHip(wearer: Wearer, side: BodySide) {
        val hip = wearer.hip(side)
        val outer =
            listOf(
                Row(-111.0, 1.0),
                Row(-100.0, 2.6, bumps(0.0, 0.4, 1.4, 0.4, 0.0)),
                Row(
                    height = -84.0,
                    lift = 4.0,
                    bumps(0.0 to -7.0, 0.4 to -2.0, 1.6 to 2.0, 0.4 to -2.0, 0.0 to -7.0),
                ),
            )
        val material = Material.METAL.withThickness(2.2)
        wrap(hip, degrees(-8, 16, 40, 64, 88), outer, Joints.HIPS, 3, material)
        val behind =
            listOf(
                Row(-112.0, 1.2),
                Row(-102.0, 2.8, bumps(0.0, 0.4, 1.2, 0.6, 0.0)),
                Row(
                    height = -88.0,
                    lift = 4.0,
                    bumps(0.0 to -5.0, 0.4 to -1.0, 1.4 to 2.0, 0.6 to 0.0, 0.0 to -3.0),
                ),
            )
        wrap(hip, degrees(98, 118, 138, 158, 176), behind, Joints.HIPS, 3)
    }

    /** Ends above the back of the knee, so that the leg can bend there. */
    private fun PlateMesh.addBackOfThigh(wearer: Wearer, side: BodySide) {
        val rows =
            listOf(
                Row(-79.0, 1.0),
                Row(-72.0, 1.6, bumps(0.0, 0.3, 0.6, 0.3, 0.0)),
                Row(-64.0, 1.2),
            )
        val angles = degrees(112, 142, 172, 202, 232)
        val material = Material.METAL.withThickness(1.6)
        wrap(wearer.thigh(side), angles, rows, side.thigh, 2, material)
    }

    private fun PlateMesh.addShin(wearer: Wearer, side: BodySide) {
        val shin = wearer.shin(side)
        fun calf(share: Double) = bumps(*calf.map { it * share }.toDoubleArray())
        val rows =
            listOf(
                Row(-50.0, 1.6, calf(0.6)),
                Row(-43.0, 2.0, calf(1.0)),
                Row(-34.0, 1.8, calf(1.0)),
                Row(-20.0, 1.5, calf(0.5)),
            )
        wrap(shin, circle(step = 40), rows, side.shin, 2, thin, isLoop = true)
        stud(shin, 2.0, -25.0, 4.6, side.shin, 3, width = 1.6, length = 1.3)
    }
}
