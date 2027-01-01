package org.rsmod.api.player.events

import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.events.SuspendEvent
import org.rsmod.game.inv.Inventory

/**
 * What a player does with the plates and metal fabric on the armor in [slot] of [inventory], which
 * is either what they wear or what they carry.
 */
public sealed class FortifyEvents(public val inventory: Inventory, public val slot: Int) :
    SuspendEvent<ProtectedAccess> {
    override val id: Long = 0

    /** The option to put one on, without saying which one. */
    public class Fortify(inventory: Inventory, slot: Int) : FortifyEvents(inventory, slot)

    /** The option to take one off. */
    public class Unfortify(inventory: Inventory, slot: Int) : FortifyEvents(inventory, slot)

    /** Worn armor was clicked after a plate was used on the icon of the worn equipment tab. */
    public class FortifyWithPicked(inventory: Inventory, slot: Int) :
        FortifyEvents(inventory, slot)
}
