package org.rsmod.content.skills.smithing

import org.rsmod.api.player.bonus.Fortification
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.type.obj.ObjType

/**
 * A metal that can be made into fortified plates.
 *
 * @property gem the gem that its fortified plate is enchanted with.
 * @property fortification what the fortified plate adds to a piece of armor.
 * @property enchantedFortification what the enchanted plate adds to a piece of armor.
 */
internal enum class ShardMetal(
    val displayName: String,
    val gem: StudGem,
    val bar: ObjType,
    val shards: ObjType,
    val armorPlate: ObjType,
    val fortifiedPlate: ObjType,
    val enchantedPlate: ObjType,
    val fortification: Fortification,
    val enchantedFortification: Fortification,
) {
    Iron(
        displayName = "iron",
        gem = StudGem.Sapphire,
        bar = shard_objs.iron_bar,
        shards = shard_objs.iron_shards,
        armorPlate = shard_objs.iron_armor_plate,
        fortifiedPlate = shard_objs.iron_fortified_plate,
        enchantedPlate = shard_objs.iron_enchanted_fortified_plate,
        fortification = Fortification.Iron,
        enchantedFortification = Fortification.EnchantedIron,
    ),
    Steel(
        displayName = "steel",
        gem = StudGem.Emerald,
        bar = shard_objs.steel_bar,
        shards = shard_objs.steel_shards,
        armorPlate = shard_objs.steel_armor_plate,
        fortifiedPlate = shard_objs.steel_fortified_plate,
        enchantedPlate = shard_objs.steel_enchanted_fortified_plate,
        fortification = Fortification.Steel,
        enchantedFortification = Fortification.EnchantedSteel,
    ),
    Mithril(
        displayName = "mithril",
        gem = StudGem.Ruby,
        bar = shard_objs.mithril_bar,
        shards = shard_objs.mithril_shards,
        armorPlate = shard_objs.mithril_armor_plate,
        fortifiedPlate = shard_objs.mithril_fortified_plate,
        enchantedPlate = shard_objs.mithril_enchanted_fortified_plate,
        fortification = Fortification.Mithril,
        enchantedFortification = Fortification.EnchantedMithril,
    ),
    Adamantite(
        displayName = "adamantite",
        gem = StudGem.Diamond,
        bar = shard_objs.adamantite_bar,
        shards = shard_objs.adamantite_shards,
        armorPlate = shard_objs.adamantite_armor_plate,
        fortifiedPlate = shard_objs.adamantite_fortified_plate,
        enchantedPlate = shard_objs.adamantite_enchanted_fortified_plate,
        fortification = Fortification.Adamantite,
        enchantedFortification = Fortification.EnchantedAdamantite,
    ),
    Runite(
        displayName = "runite",
        gem = StudGem.Dragonstone,
        bar = shard_objs.runite_bar,
        shards = shard_objs.runite_shards,
        armorPlate = shard_objs.runite_armor_plate,
        fortifiedPlate = shard_objs.runite_fortified_plate,
        enchantedPlate = shard_objs.runite_enchanted_fortified_plate,
        fortification = Fortification.Runite,
        enchantedFortification = Fortification.EnchantedRunite,
    );

    companion object {
        /** Returns what [plate] adds to a piece of armor, or `null` if it is not a plate. */
        fun fortificationOf(plate: ObjType): Fortification? {
            for (metal in entries) {
                when (plate.id) {
                    metal.fortifiedPlate.id -> return metal.fortification
                    metal.enchantedPlate.id -> return metal.enchantedFortification
                }
            }
            return null
        }
    }
}
