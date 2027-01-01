package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.config.refs.content
import org.rsmod.api.type.editors.loc.LocEditor
import org.rsmod.api.type.refs.loc.LocReferences

internal object SmithingLocs : LocReferences() {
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
        SmithingLocs.anvils.forEach { edit(it) { contentGroup = content.anvil } }
    }
}
