package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Rims
import org.rsmod.api.type.updater.fortified.Surface
import org.rsmod.api.type.updater.fortified.Vec

/** Thick shoulders and the upper back first, then the whole arms, then the chest and belly. */
internal object MeleeTorso : PieceShape {
    private val pauldron = Pauldron()

    /** Sleeves swell out at the back of the elbow, for each of their 8 columns. */
    private val elbowSwelling = listOf(0.0, 0.3, 1.6, 2.6, 2.6, 1.2, 0.0, 0.0)

    /** From the left to the right side of the chest, and how far its middle stands out. */
    private val columns = listOf(-15.0, -8.0, 0.0, 8.0, 15.0)
    private val frontRidge = listOf(0.0, 1.2, 2.6, 1.2, 0.0)
    private val backRidge = listOf(0.0, 1.4, 0.6, 1.4, 0.0)

    private val material = Material.METAL.withThickness(2.4)

    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        for (side in BodySide.entries) {
            pauldron.draw(this, wearer, side)
            addSleeve(wearer, side, isLong = plates > 1)
        }
        if (plates < 3) {
            addYoke(wearer, isShort = plates == 1)
            return
        }
        addPlate(wearer, Surface.View.Front, belly, frontRidge, priority = 5, hasTop = false)
        val upper = addPlate(wearer, Surface.View.Front, chest, frontRidge, priority = 6)
        addStuds(wearer, Surface.View.Front, listOf(upper[1], upper[3]))
        addPlate(wearer, Surface.View.Back, belly, backRidge, priority = 5, hasTop = false)
        val back = addUpperBack(wearer)
        addStuds(wearer, Surface.View.Back, listOf(back[1], back[5]))
    }

    /**
     * One closed sleeve down the arm. Its rows follow the two joints of the arm, so that it bends
     * at the elbow without a gap.
     */
    private fun PlateMesh.addSleeve(wearer: Wearer, side: BodySide, isLong: Boolean) {
        val down = wearer.armsDown
        val arm = wearer.arm(side)
        val rows =
            if (isLong) {
                listOf(
                    SleeveRow(-149 + down, 1.4),
                    SleeveRow(-141 + down, 2.6),
                    SleeveRow(-135 + down, 2.8, swell = 0.5),
                    SleeveRow(-130.5 + down, 2.8, swell = 1.0),
                    SleeveRow(-125 + down, 2.4, swell = 0.4),
                    SleeveRow(-114.5 + down, 2.2),
                )
            } else {
                listOf(
                    SleeveRow(-149 + down, 1.4),
                    SleeveRow(-143 + down, 2.4),
                    SleeveRow(-137 + down, 2.8),
                )
            }
        sleeve(
            limb = arm,
            rows = rows,
            label = { height -> if (height < -132 + down) side.upperArm else side.forearm },
            priorities = sleevePriorities(outward = 1.0),
            material = Material.METAL.withThickness(1.8),
            swelling = elbowSwelling,
            rims = Rims(top = false),
        )
        if (isLong) {
            stud(
                arm,
                degrees = 112.0,
                height = -130.5 + down,
                distance = 5.2,
                side.forearm,
                LAST_PRIORITY,
                width = 2.0,
                length = 1.6,
                area = 1.0,
            )
        }
    }

    /** A panel between the shoulder blades, while there is no plate on the whole back. */
    private fun PlateMesh.addYoke(wearer: Wearer, isShort: Boolean) {
        val panel =
            BackPanel(
                wearer,
                listOf(
                    BackPanel.Row(-162.0, 10.5, lift = 1.2, swell = 0.2, curve = -3.0),
                    BackPanel.Row(-157.0, 16.0, lift = 2.0, swell = 0.9, curve = -2.0),
                    BackPanel.Row(-149.0, 19.0, lift = 2.4, swell = 1.8, curve = -1.0),
                    BackPanel.Row(
                        height = if (isShort) -139.0 else -128.0,
                        halfWidth = if (isShort) 17.5 else 13.5,
                        lift = 2.0,
                        swell = 1.6,
                        curve = -3.0,
                        tip = 5.0,
                    ),
                ),
            )
        panel.draw(this, priority = 5, Material.METAL)
        for (side in BodySide.entries) {
            val point = panel.point(side.sign * 10, -155.0, lift = 1.0)
            stud(point, panel.outward(point), Joints.CHEST, 6, width = 1.9, height = 1.5)
        }
    }

    /**
     * One row of a plate on the chest or the back.
     *
     * @property width how wide it is, where `1.0` is the normal width.
     * @property curve how much lower the sides are than the middle.
     * @property swell how far the muscles of the back stand out.
     */
    private class Row(
        val height: Double,
        val width: Double,
        val lift: Double,
        val curve: Double,
        val swell: Double = 0.0,
    )

    private val belly =
        listOf(
            Row(-136.0, width = 0.9, lift = 1.2, curve = -3.0),
            Row(-124.0, width = 0.92, lift = 2.6, curve = -2.0),
            Row(-112.0, width = 1.02, lift = 2.8, curve = -4.0),
        )

    private val chest =
        listOf(
            Row(-161.0, width = 0.72, lift = 2.2, curve = -3.0),
            Row(-155.0, width = 0.96, lift = 3.4, curve = -2.0),
            Row(-143.0, width = 1.0, lift = 4.6, curve = -1.0),
            Row(-134.0, width = 0.94, lift = 4.4, curve = -3.0),
            Row(-126.0, width = 0.8, lift = 4.0, curve = -7.0),
        )

    private val upperBack =
        listOf(
            Row(-162.0, width = 0.66, lift = 1.8, curve = -3.0, swell = 0.2),
            Row(-156.0, width = 1.02, lift = 3.0, curve = -2.0, swell = 1.0),
            Row(-148.0, width = 1.26, lift = 3.6, curve = -1.0, swell = 2.0),
            Row(-140.0, width = 1.24, lift = 3.8, curve = 0.0, swell = 2.4),
            Row(-132.0, width = 1.0, lift = 3.4, curve = 0.0, swell = 1.9),
            Row(-124.0, width = 0.66, lift = 3.0, curve = -5.0, swell = 0.8),
        )

    /** Returns the depth of the armor, but never one that is closer to the body than [body]. */
    private fun Surface.depthOver(x: Double, y: Double, body: Double): Double =
        min(closest(x, y, distance = 2.0) ?: -10.0, body)

    private fun outward(side: Surface): (Vec) -> Vec = { Vec(it.x * 0.02, 0.0, side.outward.z) }

    /** Returns the second row of points, which is where the studs go. */
    private fun PlateMesh.addPlate(
        wearer: Wearer,
        view: Surface.View,
        rows: List<Row>,
        ridge: List<Double>,
        priority: Int,
        hasTop: Boolean = true,
    ): List<Vec> {
        val side = wearer.piece.surface(view)
        val grid =
            rows.map { row ->
                columns.zip(ridge) { column, out ->
                    val x = column * row.width
                    val depth = side.depthOver(x, row.height, body = -9.0) - row.lift - out
                    side.point(x, row.height + column * column / 225 * row.curve, depth)
                }
            }
        slab(
            grid = grid,
            outward = outward(side),
            labels = label(Joints.CHEST),
            priority = priority,
            material = material,
            rims = Rims(top = hasTop),
        )
        return grid[1]
    }

    /** The plate over the shoulder blades, which follows the muscles at both sides of the back. */
    private fun PlateMesh.addUpperBack(wearer: Wearer): List<Vec> {
        val back = wearer.piece.surface(Surface.View.Back)
        val grid =
            upperBack.map { row ->
                listOf(-15.0, -11.0, -5.5, 0.0, 5.5, 11.0, 15.0).map { column ->
                    val x = column * row.width
                    val side = abs(column) / 15
                    val swell =
                        when {
                            column == 0.0 -> 0.0
                            side < 0.5 -> 1.0
                            side < 0.9 -> 1.25
                            else -> 0.0
                        }
                    val body = -9 + 5.5 * max(side - 0.5, 0.0) * 2
                    val lift = row.lift * (1 - 0.35 * max(side - 0.7, 0.0) / 0.3)
                    val depth = back.depthOver(x, row.height, body) - lift - row.swell * swell
                    back.point(x, row.height + side * side * row.curve, depth)
                }
            }
        slab(
            grid = grid,
            outward = outward(back),
            labels = label(Joints.CHEST),
            priority = 6,
            material = material,
        )
        return grid[1]
    }

    private fun PlateMesh.addStuds(wearer: Wearer, view: Surface.View, points: List<Vec>) {
        val outward = wearer.piece.surface(view).outward
        for (point in points) {
            stud(point, outward, Joints.CHEST, 6, width = 1.9, height = 1.5)
        }
    }
}
