package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt
import org.rsmod.api.type.updater.fortified.Limb.Row
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Ribbon
import org.rsmod.api.type.updater.fortified.Rims
import org.rsmod.api.type.updater.fortified.Surface
import org.rsmod.api.type.updater.fortified.Vec

/**
 * Small metal shoulders over hide first, then the arms, then slim lines on the chest. Each plate
 * also makes the hide on the back longer, with one more pair of metal plates on it.
 */
internal object RangedTorso : PieceShape {
    private val pauldron = Pauldron(bulk = 0.55, size = 0.7, isFine = false)

    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        for (side in BodySide.entries) {
            addSleeveEnd(wearer, side)
            pauldron.draw(this, wearer, side)
            if (plates > 1) {
                addForearm(wearer, side)
            }
        }
        val back = addHideOnBack(wearer, plates)
        for (side in BodySide.entries) {
            // The lowest one first, so that the ones above it lie on top.
            for (strip in strips.take(plates).reversed()) {
                addStrip(back, side, strip)
            }
        }
        if (plates > 2) {
            addLines(wearer, back)
        }
    }

    /** Hide that hangs from under the metal shoulder, with an uneven hem. */
    private fun PlateMesh.addSleeveEnd(wearer: Wearer, side: BodySide) {
        val arm = wearer.arm(side, x = 26.0, z = 1.0, farthest = 24.0, bare = 6.0)
        val middle = -144 + 1.5 * wearer.armsDown
        val angles = degrees(0, 45, 90, 135, 180)
        val distances =
            angles.map { maxOf(arm.distance(it, middle - 3), arm.distance(it, middle + 4), 6.0) }
        val hem =
            when (side) {
                BodySide.Right -> listOf(0.0, 2.5, -1.0, 1.5, -1.5)
                BodySide.Left -> listOf(1.5, -1.0, 2.0, 0.0, 2.5)
            }
        val top =
            angles.zip(distances) { angle, distance ->
                arm.point(angle, middle - 5, distance + 1.0)
            }
        val bottom =
            angles.indices.map { arm.point(angles[it], middle + 9 + hem[it], distances[it] + 2.4) }
        slab(
            grid = listOf(top, bottom),
            outward = arm::outward,
            labels = label(side.upperArm),
            priority = ARM_PRIORITY,
            material = Material.HIDE.withThickness(1.6),
            rims = Rims(top = false),
        )
    }

    /** One closed sleeve of hide, with a metal plate on the elbow and one below it. */
    private fun PlateMesh.addForearm(wearer: Wearer, side: BodySide) {
        val down = wearer.armsDown
        val arm = wearer.arm(side, x = 27.5, z = 1.5, farthest = 17.0, bare = 5.5)
        sleeve(
            limb = arm,
            rows = listOf(SleeveRow(-128 + down, 1.6), SleeveRow(-113.5 + down, 2.0)),
            label = { side.forearm },
            priorities = sleevePriorities(outward = 1.0),
            material = Material.HIDE.withThickness(1.4),
            rims = Rims(top = false),
        )

        val elbow =
            listOf(
                Row(-138 + down, 1.6),
                Row(-133.5 + down, 3.6, bumps(0.0, 1.2, 1.4, 0.0)),
                Row(-129.5 + down, 4.2, bumps(0.0, 2.2, 2.2, 0.0)),
                Row(-125 + down, 2.4),
            )
        val elbowAngles = degrees(20, 68, 116, 164)
        val grid = arm.wrap(elbowAngles, elbow)
        slab(
            grid = grid,
            outward = arm::outward,
            labels = label(side.forearm),
            priority = ARM_PRIORITY,
            material = Material.METAL.withThickness(2.4),
            columnPriorities = armPriorities(elbowAngles, outward = 0.5),
        )
        val middle = Vec.middle(grid[2][1], grid[2][2])
        stud(middle, arm.outward(middle), side.forearm, LAST_PRIORITY, 1.9, 1.5)

        val outside =
            listOf(
                Row(-123 + down, 2.8),
                Row(-118 + down, 3.8, bumps(0.0, 0.8, 0.8, 0.0)),
                Row(-113.5 + down, 3.4),
            )
        val outsideAngles = degrees(50, 80, 110, 140)
        wrap(
            arm,
            outsideAngles,
            outside,
            side.forearm,
            ARM_PRIORITY,
            rims = Rims(top = false),
            columnPriorities = armPriorities(outsideAngles, outward = 0.5),
        )
    }

    private val hide =
        listOf(
            BackPanel.Row(-162.0, halfWidth = 9.5, lift = 0.8, swell = 0.2, curve = -2.0),
            BackPanel.Row(-156.0, halfWidth = 17.5, lift = 1.3, swell = 1.3, curve = -1.0),
            BackPanel.Row(-147.0, halfWidth = 20.0, lift = 1.5, swell = 2.5, curve = 0.0),
            BackPanel.Row(-131.0, halfWidth = 17.6, lift = 1.3, swell = 1.8, curve = 0.0),
            BackPanel.Row(-114.0, halfWidth = 15.4, lift = 0.8, swell = 0.0, curve = 0.0),
        )

    /** The hide is short at first, and goes down to the waist with all plates. */
    private fun PlateMesh.addHideOnBack(wearer: Wearer, plates: Int): BackPanel {
        val hem = listOf(-141.0, -131.0, -115.0)[plates - 1]
        val panel = BackPanel(wearer, hide)
        val last =
            BackPanel.Row(
                height = hem,
                halfWidth = panel.halfWidthAt(hem),
                lift = panel.liftAt(hem),
                swell = panel.swellAt(hem),
                curve = -2.0,
                tip = if (plates < 3) 4.0 else 0.0,
            )
        val rows = hide.filter { it.height < hem - 3 } + last
        panel.draw(this, priority = 4, Material.BODY, rows, rims = Rims(top = false))
        return panel
    }

    /**
     * A metal plate on a line down the back.
     *
     * @property from where it starts, as a part of the whole line.
     * @property width the distance from its middle to each side at the start.
     */
    private class Strip(val from: Double, val to: Double, val width: Double, val endWidth: Double)

    private val strips =
        listOf(
            Strip(from = 0.0, to = 0.42, width = 5.8, endWidth = 6.0),
            Strip(from = 0.34, to = 0.73, width = 6.0, endWidth = 5.4),
            Strip(from = 0.66, to = 1.0, width = 5.4, endWidth = 4.6),
        )

    private const val SHOULDER_X = 17.6
    private const val SHOULDER_Y = -157.0
    private const val WAIST_X = 6.4
    private const val WAIST_Y = -114.0

    /**
     * Adds a plate on the line from the back of the shoulder to the waist, so that both sides
     * together look like a V. The middle stays free, because a backpack covers it.
     */
    private fun PlateMesh.addStrip(back: BackPanel, side: BodySide, strip: Strip) {
        val lineX = WAIST_X - SHOULDER_X
        val lineY = WAIST_Y - SHOULDER_Y
        val length = sqrt(lineX * lineX + lineY * lineY)
        val alongX = lineX / length
        val alongY = lineY / length

        fun row(at: Double, width: Double, lift: Double, tip: Double): List<Vec> =
            listOf(-1.0, 0.0, 1.0).map { column ->
                val middle = 1 - abs(column)
                val distance = at * length + middle * tip
                val x = SHOULDER_X + alongX * distance - alongY * column * width
                val y = SHOULDER_Y + alongY * distance + alongX * column * width
                back.point(side.sign * x, y, lift + middle * 1.2)
            }

        val middleWidth = (strip.width + strip.endWidth) / 2
        val grid =
            listOf(
                row(strip.from, strip.width * 0.8, lift = 1.0, tip = 0.0),
                row(strip.from + 0.07, strip.width, lift = 2.2, tip = 0.0),
                row((strip.from + strip.to) / 2, middleWidth, lift = 2.8, tip = 0.6),
                row(strip.to, strip.endWidth * 0.9, lift = 3.0, tip = 2.6),
            )
        slab(
            grid = grid,
            outward = back::outward,
            labels = label(Joints.CHEST),
            priority = 6,
            material = Material.METAL.withThickness(1.8),
            rims = Rims(top = strip.from == 0.0),
        )
        val middle = Vec.middle(grid[1][1], grid[2][1])
        stud(middle, back.outward(middle), Joints.CHEST, 7, width = 1.7, height = 1.4)
    }

    /** A line on the body, with the distance from its middle to each side. */
    private class Line(val width: Double, vararg val path: Pair<Double, Double>)

    /** They come closer together at the waist, like the body does. */
    private val linesOnChest =
        listOf(
            Line(1.35, 9.5 to -160.0, 10.0 to -148.0, 7.5 to -134.0, 5.0 to -119.0),
            Line(1.35, -9.5 to -160.0, -10.0 to -148.0, -7.5 to -134.0, -5.0 to -119.0),
            Line(1.2, 15.0 to -143.0, 13.5 to -132.0, 11.5 to -119.0),
            Line(1.2, -15.0 to -143.0, -13.5 to -132.0, -11.5 to -119.0),
        )

    /** Is only seen while no backpack is worn. */
    private val spine = Line(1.3, 0.0 to -158.0, 0.0 to -117.0)

    private fun PlateMesh.addLines(wearer: Wearer, back: BackPanel) {
        val front = wearer.piece.surface(Surface.View.Front)
        fun pointOnChest(x: Double, y: Double, lift: Double): Vec {
            val armor = min(front.closest(x, y, distance = 2.0) ?: -9.0, -8.0)
            return front.point(x, y, armor - lift)
        }
        fun add(line: Line, overBody: (Double, Double, Double) -> Vec, out: (Vec) -> Vec, at: Int) =
            slab(
                grid =
                    Ribbon.grid(line.path.toList(), line.width, overBody, lift = 0.8, step = 14.0),
                outward = out,
                labels = label(Joints.CHEST),
                priority = at,
                material = Material.LINE,
                rims = Rims(top = false, bottom = false),
            )
        for (line in linesOnChest) {
            add(line, ::pointOnChest, { front.outward }, at = 4)
        }
        add(spine, back::point, back::outward, at = 5)
    }
}
