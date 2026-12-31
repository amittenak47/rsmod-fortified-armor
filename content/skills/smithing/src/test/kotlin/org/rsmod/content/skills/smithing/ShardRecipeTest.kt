package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.player.bonus.Fortification

class ShardRecipeTest {
    @Test
    fun `one bar makes five shards`() {
        assertEquals(5, ShardRecipe.SHARDS_PER_BAR)
    }

    @Test
    fun `an armor plate takes 140 shards, which is 28 bars`() {
        assertEquals(140, ShardRecipe.SHARDS_PER_PLATE)
        assertEquals(28, ShardRecipe.SHARDS_PER_PLATE / ShardRecipe.SHARDS_PER_BAR)
    }

    @Test
    fun `a plate breaks off 22 and a half percent of attacks`() {
        assertEquals(22.5, ShardRecipe.SHATTER_PERCENT)
    }

    @Test
    fun `better metals give more defence, and an enchanted plate gives as much as a normal one`() {
        val expected =
            mapOf(
                "iron" to 0.5,
                "steel" to 1.0,
                "mithril" to 1.5,
                "adamantite" to 2.0,
                "runite" to 2.5,
            )
        val normal = ShardMetal.entries.associate { it.displayName to it.fortification.defence }
        val enchanted =
            ShardMetal.entries.associate { it.displayName to it.enchantedFortification.defence }
        assertEquals(expected, normal)
        assertEquals(expected, enchanted)
    }

    @Test
    fun `only enchanted plates give melee accuracy and strength`() {
        val expected =
            mapOf(
                "iron" to (2 to 0),
                "steel" to (4 to 0),
                "mithril" to (2 to 2),
                "adamantite" to (0 to 2),
                "runite" to (0 to 4),
            )
        val enchanted =
            ShardMetal.entries.associate {
                it.displayName to it.enchantedFortification.accuracyAndStrength()
            }
        assertEquals(expected, enchanted)
        for (metal in ShardMetal.entries) {
            assertEquals(0 to 0, metal.fortification.accuracyAndStrength())
        }
    }

    @Test
    fun `enchanting takes a few more runes than the normal spell`() {
        val expected = mapOf(1 to 2, 3 to 4, 5 to 6, 10 to 12, 15 to 18)
        assertEquals(expected, expected.mapValues { ShardRecipe.runesToEnchant(it.key) })
    }

    private fun Fortification.accuracyAndStrength() = meleeAccuracy to meleeStrength
}
