package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.PlateColours
import org.rsmod.content.skills.smithing.configs.GemColours
import org.rsmod.content.skills.smithing.configs.MetalColours

class WornPlateColoursTest {
    @Test
    fun `plates on worn armor have the same colours as the ones in the inventory`() {
        val metals = with(MetalColours) { listOf(iron, steel, mithril, adamantite, runite) }
        assertEquals(metals.map { it.light }, PlateColours.metal)
        assertEquals(metals.map { it.shine }, PlateColours.studs)
        val gems = with(GemColours) { listOf(sapphire, emerald, ruby, diamond, dragonstone) }
        assertEquals(gems.map { it.light }, PlateColours.gems)
    }
}
