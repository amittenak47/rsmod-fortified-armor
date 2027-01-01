package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.game.type.obj.ObjType

class ShardRecipeTest {
    @Test
    fun `28 bars are 140 shards, which fill 14 plates`() {
        assertEquals(140, 28 * ShardRecipe.SHARDS_PER_BAR)
        assertEquals(14, 140 / ShardRecipe.SHARDS_PER_PLATE)
    }

    @Test
    fun `a fortified plate costs three bars and a blighted one costs two`() {
        for (metal in ShardMetal.entries) {
            assertEquals(3, barsFor(metal, metal.fortifiedPlate))
            assertEquals(2, barsFor(metal, metal.blightedPlate))
        }
    }

    @Test
    fun `a blighted plate gives as much as a normal one, but only in the Wilderness`() {
        for (metal in ShardMetal.entries) {
            assertEquals(metal.fortification.defence, metal.blightedFortification.defence)
            assertEquals(0 to 0, metal.blightedFortification.accuracyAndStrength())
            assertTrue(metal.blightedFortification.isBlighted)
            assertFalse(metal.fortification.isBlighted || metal.enchantedFortification.isBlighted)
            assertEquals(
                metal.blightedFortification,
                Reinforcement.plate(metal).fortificationOf(metal.blightedPlate),
            )
        }
    }

    @Test
    fun `fabric takes as many shards as a plate, and three leather or two mystic fabric`() {
        assertEquals(MakeRecipe.fabrics.size, 2 * Reinforcement.fabrics.size)
        for (fabric in Reinforcement.fabrics) {
            val material = checkNotNull(fabric.material)
            val count = if (material == FabricMaterial.Mystic) 2 else 3
            val recipes = MakeRecipe.fabricsOf(fabric.metal, material)
            val outputs = listOf(fabric.normal, fabric.blighted)
            assertEquals(outputs, recipes.map { it.output })
            for ((recipe, shards) in recipes.zip(listOf(10, 5))) {
                val needed = recipe.materials.associate { it.obj.internalNameValue to it.count }
                val expected =
                    mapOf(
                        material.obj.internalNameValue to count,
                        fabric.metal.shards.internalNameValue to shards,
                        "thread" to 1,
                    )
                assertEquals(expected, needed)
                assertEquals("needle", recipe.tools.single().internalNameValue)
            }
        }
    }

    @Test
    fun `fabric gives the same as the plate of its metal`() {
        for (fabric in Reinforcement.fabrics) {
            val plate = Reinforcement.plate(fabric.metal)
            val kinds = { it: Reinforcement -> listOf(it.normal, it.blighted, it.enchanted) }
            for ((woven, solid) in kinds(fabric).zip(kinds(plate))) {
                val expected = checkNotNull(plate.fortificationOf(solid))
                val actual = checkNotNull(fabric.fortificationOf(woven))
                assertTrue(actual.isWoven && !expected.isWoven)
                assertEquals(expected.defence, actual.defence)
                assertEquals(expected.isBlighted, actual.isBlighted)
                assertEquals(expected.accuracyAndStrength(), actual.accuracyAndStrength())
                assertEquals(fabric, Reinforcement.of(woven))
                assertEquals(plate, Reinforcement.of(solid))
            }
        }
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

    private fun barsFor(metal: ShardMetal, plate: ObjType): Int {
        val materials = MakeRecipe.fromPlates.single { it.output == plate }.materials
        assertEquals(listOf(metal.unfinishedPlate, metal.shards), materials.map { it.obj })
        val shards = materials[1].count
        assertEquals(0, shards % ShardRecipe.SHARDS_PER_BAR)
        return materials[0].count + shards / ShardRecipe.SHARDS_PER_BAR
    }

    private fun Fortification.accuracyAndStrength() = meleeAccuracy to meleeStrength
}
