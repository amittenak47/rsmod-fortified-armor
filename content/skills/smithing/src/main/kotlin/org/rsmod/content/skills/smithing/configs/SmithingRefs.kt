package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.type.refs.queue.QueueReferences
import org.rsmod.api.type.refs.seq.SeqReferences
import org.rsmod.api.type.refs.spot.SpotanimReferences
import org.rsmod.api.type.refs.synth.SynthReferences

internal typealias smithing_queues = SmithingQueues

internal typealias smithing_seqs = SmithingSeqs

internal typealias smithing_spotanims = SmithingSpotanims

internal typealias smithing_synths = SmithingSynths

internal object SmithingQueues : QueueReferences() {
    val make_plate_item = find("make_plate_item")
}

internal object SmithingSeqs : SeqReferences() {
    val furnace = find("human_furnace")
    val anvil = find("human_smithing")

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

    /** Shown when a plate breaks off. Any other name in `spotanim.sym` works here as well. */
    val shatter = find("dwarf_rock_explosion")
}

internal object SmithingSynths : SynthReferences() {
    /** Heard when a plate breaks off. */
    val shatter = find("smith_anvil_tonk")
}
