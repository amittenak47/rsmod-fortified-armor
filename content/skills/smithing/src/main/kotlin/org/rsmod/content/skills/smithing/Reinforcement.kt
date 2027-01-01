package org.rsmod.content.skills.smithing

import org.rsmod.api.player.bonus.Fortification
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.type.obj.ObjType

/**
 * Something that is put on armor: a solid plate, or a piece of metal fabric. Both are made of one
 * metal and come in the same three kinds, which do the same.
 *
 * @property material what metal fabric is made of, or `null` for a solid plate.
 */
internal data class Reinforcement(
    val metal: ShardMetal,
    val material: FabricMaterial?,
    val normal: ObjType,
    val blighted: ObjType,
    val enchanted: ObjType,
) {
    val kinds: List<ObjType>
        get() = listOf(normal, blighted, enchanted)

    /** What the player is told that this is. */
    val noun: String
        get() = if (material == null) "plate" else "fabric"

    /** Returns what [obj] adds to a piece of armor, or `null` if it is not one of these three. */
    fun fortificationOf(obj: ObjType): Fortification? {
        val plate =
            when (obj.id) {
                normal.id -> metal.fortification
                blighted.id -> metal.blightedFortification
                enchanted.id -> metal.enchantedFortification
                else -> return null
            }
        return Fortification[plate.id, material != null]
    }

    /** Returns the one of these three that adds [fortification], or `null` if none of them do. */
    fun objOf(fortification: Fortification): ObjType? =
        kinds.firstOrNull { fortificationOf(it) == fortification }

    companion object {
        val plates: List<Reinforcement> =
            ShardMetal.entries.map {
                Reinforcement(it, null, it.fortifiedPlate, it.blightedPlate, it.enchantedPlate)
            }

        val fabrics: List<Reinforcement> =
            ShardMetal.entries.flatMap { metal ->
                FabricMaterial.entries.map { material ->
                    Reinforcement(
                        metal = metal,
                        material = material,
                        normal = shard_objs.fabric(metal.displayName, material.symbol),
                        blighted = shard_objs.blightedFabric(metal.displayName, material.symbol),
                        enchanted = shard_objs.enchantedFabric(metal.displayName, material.symbol),
                    )
                }
            }

        val entries: List<Reinforcement> = plates + fabrics

        /** Returns what [obj] is one of the three kinds of, or `null` if it is something else. */
        fun of(obj: ObjType): Reinforcement? =
            entries.firstOrNull { it.fortificationOf(obj) != null }

        /**
         * Returns the obj that has to be put on armor to get this [fortification].
         *
         * @param material what it is made of if it is metal fabric.
         */
        fun objOf(fortification: Fortification, material: FabricMaterial): ObjType {
            val made = if (fortification.isWoven) material else null
            return entries.filter { it.material == made }.firstNotNullOf { it.objOf(fortification) }
        }

        fun plate(metal: ShardMetal): Reinforcement = plates.first { it.metal == metal }

        fun fabric(metal: ShardMetal, material: FabricMaterial): Reinforcement =
            fabrics.first { it.metal == metal && it.material == material }
    }
}
