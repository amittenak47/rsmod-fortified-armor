package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.Limb.Row
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Rims
import org.rsmod.api.type.updater.fortified.Surface
import org.rsmod.api.type.updater.fortified.Vec

/** The front of the ankles first, then the heels, then the toes. */
internal object MeleeFeet : PieceShape {
    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        // Not later than needed, or the plate on the far foot would show through the near one.
        val priority = wearer.piece.priority(base = 1, highest = 2)
        val raised = bumps(0.0, 0.3, 1.6, 0.3, 0.0)
        val ankle = listOf(Row(-18.0, 2.0), Row(-13.0, 1.8, raised), Row(-8.0, 1.0, raised))
        val heel = listOf(Row(-17.0, 2.0), Row(-10.0, 1.0), Row(-4.0, 0.6))
        for (side in BodySide.entries) {
            val foot = wearer.foot(side)
            val ankleMaterial = Material.METAL.withThickness(1.8)
            wrap(foot, degrees(-80, -40, 0, 40, 80), ankle, side.shin, priority, ankleMaterial)
            if (plates > 1) {
                wrap(
                    foot,
                    degrees(125, 152, 180, 208, 235),
                    heel,
                    side.shin,
                    priority,
                    Material.METAL.withThickness(1.6),
                    rims = Rims(first = false, last = false),
                )
            }
            if (plates > 2) {
                addToes(wearer, side, priority)
            }
        }
    }

    private fun PlateMesh.addToes(wearer: Wearer, side: BodySide, priority: Int) {
        val top = wearer.piece.surface(Surface.View.Top)
        fun point(column: Double, z: Double, lift: Double): Vec {
            val x = side.sign * 9 + column
            val armor = top.closest(x, -z, distance = 1.0) ?: 2.0
            val ridge = if (column == 0.0) 1.4 else 0.0
            return Vec(x, armor - lift - ridge, z)
        }
        val grid =
            listOf(-19.0 to 1.6, -14.0 to 2.4, -8.0 to 2.6).map { (z, lift) ->
                listOf(-5.0, 0.0, 5.0).map { point(it, z, lift) }
            }
        slab(grid, { Vec(0.0, -1.0, 0.0) }, label(side.toes), priority)
    }
}
