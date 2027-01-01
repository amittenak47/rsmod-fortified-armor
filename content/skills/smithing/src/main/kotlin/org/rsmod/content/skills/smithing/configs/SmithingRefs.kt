package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.type.refs.queue.QueueReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.synth.SynthReferences
import org.rsmod.api.type.refs.timer.TimerReferences
import org.rsmod.api.type.refs.varbit.VarBitReferences

internal typealias smithing_queues = SmithingQueues

internal typealias smithing_seqs = SmithingSeqs

internal typealias smithing_spotanims = SmithingSpotanims

internal typealias smithing_synths = SmithingSynths

internal typealias smithing_timers = SmithingTimers

internal typealias smithing_varbits = SmithingVarBits

internal object SmithingQueues : QueueReferences() {
    val make_plate_item = find("make_plate_item")
}

internal object SmithingSeqs : SeqReferences() {
    val anvil = find("human_smithing")
    val sew = find("human_leather_crafting")

    val cut_sapphire = find("human_sapphirecutting")
    val cut_emerald = find("human_emeraldcutting")
    val cut_ruby = find("human_rubycutting")
    val cut_diamond = find("human_diamondcutting")
    val cut_dragonstone = find("human_dragonstonecutting")

    val enchant_lvl_1 = find("human_enchantamuletlvl1")
    val enchant_lvl_2 = find("human_enchantamuletlvl2")
    val enchant_lvl_3 = find("human_enchantamuletlvl3")
}

internal object SmithingSpotanims : SpotanimReferences() {
    val enchant_lvl_1 = find("enchant_amulet_lvl1")
    val enchant_lvl_2 = find("enchant_amulet_lvl2")
    val enchant_lvl_3 = find("enchant_amulet_lvl3")
    val enchant_lvl_4 = find("enchant_amulet2_lvl4")
    val enchant_lvl_5 = find("enchant_amulet2_lvl5")

    /** The pieces of metal that fly off when a plate breaks. */
    val shrapnel = find("fever_cannon_shrapnel_travel")

    /** The flash in the middle when the last plate on a piece of armor breaks. */
    val burst = find("explode")

    /** The blast of fire around the player, shown together with [burst]. */
    val blast = find("firesurge_impact")
}

internal object SmithingSynths : SynthReferences() {
    /** Heard when a plate breaks off. */
    val shatter = find("smith_anvil_tonk")

    /** Heard when the last plate on a piece of armor breaks. See [PlateSounds]. */
    val burst = find("plate_burst")

    /** The sound of the blast, heard together with [burst]. */
    val blast = find("firesurge_hit")
}

internal object SmithingTimers : TimerReferences() {
    val wilderness_check = find("wilderness_check")
}

internal object SmithingVarBits : VarBitReferences() {
    val inside_wilderness = find("inside_wilderness")
}
