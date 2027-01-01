package org.rsmod.content.other.login

import org.rsmod.api.type.refs.varbit.VarBitReferences

internal typealias tab_key_varbits = TabKeyVarBits

/** The key for each of the tabs, where `1` to `12` are the F keys and `13` is escape. */
internal object TabKeyVarBits : VarBitReferences() {
    val combat = find("stone_combat_key")
    val stats = find("stone_stats_key")
    val journal = find("stone_journal_key")
    val inventory = find("stone_inv_key")
    val worn = find("stone_worn_key")
    val prayer = find("stone_prayer_key")
    val magic = find("stone_magic_key")
    val clan_chat = find("stone_clanchat_key")
    val friends = find("stone_friends_key")
    val account = find("stone_account_key")
    val options = find("stone_options1_key")
    val emotes = find("stone_options2_key")
    val music = find("stone_music_key")
}
