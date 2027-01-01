package org.rsmod.api.player.output

import java.util.BitSet
import net.rsprot.protocol.common.game.outgoing.inv.InventoryObject
import net.rsprot.protocol.game.outgoing.inv.UpdateInvFull
import net.rsprot.protocol.game.outgoing.inv.UpdateInvPartial
import net.rsprot.protocol.game.outgoing.inv.UpdateInvStopTransmit
import org.rsmod.api.config.refs.invs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.obj.FortifiedObjs

public object UpdateInventory {
    /** @see [UpdateInvFull] */
    public fun updateInvFull(player: Player, inv: Inventory) {
        val highestSlot = inv.lastOccupiedSlot()
        val provider = RspObjProvider(inv)
        val message = UpdateInvFull(-(1234 + inv.type.id), inv.type.id, highestSlot, provider)
        player.client.write(message)
    }

    /** @see [UpdateInvPartial] */
    public fun updateInvPartial(player: Player, inv: Inventory) {
        val changedSlots = inv.modifiedSlots.asSequence().iterator()
        val provider = RspIndexedObjProvider(inv, changedSlots)
        val message = UpdateInvPartial(-1, -(1234 + inv.type.id), inv.type.id, provider)
        player.client.write(message)
    }

    /** @see [UpdateInvStopTransmit] */
    public fun updateInvStopTransmit(player: Player, inv: Inventory) {
        player.client.write(UpdateInvStopTransmit(inv.type.id))
    }

    /**
     * Mostly used for emulation when re-syncing an inventory. [slot] is usually sent as value `0`.
     */
    public fun resendSlot(inv: Inventory, slot: Int) {
        inv.modifiedSlots.set(slot)
    }
}

private fun BitSet.asSequence(): Sequence<Int> = sequence {
    var index = nextSetBit(0)
    while (index >= 0) {
        yield(index)
        index = nextSetBit(index + 1)
    }
}

/**
 * Returns the id that the client has to be sent for an [obj] in an [inv].
 *
 * The client counts by itself how many runes the player has for a spell. It compares the id of the
 * worn shield with these four to know if some runes are free. It does not know that a copy (see
 * [FortifiedObjs]) is the same shield, and would show the free runes as missing. So while they are
 * worn these four keep their normal id here. How they look on the player is sent separately, and
 * does not need this.
 */
private fun clientId(inv: Inventory, obj: InvObj): Int {
    val givesFreeRunes = obj.id in FortifiedObjs.freeRuneShields
    val keepNormalId = givesFreeRunes && inv.type.id == invs.worn.id
    return if (keepNormalId) obj.id else FortifiedObjs.clientId(obj)
}

private class RspObjProvider(private val inv: Inventory) : UpdateInvFull.ObjectProvider {
    override fun provide(slot: Int): Long {
        val obj = inv[slot] ?: return InventoryObject.NULL
        return InventoryObject(slot, clientId(inv, obj), obj.count)
    }
}

private class RspIndexedObjProvider(private val inv: Inventory, updateSlots: Iterator<Int>) :
    UpdateInvPartial.IndexedObjectProvider(updateSlots) {
    override fun provide(slot: Int): Long {
        val obj = inv[slot] ?: return InventoryObject(slot, -1, -1)
        return InventoryObject(slot, clientId(inv, obj), obj.count)
    }
}
