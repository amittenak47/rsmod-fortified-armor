package org.rsmod.api.net.rsprot.player

import org.rsmod.game.type.comp.UnpackedComponentType
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.ui.UserInterfaceMap

internal object InterfaceEvents {
    fun isEnabled(
        ui: UserInterfaceMap,
        component: UnpackedComponentType,
        comsub: Int,
        event: IfEvent,
    ): Boolean {
        val verifyStaticEvents = comsub == -1
        if (verifyStaticEvents && component.hasEvent(event)) {
            return true
        }
        // Components can also be given events of their own with `ifSetEvents` and a slot of `-1`.
        return ui.hasEvent(component, comsub, event)
    }
}
