package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.Limb.Row
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh

/** Metal on hide at the front of the ankles. More plates add a stud. */
internal object RangedFeet : PieceShape {
    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        // Not later than needed, or the plate on the far foot would show through the near one.
        val priority = wearer.piece.priority(base = 1, highest = 2)
        val hide = listOf(Row(-18.0, 1.4), Row(-8.0, 1.0, bumps(0.0, 0.3, 1.2, 0.3, 0.0)))
        val metal =
            listOf(
                Row(-18.5, 2.8),
                Row(-13.5, 3.4, bumps(-0.6, 0.4, 1.8, 0.4, -0.6)),
                Row(-8.5, 2.0, bumps(-0.4, 0.3, 1.6, 0.3, -0.4)),
            )
        for (side in BodySide.entries) {
            val foot = wearer.foot(side)
            val around = degrees(-80, -40, 0, 40, 80)
            wrap(foot, around, hide, side.shin, priority, Material.HIDE)
            wrap(foot, degrees(-40, -14, 14, 42, 68), metal, side.shin, priority)
            if (plates > 1) {
                stud(foot, 14.0, -14.0, 5.2, side.shin, priority + 1, width = 1.7, length = 1.3)
            }
        }
    }
}
