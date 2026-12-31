@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import java.util.Random
import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.testing.factory.invFactory
import org.rsmod.content.skills.smithing.ArmorFortifying.Result
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.UncheckedType

class ArmorFortifyingTest {
    private val armorType: UnpackedObjType = TestGame.objTypes.getValue(TestGame.PLATEBODY)
    private val defenderType: UnpackedObjType = TestGame.objTypes.getValue(TestGame.DEFENDER)

    @Test
    fun `every normal and enchanted plate can be added and read back`() {
        for (plate in Fortification.entries) {
            val armor = fortify(armor(), Wearpos.Torso, plate).armor
            assertEquals(listOf(plate), FortifiedArmor.fortifications(armor, Wearpos.Torso))
            assertEquals(TestGame.PLATEBODY, armor.id)
            assertEquals(1, armor.count)
        }
    }

    @Test
    fun `any three plates fit, in the order they were added, and never a fourth`() {
        for (first in Fortification.entries) {
            for (second in Fortification.entries) {
                for (third in Fortification.entries) {
                    val plates = listOf(first, second, third)
                    val armor =
                        plates.fold(armor()) { armor, plate ->
                            fortify(armor, Wearpos.Legs, plate).armor
                        }
                    assertEquals(plates, FortifiedArmor.fortifications(armor, Wearpos.Legs))
                    val fourth = ArmorFortifying.fortify(armor, armorType, Wearpos.Legs, first)
                    assertEquals(Result.Full, fourth)
                }
            }
        }
    }

    @Test
    fun `works on every armor slot and on nothing else`() {
        val worked =
            Wearpos.entries.filter {
                val result =
                    ArmorFortifying.fortify(armor(), armorType, it, Fortification.EnchantedRunite)
                result is Result.Fortified
            }
        val expected =
            listOf(
                Wearpos.Hat,
                Wearpos.Torso,
                Wearpos.LeftHand,
                Wearpos.Legs,
                Wearpos.Hands,
                Wearpos.Feet,
            )
        assertEquals(expected, worked)
    }

    @Test
    fun `defenders are refused, for normal and enchanted plates`() {
        val defender = InvObj(TestGame.DEFENDER, 1)
        for (plate in Fortification.entries) {
            val result = ArmorFortifying.fortify(defender, defenderType, Wearpos.LeftHand, plate)
            assertEquals(Result.Defender, result)
        }
    }

    @Test
    fun `other values that are stored on the armor are kept`() {
        val charged = InvObj(TestGame.PLATEBODY, 1, vars = 12_345)
        val armor = fortify(charged, Wearpos.Hat, Fortification.EnchantedRunite).armor
        assertEquals(12_345, FortifiedArmor.withFortifications(armor, emptyList()).vars)
    }

    @Test
    fun `about one in eight attacks breaks a plate off`() {
        val worn = worn(Wearpos.Torso to listOf(Fortification.Iron))
        val random = seeded()
        val attacks = 80_000
        val shattered = (1..attacks).count { ArmorFortifying.rollShatter(worn, random) != null }
        val percentage = 100.0 * shattered / attacks
        assertTrue(abs(percentage - 12.5) < 0.5) { "Was $percentage%." }
    }

    @Test
    fun `the last plate of a random fortified piece breaks off`() {
        val plates = listOf(Fortification.Iron, Fortification.EnchantedSteel, Fortification.Runite)
        val worn = worn(Wearpos.Torso to plates, Wearpos.Feet to plates, Wearpos.Hat to emptyList())
        val random = seeded()
        val shattered = (1..1_000).mapNotNull { ArmorFortifying.rollShatter(worn, random) }
        assertEquals(setOf(Wearpos.Torso, Wearpos.Feet), shattered.map { it.wearpos }.toSet())
        assertEquals(setOf(plates.take(2)), shattered.map { it.remaining }.toSet())
        assertEquals(setOf(TestGame.PLATEBODY), shattered.map { it.armor.id }.toSet())
    }

    @Test
    fun `nothing breaks when nothing is fortified`() {
        // An amulet can have charges in the same place, and those must not be touched.
        val worn = worn(Wearpos.Torso to emptyList())
        worn[Wearpos.Front.slot] = InvObj(TestGame.AMULET, 1, vars = -1)
        assertNull(ArmorFortifying.rollShatter(worn, TestRandom()))
    }

    private fun fortify(armor: InvObj, wearpos: Wearpos, plate: Fortification): Result.Fortified =
        ArmorFortifying.fortify(armor, armorType, wearpos, plate) as Result.Fortified

    private fun armor(): InvObj = InvObj(TestGame.PLATEBODY, 1)

    private fun worn(vararg plates: Pair<Wearpos, List<Fortification>>): Inventory {
        val worn = invFactory.createWorn()
        for ((wearpos, fortifications) in plates) {
            worn[wearpos.slot] = FortifiedArmor.withFortifications(armor(), fortifications)
        }
        return worn
    }

    private fun seeded(): TestRandom {
        val random = Random(1)
        return TestRandom().apply { next = random::nextInt }
    }
}
