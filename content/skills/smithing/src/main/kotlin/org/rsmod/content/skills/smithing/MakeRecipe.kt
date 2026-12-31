package org.rsmod.content.skills.smithing

import org.rsmod.content.skills.smithing.configs.smithing_seqs
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.seq.SeqType

/**
 * Something that is made one at a time, for as many as the player picked in the "make" menu.
 *
 * @property input the material, of which one is used up each time.
 * @property cycles the game cycles that it takes to make one.
 */
internal data class MakeRecipe(
    val input: ObjType,
    val output: ObjType,
    val outputCount: Int,
    val cycles: Int,
    val anim: SeqType,
    val message: String,
) {
    companion object {
        /** Bars into shards, at a furnace. */
        val shards: List<MakeRecipe> =
            ShardMetal.entries.map {
                MakeRecipe(
                    input = it.bar,
                    output = it.shards,
                    outputCount = ShardRecipe.SHARDS_PER_BAR,
                    cycles = ShardRecipe.CYCLES_PER_BAR,
                    anim = smithing_seqs.furnace,
                    message =
                        "You melt the bar down into ${ShardRecipe.SHARDS_PER_BAR} " +
                            "${it.displayName} shards.",
                )
            }

        /** Armor plates into fortified plates, at an anvil. */
        val fortifiedPlates: List<MakeRecipe> =
            ShardMetal.entries.map {
                MakeRecipe(
                    input = it.armorPlate,
                    output = it.fortifiedPlate,
                    outputCount = 1,
                    cycles = ShardRecipe.CYCLES_PER_PLATE,
                    anim = smithing_seqs.anvil,
                    message = "You shape the armor plate into a fortified plate.",
                )
            }

        /** Gems into studs, with a chisel. */
        val studs: List<MakeRecipe> =
            StudGem.entries.map {
                MakeRecipe(
                    input = it.gem,
                    output = it.studs,
                    outputCount = ShardRecipe.STUDS_PER_GEM,
                    cycles = ShardRecipe.CYCLES_PER_GEM,
                    anim = it.cutAnim,
                    message =
                        "You cut the gem into ${ShardRecipe.STUDS_PER_GEM} " +
                            "${it.displayName} studs.",
                )
            }
    }
}
