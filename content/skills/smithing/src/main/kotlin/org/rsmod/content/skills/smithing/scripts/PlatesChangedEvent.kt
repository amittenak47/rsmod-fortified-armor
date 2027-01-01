package org.rsmod.content.skills.smithing.scripts

import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player

/** Fired when other armor was put on or taken off, or when its plates changed while worn. */
internal data class PlatesChangedEvent(val player: Player) : UnboundEvent
