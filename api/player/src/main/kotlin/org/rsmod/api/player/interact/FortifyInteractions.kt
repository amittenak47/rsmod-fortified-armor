package org.rsmod.api.player.interact

import jakarta.inject.Inject
import org.rsmod.api.player.events.FortifyEvents
import org.rsmod.api.player.output.UpdateInventory.resendSlot
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.events.EventBus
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
        val player = access.player
        val hasPicked = inventory === player.worn && player.pickedPlateSlot != -1
        val event =
            when {
                op == FORTIFY_OP -> FortifyEvents.Fortify(inventory, slot)
                op == UNFORTIFY_OP -> FortifyEvents.Unfortify(inventory, slot)
                op == IfButtonOp.Op1 && hasPicked ->
                    FortifyEvents.FortifyWithPicked(inventory, slot)
                else -> return false
            }
        val obj = inventory[slot] ?: return false
        if (!FortifiedObjs.isArmor(objTypes[obj])) {
            return false
        }
        if (player.isDelayed) {
            resendSlot(inventory, 0)
            return true
        }
        eventBus.publish(access, event)
        return true
    }

    public companion object {
        // The client script for worn armor shows `params.wear_op7` as the eighth option, and so on.
        public val FORTIFY_OP: IfButtonOp = IfButtonOp.Op8
        public val UNFORTIFY_OP: IfButtonOp = IfButtonOp.Op9
    }
}
