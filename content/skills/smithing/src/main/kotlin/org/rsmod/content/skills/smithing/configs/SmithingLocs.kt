package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.config.refs.content
import org.rsmod.api.type.editors.loc.LocEditor
import org.rsmod.api.type.refs.loc.LocReferences

internal object SmithingLocs : LocReferences() {
    val furnaces =
        listOf(
                "furnace",
                "furnace2",
                "furnace3",
                "furnace_legendsquest",
                "furnace_upass",
                "furnace_lassar01_default01",
                "furnace_clay01_twilight",
                "regicide_furnace",
                "viking_furnace",
                "viking_furnace2",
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
                "camdozaal_anvil",
                "cam_torum_anvil",
                "chasm_anvil",
            )
            .map { find(it) }
}

internal object SmithingLocEdits : LocEditor() {
    init {
        SmithingLocs.furnaces.forEach { edit(it) { contentGroup = content.furnace } }
        SmithingLocs.anvils.forEach { edit(it) { contentGroup = content.anvil } }
    }
}
