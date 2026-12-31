package org.rsmod.content.skills.smithing

import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.synths
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.content.skills.smithing.configs.smithing_seqs
import org.rsmod.content.skills.smithing.configs.smithing_spotanims
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.seq.SeqType
import org.rsmod.game.type.spot.SpotanimType
import org.rsmod.game.type.synth.SynthType

/**
 * A gem that can be cut into studs, and the spell that puts those studs on a fortified plate.
 *
 * @property enchantSpell the normal enchant spell for jewellery with this gem.
 */
internal enum class StudGem(
    val displayName: String,
    val gem: ObjType,
    val studs: ObjType,
    val cutAnim: SeqType,
    val enchantSpell: ObjType,
    val enchantAnim: SeqType,
    val enchantSpotanim: SpotanimType,
    val enchantSound: SynthType,
) {
    Sapphire(
        displayName = "sapphire",
        gem = shard_objs.sapphire,
        studs = shard_objs.sapphire_studs,
        cutAnim = smithing_seqs.cut_sapphire,
        enchantSpell = objs.spell_enchant_lvl_1,
        enchantAnim = smithing_seqs.enchant_lvl_1,
        enchantSpotanim = smithing_spotanims.enchant_lvl_1,
        enchantSound = synths.enchant_sapphire_amulet,
    ),
    Emerald(
        displayName = "emerald",
        gem = shard_objs.emerald,
        studs = shard_objs.emerald_studs,
        cutAnim = smithing_seqs.cut_emerald,
        enchantSpell = objs.spell_enchant_lvl_2,
        enchantAnim = smithing_seqs.enchant_lvl_2,
        enchantSpotanim = smithing_spotanims.enchant_lvl_2,
        enchantSound = synths.enchant_emerald_amulet,
    ),
    Ruby(
        displayName = "ruby",
        gem = shard_objs.ruby,
        studs = shard_objs.ruby_studs,
        cutAnim = smithing_seqs.cut_ruby,
        enchantSpell = objs.spell_enchant_lvl_3,
        enchantAnim = smithing_seqs.enchant_lvl_3,
        enchantSpotanim = smithing_spotanims.enchant_lvl_3,
        enchantSound = synths.enchant_ruby_amulet,
    ),
    Diamond(
        displayName = "diamond",
        gem = shard_objs.diamond,
        studs = shard_objs.diamond_studs,
        cutAnim = smithing_seqs.cut_diamond,
        enchantSpell = objs.spell_enchant_lvl_4,
        enchantAnim = smithing_seqs.enchant_lvl_3,
        enchantSpotanim = smithing_spotanims.enchant_lvl_4,
        enchantSound = synths.enchant_diamond_amulet,
    ),
    Dragonstone(
        displayName = "dragonstone",
        gem = shard_objs.dragonstone,
        studs = shard_objs.dragonstone_studs,
        cutAnim = smithing_seqs.cut_dragonstone,
        enchantSpell = objs.spell_enchant_lvl_5,
        enchantAnim = smithing_seqs.enchant_lvl_3,
        enchantSpotanim = smithing_spotanims.enchant_lvl_5,
        enchantSound = synths.enchant_dragon_amulet,
    ),
}
