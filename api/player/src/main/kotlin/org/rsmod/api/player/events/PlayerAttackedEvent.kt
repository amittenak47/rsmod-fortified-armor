package org.rsmod.api.player.events

import org.rsmod.events.UnboundEvent
import org.rsmod.game.entity.Player
import org.rsmod.game.hit.Hit

/**
 * Published when the attack of an npc or another player lands on [player], including the ones that
 * are blocked and deal no damage. Other sources of damage (e.g., poison) do not count.
 */
public data class PlayerAttackedEvent(val player: Player, val hit: Hit) : UnboundEvent
