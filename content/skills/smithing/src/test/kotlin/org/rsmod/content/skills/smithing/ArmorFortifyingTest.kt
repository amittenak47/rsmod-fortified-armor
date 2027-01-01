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
    private val solid = Fortification.entries.filterNot(Fortification::isWoven)
    private val leathers = FabricMaterial.entries - FabricMaterial.Mystic

    @Test
    fun `every normal and enchanted plate can be added and read back`() {
        for (plate in solid) {
            val armor = fortify(armor(), Wearpos.Torso, plate).armor
            assertEquals(listOf(plate), FortifiedArmor.fortifications(armor, Wearpos.Torso))
            assertEquals(TestGame.PLATEBODY, armor.id)
            assertEquals(1, armor.count)
        }
    }

    @Test
    fun `any three plates fit, in the order they were added, and never a fourth`() {
        for (first in solid) {
            for (second in solid) {
                for (third in solid) {
                    val plates = listOf(first, second, third)
                    val armor =
                        plates.fold(armor()) { armor, plate ->
                            fortify(armor, Wearpos.Legs, plate).armor
                        }
                    assertEquals(plates, FortifiedArmor.fortifications(armor, Wearpos.Legs))
                    val fourth = tryToFortify(armor, Wearpos.Legs, first)
                    assertEquals(Result.Full(plates), fourth)
                }
            }
        }
    }

    @Test
    fun `works on every armor slot and on nothing else`() {
        val worked =
            Wearpos.entries.filter {
                tryToFortify(armor(), it, Fortification.EnchantedRunite) is Result.Fortified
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
        for (plate in solid) {
            val leftHand = Wearpos.LeftHand
            val result = ArmorFortifying.fortify(worn(), defender, defenderType, leftHand, plate)
            assertEquals(Result.Defender, result)
        }
    }

    @Test
    fun `a fourth piece is refused, but the three pieces can still get more plates`() {
        val plates = listOf(Fortification.Iron)
        val pieces = listOf(Wearpos.Hat, Wearpos.Legs, Wearpos.Feet)
        val worn = worn(*pieces.map { it to plates }.toTypedArray())
        for (wearpos in FortifiedArmor.armorWearpos) {
            val armor = worn[wearpos.slot] ?: armor()
            val result = tryToFortify(armor, wearpos, Fortification.Runite, worn)
            if (wearpos in pieces) {
                val expected = listOf(Fortification.Iron, Fortification.Runite)
                assertEquals(expected, (result as Result.Fortified).fortifications)
            } else {
                assertEquals(Result.TooManyPieces, result)
            }
        }
    }

    @Test
    fun `other values that are stored on the armor are kept`() {
        val charged = InvObj(TestGame.PLATEBODY, 1, vars = 12_345)
        val armor = fortify(charged, Wearpos.Hat, Fortification.EnchantedRunite).armor
        assertEquals(12_345, FortifiedArmor.withFortifications(armor, emptyList()).vars)
    }

    @Test
    fun `about 22 and a half percent of attacks break a plate off`() {
        val worn = worn(Wearpos.Torso to listOf(Fortification.Iron))
        val random = seeded()
        val attacks = 80_000
        val shattered =
            (1..attacks).count { ArmorFortifying.rollShatter(worn, false, random) != null }
        val percentage = 100.0 * shattered / attacks
        assertTrue(abs(percentage - 22.5) < 0.5) { "Was $percentage%." }
    }

    @Test
    fun `the last plate of a random fortified piece breaks off`() {
        val plates = listOf(Fortification.Iron, Fortification.EnchantedSteel, Fortification.Runite)
        val worn = worn(Wearpos.Torso to plates, Wearpos.Feet to plates, Wearpos.Hat to emptyList())
        val random = seeded()
        val shattered = (1..1_000).mapNotNull { ArmorFortifying.rollShatter(worn, false, random) }
        assertEquals(setOf(Wearpos.Torso, Wearpos.Feet), shattered.map { it.wearpos }.toSet())
        assertEquals(setOf(plates.take(2)), shattered.map { it.remaining }.toSet())
        assertEquals(setOf(TestGame.PLATEBODY), shattered.map { it.armor.id }.toSet())
    }

    @Test
    fun `plates only break off the pieces that count`() {
        val plates = listOf(Fortification.Iron)
        val worn = worn(*FortifiedArmor.armorWearpos.map { it to plates }.toTypedArray())
        val random = seeded()
        val shattered = (1..1_000).mapNotNull { ArmorFortifying.rollShatter(worn, false, random) }
        val expected = setOf(Wearpos.Torso, Wearpos.Legs, Wearpos.LeftHand)
        assertEquals(expected, shattered.map { it.wearpos }.toSet())
    }

    @Test
    fun `blighted plates only break in the Wilderness, and shield nothing outside of it`() {
        val plates = listOf(Fortification.Runite, Fortification.BlightedRunite)
        val worn = worn(Wearpos.Torso to plates, Wearpos.Legs to listOf(Fortification.BlightedIron))
        fun broken(inWilderness: Boolean): Set<Pair<Wearpos, List<Fortification>>> {
            val random = seeded()
            val all =
                (1..1_000).mapNotNull { ArmorFortifying.rollShatter(worn, inWilderness, random) }
            return all.map { it.wearpos to it.remaining }.toSet()
        }
        assertEquals(setOf(Wearpos.Torso to plates.drop(1)), broken(inWilderness = false))
        val inside = setOf(Wearpos.Torso to plates.take(1), Wearpos.Legs to emptyList())
        assertEquals(inside, broken(inWilderness = true))
    }

    @Test
    fun `dragonhide takes solid plates and fabric of its own colour only`() {
        val colours =
            mapOf(
                TestGame.GREEN_DHIDE to FabricMaterial.Green,
                TestGame.BLUE_DHIDE to FabricMaterial.Blue,
                TestGame.RED_DHIDE to FabricMaterial.Red,
                TestGame.BLACK_DHIDE to FabricMaterial.Black,
            )
        for ((obj, colour) in colours) {
            assertEquals(listOf(null, colour), materialsFor(obj))
            val wrong = FabricMaterial.entries - colour
            val results = wrong.map { putOn(obj, fabric(it), it) }.toSet()
            assertEquals(setOf(Result.WrongFabric(colour.displayName)), results)
        }
    }

    @Test
    fun `other ranged armor takes every dragon leather, and magic armor only mystic fabric`() {
        assertEquals(listOf(null) + leathers, materialsFor(TestGame.OTHER_RANGED))
        val mystic = putOn(TestGame.OTHER_RANGED, Fortification.IronFabric, FabricMaterial.Mystic)
        assertEquals(Result.WrongFabric("dragon leather"), mystic)

        assertEquals(listOf(null, FabricMaterial.Mystic), materialsFor(TestGame.MYSTIC_TOP))
        for (leather in leathers) {
            val result = putOn(TestGame.MYSTIC_TOP, Fortification.IronFabric, leather)
            assertEquals(Result.WrongFabric("mystic fabric"), result)
        }
    }

    @Test
    fun `melee armor takes no fabric, and clothing takes nothing at all`() {
        assertEquals(listOf(null), materialsFor(TestGame.PLATEBODY))
        for (material in FabricMaterial.entries) {
            val melee = putOn(TestGame.PLATEBODY, Fortification.RuniteFabric, material)
            assertEquals(Result.WrongFabric(needed = null), melee)
            val clothing = putOn(TestGame.CLOTHING, Fortification.RuniteFabric, material)
            assertEquals(Result.NoBonuses, clothing)
        }
        assertEquals(Result.NoBonuses, putOn(TestGame.CLOTHING, Fortification.Runite, null))
    }

    @Test
    fun `plates and fabric on one piece break off with the newest one first`() {
        val plates =
            listOf(
                Fortification.EnchantedRuniteFabric,
                Fortification.Iron,
                Fortification.SteelFabric,
            )
        val worn = invFactory.createWorn()
        val armor = InvObj(TestGame.MYSTIC_TOP, 1, vars = 777)
        worn[Wearpos.Torso.slot] = FortifiedArmor.withFortifications(armor, plates)
        val broken =
            List(3) {
                val shattered = ArmorFortifying.rollShatter(worn, false, TestRandom())
                checkNotNull(shattered).also { worn[Wearpos.Torso.slot] = it.armor }
            }
        assertEquals(plates.reversed(), broken.map { it.broken })
        assertEquals(
            listOf(plates.take(2), plates.take(1), emptyList()),
            broken.map { it.remaining },
        )
        assertEquals(armor, worn[Wearpos.Torso.slot])
    }

    @Test
    fun `a blighted one that lies in between takes its own kind along when it breaks`() {
        val plates =
            listOf(Fortification.Iron, Fortification.BlightedRuniteFabric, Fortification.Steel)
        val worn = invFactory.createWorn()
        val armor = InvObj(TestGame.OTHER_RANGED, 1)
        worn[Wearpos.Torso.slot] = FortifiedArmor.withFortifications(armor, plates)
        repeat(2) {
            val shattered = checkNotNull(ArmorFortifying.rollShatter(worn, false, TestRandom()))
            worn[Wearpos.Torso.slot] = shattered.armor
        }
        // Outside the Wilderness the fabric is skipped, and it moves to the first place.
        val left = worn[Wearpos.Torso.slot]
        val expected = listOf(Fortification.BlightedRuniteFabric)
        assertEquals(expected, FortifiedArmor.fortifications(left, Wearpos.Torso))
    }

    private fun fabric(material: FabricMaterial): Fortification {
        val fabric = Reinforcement.fabric(ShardMetal.Runite, material)
        return checkNotNull(fabric.fortificationOf(fabric.normal))
    }

    private fun putOn(obj: Int, plate: Fortification, material: FabricMaterial?): Result {
        val type = TestGame.objTypes.getValue(obj)
        return ArmorFortifying.fortify(worn(), InvObj(obj, 1), type, Wearpos.Torso, plate, material)
    }

    /** Returns every material that can be put on [obj], and `null` if solid plates can be. */
    private fun materialsFor(obj: Int): List<FabricMaterial?> =
        (listOf(null) + FabricMaterial.entries).filter {
            val plate = if (it == null) Fortification.Runite else fabric(it)
            putOn(obj, plate, it) is Result.Fortified
        }

    @Test
    fun `nothing breaks when nothing is fortified`() {
        // An amulet can have charges in the same place, and those must not be touched.
        val worn = worn(Wearpos.Torso to emptyList())
        worn[Wearpos.Front.slot] = InvObj(TestGame.AMULET, 1, vars = -1)
        assertNull(ArmorFortifying.rollShatter(worn, false, TestRandom()))
    }

    private fun fortify(armor: InvObj, wearpos: Wearpos, plate: Fortification): Result.Fortified =
        tryToFortify(armor, wearpos, plate) as Result.Fortified

    private fun tryToFortify(
        armor: InvObj,
        wearpos: Wearpos,
        plate: Fortification,
        worn: Inventory = worn(),
    ): Result = ArmorFortifying.fortify(worn, armor, armorType, wearpos, plate)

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
        return TestRandom().apply {
            next = random::nextInt
            nextDouble = random::nextDouble
        }
    }
}
