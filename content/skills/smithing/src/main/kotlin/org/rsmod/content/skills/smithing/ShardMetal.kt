package org.rsmod.content.skills.smithing

import org.rsmod.api.player.bonus.Fortification
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.type.obj.ObjType

/**
 * A metal that can be made into fortified plates and metal fabric. See [Reinforcement] for how the
 * two are used on armor.
 *
 * @property level the Smithing level that is needed to work this metal at an anvil. It is the one
 *   that the first thing made of the metal needs in the game.
 * @property xpPerBar the Smithing experience for one bar, the same as for smithing anything else.
 * @property gem the gem that its fortified plate is enchanted with.
 * @property unfinishedPlate a plate with empty channels, which the shards are hammered into.
 * @property blightedPlate the cheaper plate that only counts in the Wilderness.
 * @property fortification what the fortified plate adds to a piece of armor.
 * @property blightedFortification what the blighted plate adds to a piece of armor.
 * @property enchantedFortification what the enchanted plate adds to a piece of armor.
 */
internal enum class ShardMetal(
    val displayName: String,
    val level: Int,
    val xpPerBar: Double,
    val gem: StudGem,
    val bar: ObjType,
    val shards: ObjType,
    val unfinishedPlate: ObjType,
    val fortifiedPlate: ObjType,
    val blightedPlate: ObjType,
    val enchantedPlate: ObjType,
    val fortification: Fortification,
    val blightedFortification: Fortification,
    val enchantedFortification: Fortification,
) {
    Iron(
        displayName = "iron",
        level = 15,
        xpPerBar = 25.0,
        gem = StudGem.Sapphire,
        bar = shard_objs.iron_bar,
        shards = shard_objs.iron_shards,
        unfinishedPlate = shard_objs.iron_armor_plate,
        fortifiedPlate = shard_objs.iron_fortified_plate,
        blightedPlate = shard_objs.iron_blighted_fortified_plate,
        enchantedPlate = shard_objs.iron_enchanted_fortified_plate,
        fortification = Fortification.Iron,
        blightedFortification = Fortification.BlightedIron,
        enchantedFortification = Fortification.EnchantedIron,
    ),
    Steel(
        displayName = "steel",
        level = 30,
        xpPerBar = 37.5,
        gem = StudGem.Emerald,
        bar = shard_objs.steel_bar,
        shards = shard_objs.steel_shards,
        unfinishedPlate = shard_objs.steel_armor_plate,
        fortifiedPlate = shard_objs.steel_fortified_plate,
        blightedPlate = shard_objs.steel_blighted_fortified_plate,
        enchantedPlate = shard_objs.steel_enchanted_fortified_plate,
        fortification = Fortification.Steel,
        blightedFortification = Fortification.BlightedSteel,
        enchantedFortification = Fortification.EnchantedSteel,
    ),
    Mithril(
        displayName = "mithril",
        level = 50,
        xpPerBar = 50.0,
        gem = StudGem.Ruby,
        bar = shard_objs.mithril_bar,
        shards = shard_objs.mithril_shards,
        unfinishedPlate = shard_objs.mithril_armor_plate,
        fortifiedPlate = shard_objs.mithril_fortified_plate,
        blightedPlate = shard_objs.mithril_blighted_fortified_plate,
        enchantedPlate = shard_objs.mithril_enchanted_fortified_plate,
        fortification = Fortification.Mithril,
        blightedFortification = Fortification.BlightedMithril,
        enchantedFortification = Fortification.EnchantedMithril,
    ),
    Adamantite(
        displayName = "adamantite",
        level = 70,
        xpPerBar = 62.5,
        gem = StudGem.Diamond,
        bar = shard_objs.adamantite_bar,
        shards = shard_objs.adamantite_shards,
        unfinishedPlate = shard_objs.adamantite_armor_plate,
        fortifiedPlate = shard_objs.adamantite_fortified_plate,
        blightedPlate = shard_objs.adamantite_blighted_fortified_plate,
        enchantedPlate = shard_objs.adamantite_enchanted_fortified_plate,
        fortification = Fortification.Adamantite,
        blightedFortification = Fortification.BlightedAdamantite,
        enchantedFortification = Fortification.EnchantedAdamantite,
    ),
    Runite(
        displayName = "runite",
        level = 85,
        xpPerBar = 75.0,
        gem = StudGem.Dragonstone,
        bar = shard_objs.runite_bar,
        shards = shard_objs.runite_shards,
        unfinishedPlate = shard_objs.runite_armor_plate,
        fortifiedPlate = shard_objs.runite_fortified_plate,
        blightedPlate = shard_objs.runite_blighted_fortified_plate,
        enchantedPlate = shard_objs.runite_enchanted_fortified_plate,
        fortification = Fortification.Runite,
        blightedFortification = Fortification.BlightedRunite,
        enchantedFortification = Fortification.EnchantedRunite,
    ),
}
