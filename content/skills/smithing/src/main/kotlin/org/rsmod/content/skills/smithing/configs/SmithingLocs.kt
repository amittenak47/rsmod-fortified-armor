package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.config.refs.content
import org.rsmod.api.type.editors.loc.LocEditor
import org.rsmod.api.type.refs.loc.LocReferences

internal object SmithingLocs : LocReferences() {
    val furnaces =
        listOf(
                "furnace",
                "furnace3",
                "furnace_legendsquest",
                "furnace_upass",
                "furnace_lassar01_default01",
                "regicide_furnace",
                "viking_furnace",
                "dwarf_keldagrim_furnace",
                "dwarf_keldagrim_furnace2",
                "newbiefurnace",
                "tut2_furnace",
                "enakh_new_furnace_lit",
                "fairy_furnace",
                "swan_furnace",
                "burgh_furnace_fired",
                "varrock_diary_furnace",
                "ahoy_new_furnace",
                "tol_furnace01",
                "fai_falador_furnace",
                "wilderness_resource_furnace",
                "lovakengj_furnace_01",
                "lovakengj_furnace_large_01",
                "prif_furnace",
                "darkm_furnace",
                "br_furnace",
                "gim_furnace",
                "nex_furnace",
                "cam_torum_furnace",
                "cof_furnace",
                "furnace_lassar01_default01_shadow",
                "dorgesh_blacksmith_furnace_combine",
                "iznot_clay_forge",
                "tzhaar_forge",
                "brimstone_furnace",
                "cam_torum_sacred_forge",
                "zqfurnace_lit",
                "lovaquest_tower_furnace_lit",
                "bcs_furnace_lit",
            )
            .map { find(it) }

    val anvils =
        listOf(
                "anvil",
                "dorics_anvil",
                "experimental_anvil",
                "viking_anvil",
                "dwarf_keldagrim_anvil",
                "dorgesh_blacksmith_anvil",
                "brut_anvil",
                "lovakengj_anvil",
                "ds2_guild_blacksmith_anvil",
                "ds2_ac_forge_anvil",
                "darkm_anvil",
                "lumbridge_anvil",
                "gh_anvil",
                "sw_anvil",
                "gim_anvil",
                "cam_torum_anvil",
                "chasm_anvil",
                "pvpa_fake_anvil",
            )
            .map { find(it) }
}

internal object SmithingLocEdits : LocEditor() {
    init {
        SmithingLocs.furnaces.forEach { edit(it) { contentGroup = content.furnace } }
        SmithingLocs.anvils.forEach { edit(it) { contentGroup = content.anvil } }
    }
}
