package org.rsmod.game.ui.collection

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.game.type.comp.HashedComponentType

class ComponentEventMapTest {
    private val component =
        HashedComponentType(
            startHash = null,
            internalName = "test:3",
            internalId = (387 shl 16) or 3,
        )

    @Test
    fun `slot -1 is the component itself`() {
        val events = ComponentEventMap()
        events.add(component, -1..-1, events = 32)
        assertEquals(32, events[component, -1])
    }

    @Test
    fun `events for child slots do not count for the component itself`() {
        val events = ComponentEventMap()
        events.add(component, 0..27, events = 32)
        assertEquals(0, events[component, -1])
        assertEquals(32, events[component, 0])
        assertEquals(32, events[component, 27])
        assertEquals(0, events[component, 28])
    }
}
