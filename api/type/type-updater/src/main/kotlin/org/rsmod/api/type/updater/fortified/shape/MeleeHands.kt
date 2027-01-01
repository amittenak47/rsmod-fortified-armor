package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.Limb.Row
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh

/** A cuff around the wrist, which gets longer with the second plate and a stud with the third. */
internal object MeleeHands : PieceShape {
    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        val down = wearer.armsDown
        val rows =
            if (plates == 1) {
                listOf(Row(-116.5 + down, 4.2), Row(-111 + down, 2.6), Row(-105 + down, 2.2))
            } else {
                listOf(Row(-118 + down, 4.8), Row(-111 + down, 2.9), Row(-102.5 + down, 2.2))
            }
        for (side in BodySide.entries) {
            val wrist = wearer.wrist(side)
            val grid =
                rows.map { row ->
                    SLEEVE.map { angle ->
                        val distance = wrist.distance(angle, row.height, area = 1.0) + row.lift
                        wrist.point(angle, row.height, distance)
                    }
                }
            slab(
                grid = grid,
                outward = wrist::outward,
                labels = label(side.forearm),
                priority = ARM_PRIORITY,
                material = Material.METAL.withThickness(1.8),
                isLoop = true,
                columnPriorities = sleevePriorities(outward = 0.5),
            )
            if (plates > 2) {
                stud(
                    wrist,
                    degrees = 90.0,
                    height = -111 + down,
                    distance = 3.2,
                    side.forearm,
                    LAST_PRIORITY,
                    width = 1.9,
                    length = 1.5,
                )
            }
        }
    }
}
