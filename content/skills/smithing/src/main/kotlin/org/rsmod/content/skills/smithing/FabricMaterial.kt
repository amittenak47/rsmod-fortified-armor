package org.rsmod.content.skills.smithing

import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.UnpackedObjType

/**
 * What shards are sewn onto to make metal fabric. It decides which armor the fabric fits on.
 *
 * @property symbol how the material is called in the names in `obj.sym`.
 * @property displayName what the player is told that the material is.
 * @property count how many of [obj] are needed for one piece of fabric.
 */
internal enum class FabricMaterial(
    val symbol: String,
    val displayName: String,
    val obj: ObjType,
    val count: Int,
) {
    Green("green", "green dragon leather", shard_objs.dragon_leather_green, LEATHER),
    Blue("blue", "blue dragon leather", shard_objs.dragon_leather_blue, LEATHER),
    Red("red", "red dragon leather", shard_objs.dragon_leather_red, LEATHER),
    Black("black", "black dragon leather", shard_objs.dragon_leather_black, LEATHER),
    Mystic("mystic", "mystic fabric", shard_objs.mystic_fabric, ShardRecipe.MYSTIC_PER_FABRIC);

    /** Returns `true` if metal fabric made of this material can be put on [armor]. */
    fun fits(armor: UnpackedObjType): Boolean =
        when (ArmorStyle.of(armor)) {
            ArmorStyle.Melee -> false
            ArmorStyle.Ranged -> this != Mystic && this == (dragonhideOf(armor) ?: this)
            ArmorStyle.Magic -> this == Mystic
        }

    companion object {
        /** Returns what the metal fabric on a piece of [armor] is made of. */
        fun on(armor: InvObj, type: UnpackedObjType): FabricMaterial =
            if (ArmorStyle.of(type) == ArmorStyle.Magic) Mystic
            else dragonhideOf(type) ?: dragonhides[FortifiedArmor.leather(armor)]

        /** Returns a copy of [armor] that remembers that the fabric on it is made of [material]. */
        fun remember(armor: InvObj, material: FabricMaterial): InvObj =
            FortifiedArmor.withLeather(armor, maxOf(0, dragonhides.indexOf(material)))

        /** The order is saved with the armor, so it has to stay as it is. */
        private val dragonhides = listOf(Green, Blue, Red, Black)

        /**
         * Returns the leather that [armor] is made of if it is one of the four dragonhides, and
         * `null` for everything else. The names of all of them start in the same way, also the
         * trimmed ones. Spiky vambraces are made from dragonhide ones, and keep their colour.
         */
        fun dragonhideOf(armor: UnpackedObjType): FabricMaterial? =
            dragonhides.firstOrNull { colour ->
                listOf("d'hide", "spiky").any {
                    armor.name.startsWith("${colour.symbol} $it ", ignoreCase = true)
                }
            }

        /** Describes the material that [armor] needs, or returns `null` if no fabric fits on it. */
        fun neededFor(armor: UnpackedObjType): String? =
            when (ArmorStyle.of(armor)) {
                ArmorStyle.Melee -> null
                ArmorStyle.Ranged -> dragonhideOf(armor)?.displayName ?: "dragon leather"
                ArmorStyle.Magic -> Mystic.displayName
            }
    }
}

private const val LEATHER = ShardRecipe.LEATHER_PER_FABRIC
