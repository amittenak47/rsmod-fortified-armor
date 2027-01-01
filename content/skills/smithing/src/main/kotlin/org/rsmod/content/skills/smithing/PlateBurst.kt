package org.rsmod.content.skills.smithing

import org.rsmod.content.skills.smithing.configs.smithing_spotanims
import org.rsmod.game.proj.ProjAnim
import org.rsmod.map.CoordGrid

/** The pieces of metal that fly off a player when a plate breaks. */
internal object PlateBurst {
    /** Every side of the player, in an order that spreads out the first few. */
    private val sides = listOf(1 to 1, -1 to 0, 0 to -1, -1 to 1, 1 to 0, 0 to 1, -1 to -1, 1 to -1)

    /** The pieces of a single plate, for when there are others left on the same armor. */
    const val FEW = 3

    /** The pieces for the last plate on a piece of armor, one to every side. */
    val ALL = sides.size

    /** Returns [count] pieces that fly from [centre] to the tiles around it and land there. */
    fun pieces(centre: CoordGrid, count: Int): List<ProjAnim> =
        sides.take(count).mapIndexed { index, (x, z) ->
            ProjAnim(
                spotanim = smithing_spotanims.shrapnel.id,
                startHeight = CHEST_HEIGHT,
                endHeight = 0,
                startTime = 0,
                // Not all of them land at the same time.
                endTime = SHORTEST_FLIGHT + (index * 7) % 15,
                angle = if (index % 2 == 0) HIGH_ARC else LOW_ARC,
                progress = 0,
                sourceIndex = 0,
                targetIndex = 0,
                startCoord = centre,
                endCoord = centre.translate(x, z),
            )
        }

    private const val CHEST_HEIGHT = 25
    private const val HIGH_ARC = 40
    private const val LOW_ARC = 20

    /** In client cycles, of which there are 30 in one game cycle. */
    private const val SHORTEST_FLIGHT = 24
}
