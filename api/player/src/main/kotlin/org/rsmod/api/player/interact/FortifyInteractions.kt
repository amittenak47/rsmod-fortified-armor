package org.rsmod.api.player.interact

import jakarta.inject.Inject
import org.rsmod.api.player.events.FortifyEvents
import org.rsmod.api.player.output.UpdateInventory.resendSlot
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.events.EventBus
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.ObjTypeList

/**
 * The options that put plates and metal fabric on armor and take them off again. They are the same
 * for worn armor, armor in the inventory, and both of these while the equipment stats are open.
 */
public class FortifyInteractions
@Inject
constructor(private val eventBus: EventBus, private val objTypes: ObjTypeList) {
    /** Returns `false` if this [op] is something else for what is in [slot] of [inventory]. */
    public suspend fun interact(
        access: ProtectedAccess,
        inventory: Inventory,
        slot: Int,
        op: IfButtonOp,
    ): Boolean {
        val event =
            when (op) {
                FORTIFY_OP -> FortifyEvents.Fortify(inventory, slot)
                UNFORTIFY_OP -> FortifyEvents.Unfortify(inventory, slot)
                else -> return false
            }
        val obj = inventory[slot] ?: return false
        if (!FortifiedObjs.isArmor(objTypes[obj])) {
            return false
        }
        if (access.player.isDelayed) {
            resendSlot(inventory, 0)
            return true
        }
        eventBus.publish(access, event)
        return true
    }

    /**
     * Returns `true` if [obj] is a plate or metal fabric that can be put on armor. Its first option
     * puts it on the best armor that the player wears.
     */
    public fun isPlate(obj: InvObj?): Boolean =
        objTypes.getOrNull(obj)?.iop?.get(0) == FortifiedObjs.FORTIFY

    public companion object {
        // The client script for worn armor shows `params.wear_op7` as the eighth option, and so on.
        public val FORTIFY_OP: IfButtonOp = IfButtonOp.Op8
        public val UNFORTIFY_OP: IfButtonOp = IfButtonOp.Op9
    }
}
