package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.objs
import org.rsmod.content.skills.smithing.PlateEnchanting.Result

class PlateEnchantingTest {
    private val spells = TestGame.enchantSpells

    @Test
    fun `each spell takes a few more runes for a plate than for jewellery`() {
        val expected =
            mapOf(
                StudGem.Sapphire to mapOf(objs.water_rune to 2, TestObjs.cosmic_rune to 2),
                StudGem.Emerald to mapOf(objs.air_rune to 4, TestObjs.cosmic_rune to 2),
                StudGem.Ruby to mapOf(objs.fire_rune to 6, TestObjs.cosmic_rune to 2),
                StudGem.Diamond to mapOf(objs.earth_rune to 12, TestObjs.cosmic_rune to 2),
                StudGem.Dragonstone to
                    mapOf(objs.earth_rune to 18, objs.water_rune to 18, TestObjs.cosmic_rune to 2),
            )
        val costs =
            StudGem.entries.associateWith { gem ->
                val spell = PlateEnchanting.withPlateCost(spells.getValue(gem.enchantSpell.id))
                spell.objReqs.associate { it.obj.id to it.count }
            }
        assertEquals(expected.mapValues { (_, runes) -> runes.mapKeys { it.key.id } }, costs)
    }

    @Test
    fun `every plate takes the spell of its own gem and no other`() {
        for (plate in Reinforcement.entries) {
            for (gem in StudGem.entries) {
                val expected =
                    if (plate.metal.gem == gem) Result.Allowed(plate) else Result.WrongSpell(plate)
                assertEquals(expected, PlateEnchanting.check(gem, plate.normal, 4))
            }
        }
        assertEquals(ShardMetal.entries.size, ShardMetal.entries.map { it.gem }.toSet().size)
    }

    @Test
    fun `three studs are not enough`() {
        for (plate in Reinforcement.entries) {
            val result = PlateEnchanting.check(plate.metal.gem, plate.normal, 3)
            assertEquals(Result.NotEnoughStuds(plate, 3), result)
        }
    }

    @Test
    fun `an unfinished plate or a plate that is already enchanted can not be enchanted`() {
        for (metal in ShardMetal.entries) {
            for (obj in
                listOf(metal.unfinishedPlate, metal.enchantedPlate, metal.shards, metal.bar)) {
                assertEquals(Result.NotFortifiedPlate, PlateEnchanting.check(metal.gem, obj, 100))
            }
        }
        for (fabric in Reinforcement.fabrics) {
            val result = PlateEnchanting.check(fabric.metal.gem, fabric.enchanted, 100)
            assertEquals(Result.NotFortifiedPlate, result)
            val material = PlateEnchanting.check(fabric.metal.gem, fabric.material!!.obj, 100)
            assertEquals(Result.NotFortifiedPlate, material)
        }
    }

    @Test
    fun `a blighted plate can not be enchanted by any spell`() {
        for (plate in Reinforcement.entries) {
            for (gem in StudGem.entries) {
                val result = PlateEnchanting.check(gem, plate.blighted, 100)
                assertEquals(Result.Blighted(plate), result)
            }
        }
    }
}
