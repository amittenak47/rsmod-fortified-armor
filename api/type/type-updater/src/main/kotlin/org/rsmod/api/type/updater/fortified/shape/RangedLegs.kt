package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.Limb
import org.rsmod.api.type.updater.fortified.Limb.Row
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMath
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Ribbon
import org.rsmod.api.type.updater.fortified.Rims

/** Metal knees on hide first, then flaps of hide with metal over the hips, then the calves. */
internal object RangedLegs : PieceShape {
    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        val skirt = Skirt.of(wearer)
        for (side in BodySide.entries) {
            addKnee(wearer, side, hasBack = skirt == Skirt.None)
            if (plates > 1) {
                addHip(wearer, side)
            }
            if (plates > 2 && skirt != Skirt.Long) {
                addCalf(wearer, side, skirt)
            }
        }
        if (plates > 2 && skirt == Skirt.Long) {
            MiddlePlate.draw(this, wearer)
        }
    }

    private fun PlateMesh.addKnee(wearer: Wearer, side: BodySide, hasBack: Boolean) {
        val leg = wearer.thigh(side)
        val flat = bumps(-0.5, 0.2, 1.0, 0.3, -0.5)
        // Hide is not cut straight, and the two sides are not the same.
        val hem =
            when (side) {
                BodySide.Right ->
                    bumps(-0.5 to 1.0, 0.2 to -1.0, 1.0 to 1.5, 0.3 to 0.0, -0.5 to -2.0)
                BodySide.Left ->
                    bumps(-0.5 to -1.5, 0.2 to 1.0, 1.0 to -0.5, 0.3 to 2.0, -0.5 to 0.0)
            }
        val front = listOf(Row(-74.0, 0.8, flat), Row(-62.0, 1.8, flat), Row(-48.0, 1.0, hem))
        val angles = degrees(-44, -16, 10, 40, 70)
        wrap(leg, angles, front, side.thigh, 2, Material.HIDE, Rims(top = false))
        if (hasBack) {
            val back = listOf(Row(-68.0, 1.2), Row(-62.0, 1.6), Row(-56.0, 1.2))
            val material = Material.HIDE.withThickness(1.3)
            wrap(leg, degrees(72, 115, 160, 205, 245), back, side.thigh, 2, material)
        }

        val raised = bumps(-1.0, 1.2, 3.6, 1.6, -0.8)
        val plate =
            listOf(
                Row(-69.5, 2.0, raised),
                Row(-64.0, 4.0, raised),
                Row(-58.0, 4.6, raised),
                Row(-52.5, 2.6, raised),
            )
        val thick = Material.METAL.withThickness(2.4)
        wrap(leg, degrees(-30, -10, 14, 40, 66), plate, side.thigh, 3, thick)
        stud(leg, 13.0, -60.0, 9.0, side.thigh, 4, width = 1.9, length = 1.5)
    }

    /**
     * A loose piece of hide on the hip.
     *
     * @property skew how much lower its front is than its back.
     */
    private class Flap(val angles: List<Double>, val hem: Double, val skew: Double)

    private val rightFlaps =
        listOf(
            Flap(degrees(-14, 18, 46), hem = -84.0, skew = 2.0),
            Flap(degrees(44, 70, 98), hem = -79.0, skew = -2.0),
            Flap(degrees(96, 122, 148), hem = -87.0, skew = 1.5),
            Flap(degrees(146, 162, 177), hem = -81.0, skew = 1.0),
        )

    private val leftFlaps =
        listOf(
            Flap(degrees(-14, 12, 38), hem = -80.0, skew = -2.0),
            Flap(degrees(36, 66, 100), hem = -86.0, skew = 2.0),
            Flap(degrees(98, 124, 148), hem = -82.0, skew = -1.5),
            Flap(degrees(146, 162, 177), hem = -85.0, skew = -1.0),
        )

    private fun PlateMesh.addHip(wearer: Wearer, side: BodySide) {
        val hip = wearer.hip(side)
        for (flap in if (side == BodySide.Right) rightFlaps else leftFlaps) {
            val hem = bumps(0.0 to -flap.skew, 0.3 to 1.0, 0.0 to flap.skew)
            val rows = listOf(Row(-110.0, 0.8), Row(-98.0, 2.2), Row(flap.hem, 3.6, hem))
            wrap(hip, flap.angles, rows, Joints.HIPS, 3, Material.HIDE, Rims(top = false))
        }

        val outer =
            listOf(
                Row(-111.0, 2.2),
                Row(-102.0, 4.2, bumps(0.0, 0.6, 1.4, 0.6, 0.0)),
                Row(
                    height = -91.0,
                    lift = 5.0,
                    bumps(-0.6 to -4.0, 0.4 to -1.0, 1.4 to 1.0, 0.4 to -1.0, -0.6 to -4.0),
                ),
            )
        val thick = Material.METAL.withThickness(2.4)
        wrap(hip, degrees(6, 34, 64, 94, 120), outer, Joints.HIPS, 4, thick)
        val behind =
            listOf(
                Row(-111.0, 2.2),
                Row(-102.0, 4.0, bumps(0.0, 0.8, 0.8, 0.0)),
                Row(-93.0, 4.6, bumps(-0.4 to -3.0, 0.8 to 0.0, 0.8 to 0.0, -0.4 to -3.0)),
            )
        val material = Material.METAL.withThickness(2.2)
        wrap(hip, degrees(128, 145, 160, 174), behind, Joints.HIPS, 4, material)
        for (angle in degrees(24, 102)) {
            stud(hip, angle, -105.0, 4.2, Joints.HIPS, 5, width = 1.8, length = 1.4)
        }
    }

    /** Hide over the calf, and one slim line down the outside of the shin. */
    private fun PlateMesh.addCalf(wearer: Wearer, side: BodySide, skirt: Skirt) {
        // Below a skirt only the shin itself should be measured.
        val shin = wearer.shin(side, farthest = if (skirt == Skirt.None) 18.0 else 12.0)
        val top = bumps(0.0 to 1.0, 0.0 to -0.5, 0.0 to -1.0, 0.0 to 0.0, 0.0 to 1.0)
        val calf =
            listOf(
                Row(-50.0, 1.0, top),
                Row(-40.0, 2.0, bumps(0.0, 0.6, 0.9, 0.6, 0.0)),
                Row(-20.0, 1.2),
            )
        val angles = degrees(95, 132, 170, 208, 245)
        wrap(shin, angles, calf, side.shin, 2, Material.HIDE.withThickness(1.4))

        val path = listOf(0.0 to -46.0, 0.0 to -34.0, 0.0 to -19.0)
        slab(
            grid =
                Ribbon.grid(
                    path = path,
                    width = 1.2,
                    overBody = { x, y, lift -> shin.pointOnLine(x, y, lift) },
                    lift = 0.7,
                    step = 14.0,
                ),
            outward = shin::outward,
            labels = label(side.shin),
            priority = 2,
            material = Material.LINE,
            rims = Rims(top = false, bottom = false),
        )
    }

    /** Returns a point that is [x] to the side of a line down the outside of the shin. */
    private fun Limb.pointOnLine(x: Double, y: Double, lift: Double) =
        (62 + x / 6.5 / PlateMath.RADIANS_PER_DEGREE).let { angle ->
            point(angle, y, distance(angle, y, area = 1.0) + lift)
        }
}
