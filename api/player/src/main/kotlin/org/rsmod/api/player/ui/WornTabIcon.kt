package org.rsmod.api.player.ui

import org.rsmod.api.config.refs.components
import org.rsmod.api.player.output.runClientScript
import org.rsmod.game.entity.Player
import org.rsmod.game.type.comp.ComponentType
import org.rsmod.game.type.interf.IfEvent

/** The icon that opens the worn equipment tab, which an obj in the inventory can be used on. */
public object WornTabIcon {
    private const val WORN_TAB = 4

    /** There is one for each layout of the client. */
    public val all: List<ComponentType> =
        listOf(
            components.toplevel_osrs_stretch_stone4,
            components.toplevel_pre_eoc_stone4,
            components.toplevel_stone4,
        )

    /** Without this the client does not send anything if the player uses an obj on the icon. */
    public fun setEvents(player: Player) {
        all.forEach { player.ifSetEvents(it, -1..-1, IfEvent.Op1, IfEvent.Target) }
    }

    public fun openTab(player: Player) {
        player.runClientScript(915, WORN_TAB)
    }
}
