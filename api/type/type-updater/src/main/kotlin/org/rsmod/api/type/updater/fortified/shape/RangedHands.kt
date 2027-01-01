package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.Limb.Row
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh

/** A closed cuff of hide, with metal on the outside of the wrist. More plates add a stud. */
internal object RangedHands : PieceShape {
    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        val down = wearer.armsDown
        for (side in BodySide.entries) {
            val wrist = wearer.wrist(side)
            sleeve(
                limb = wrist,
                rows = listOf(SleeveRow(-114.5 + down, 2.2), SleeveRow(-102.5 + down, 1.3)),
                label = { side.forearm },
                priorities = sleevePriorities(outward = 1.0),
                material = Material.HIDE.withThickness(1.4),
            )
            val angles = degrees(30, 65, 100, 135, 170)
            val plate =
                listOf(
                    Row(-113.5 + down, 3.8),
                    Row(-108 + down, 3.8, bumps(0.0, 0.6, 1.2, 0.6, 0.0)),
                    Row(-103.5 + down, 2.4),
                )
            wrap(
                wrist,
                angles,
                plate,
                side.forearm,
                ARM_PRIORITY,
                columnPriorities = armPriorities(angles, outward = 0.4),
            )
            if (plates > 1) {
                stud(
                    wrist,
                    degrees = 100.0,
                    height = -109 + down,
                    distance = 4.6,
                    side.forearm,
                    LAST_PRIORITY,
                    width = 1.7,
                    length = 1.3,
                )
            }
        }
    }
}
