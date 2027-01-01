package org.rsmod.content.skills.smithing

import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.content.skills.smithing.configs.smithing_seqs
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.seq.SeqType

/**
 * Something that is made one at a time, for as many as the player picked in the "make" menu.
 *
 * @property materials everything that is used up each time.
 * @property cycles the game cycles that it takes to make one.
 * @property tools one of these is needed the whole time, but is not used up.
 * @property level the Smithing level that is needed.
 * @property xp the Smithing experience for each one that is made.
 */
internal data class MakeRecipe(
    val materials: List<Material>,
    val output: ObjType,
    val outputCount: Int,
    val cycles: Int,
    val anim: SeqType,
    val message: String,
    val tools: List<ObjType> = emptyList(),
    val level: Int = 1,
    val xp: Double = 0.0,
) {
    data class Material(val obj: ObjType, val count: Int)

    /** Returns how many can be made by a player that has [held] of each material and tool. */
    fun maxCount(held: (ObjType) -> Int): Int {
        if (tools.isNotEmpty() && tools.none { held(it) > 0 }) {
            return 0
        }
        return materials.minOf { held(it.obj) / it.count }
    }

    companion object {
        /** What a bar can be made into, at an anvil. */
        val fromBars: List<MakeRecipe> =
            ShardMetal.entries.flatMap { listOf(shards(it), unfinishedPlate(it)) }

        /** What an unfinished plate and shards can be made into, at an anvil. */
        val fromPlates: List<MakeRecipe> =
            ShardMetal.entries.flatMap { listOf(fortifiedPlate(it), blightedPlate(it)) }

        /** Shards that are sewn onto leather or mystic fabric, with a needle and thread. */
        val fabrics: List<MakeRecipe> =
            Reinforcement.fabrics.flatMap { listOf(fabric(it), blightedFabric(it)) }

        /** Returns the normal and blighted fabric of [metal] and [material]. */
        fun fabricsOf(metal: ShardMetal, material: FabricMaterial): List<MakeRecipe> {
            val made = Reinforcement.fabric(metal, material)
            return fabrics.filter { it.output == made.normal || it.output == made.blighted }
        }

        /** Gems into studs, with a chisel. */
        val studs: List<MakeRecipe> =
            StudGem.entries.map {
                MakeRecipe(
                    materials = listOf(Material(it.gem, 1)),
                    output = it.studs,
                    outputCount = ShardRecipe.STUDS_PER_GEM,
                    cycles = ShardRecipe.CYCLES_PER_GEM,
                    anim = it.cutAnim,
                    message =
                        "You cut the gem into ${ShardRecipe.STUDS_PER_GEM} " +
                            "${it.displayName} studs.",
                )
            }

        private fun shards(metal: ShardMetal) =
            MakeRecipe(
                materials = listOf(Material(metal.bar, 1)),
                output = metal.shards,
                outputCount = ShardRecipe.SHARDS_PER_BAR,
                cycles = ShardRecipe.CYCLES_PER_BAR,
                anim = smithing_seqs.anvil,
                message =
                    "You break the bar into ${ShardRecipe.SHARDS_PER_BAR} " +
                        "${metal.displayName} shards.",
                tools = shard_objs.hammers,
                level = metal.level,
                xp = metal.xpPerBar,
            )

        private fun unfinishedPlate(metal: ShardMetal) =
            MakeRecipe(
                materials = listOf(Material(metal.bar, 1)),
                output = metal.unfinishedPlate,
                outputCount = 1,
                cycles = ShardRecipe.CYCLES_PER_UNFINISHED_PLATE,
                anim = smithing_seqs.anvil,
                message = "You hammer the bar into an armor plate with empty channels.",
                tools = shard_objs.hammers,
                level = metal.level,
                xp = metal.xpPerBar,
            )

        private fun fortifiedPlate(metal: ShardMetal) =
            MakeRecipe(
                materials =
                    listOf(
                        Material(metal.unfinishedPlate, 1),
                        Material(metal.shards, ShardRecipe.SHARDS_PER_PLATE),
                    ),
                output = metal.fortifiedPlate,
                outputCount = 1,
                cycles = ShardRecipe.CYCLES_PER_PLATE,
                anim = smithing_seqs.anvil,
                message =
                    "You hammer ${ShardRecipe.SHARDS_PER_PLATE} shards into the plate's channels.",
                tools = shard_objs.hammers,
                level = metal.level,
            )

        private fun blightedPlate(metal: ShardMetal) =
            MakeRecipe(
                materials =
                    listOf(
                        Material(metal.unfinishedPlate, 1),
                        Material(metal.shards, ShardRecipe.SHARDS_PER_BLIGHTED_PLATE),
                    ),
                output = metal.blightedPlate,
                outputCount = 1,
                cycles = ShardRecipe.CYCLES_PER_PLATE,
                anim = smithing_seqs.anvil,
                message =
                    "You hammer ${ShardRecipe.SHARDS_PER_BLIGHTED_PLATE} shards into the plate. " +
                        "They only stay stable in the Wilderness.",
                tools = shard_objs.hammers,
                level = metal.level,
            )

        private fun fabric(fabric: Reinforcement): MakeRecipe {
            val shards = ShardRecipe.SHARDS_PER_FABRIC
            val material = checkNotNull(fabric.material)
            return sewn(
                fabric = fabric,
                shards = shards,
                output = fabric.normal,
                message = "You sew $shards shards onto the ${material.displayName}.",
            )
        }

        private fun blightedFabric(fabric: Reinforcement): MakeRecipe {
            val shards = ShardRecipe.SHARDS_PER_BLIGHTED_FABRIC
            val material = checkNotNull(fabric.material)
            return sewn(
                fabric = fabric,
                shards = shards,
                output = fabric.blighted,
                message =
                    "You sew $shards shards onto the ${material.displayName}. " +
                        "They only stay stable in the Wilderness.",
            )
        }

        private fun sewn(
            fabric: Reinforcement,
            shards: Int,
            output: ObjType,
            message: String,
        ): MakeRecipe {
            val material = checkNotNull(fabric.material)
            return MakeRecipe(
                materials =
                    listOf(
                        Material(material.obj, material.count),
                        Material(fabric.metal.shards, shards),
                        Material(shard_objs.thread, ShardRecipe.THREAD_PER_FABRIC),
                    ),
                output = output,
                outputCount = 1,
                cycles = ShardRecipe.CYCLES_PER_FABRIC,
                anim = smithing_seqs.sew,
                message = message,
                tools = listOf(shard_objs.needle),
            )
        }
    }
}
