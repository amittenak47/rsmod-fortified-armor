@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.UncheckedType

/**
 * Sends the same message that the client sends for a normal click on a plate in the inventory. The
 * plate goes on the best armor that the player wears, without anything else being clicked.
 */
class PlateOnBestArmorTest {
    private val plate = ShardMetal.Runite.fortifiedPlate

    private val meleeArmor: Array<Pair<Wearpos, Int>> =
        arrayOf(
            Wearpos.Torso to TestGame.PLATEBODY,
            Wearpos.Legs to TestGame.PLATELEGS,
            Wearpos.LeftHand to TestGame.KITESHIELD,
            Wearpos.Hat to TestGame.FULL_HELM,
            Wearpos.Feet to TestGame.BOOTS,
        )

    @Test
    fun `plates go on the armor with the most defence, and on the next one once that is full`() {
        val game = game(List(10) { plate }, *meleeArmor)
        // The shield and the helmet have as much defence, and the shield is the first of them.
        val order = listOf(Wearpos.Legs, Wearpos.LeftHand, Wearpos.Hat)
        for (slot in 0..8) {
            game.clickHeld(slot)
            assertNull(game.player.inv[slot])
            val expected =
                order.withIndex().associate { (index, wearpos) ->
                    wearpos to (slot + 1 - index * 3).coerceIn(0, 3)
                }
            assertEquals(expected.filterValues { it > 0 }, game.worn())
        }

        game.clickHeld(9)
        assertEquals(plate.id, game.player.inv[9]?.id)
        assertEquals(order.associateWith { 3 }, game.worn())
        assertEquals(
            "Your armor can't hold any more. You can have 3 fortified pieces on, with 3 on each.",
            game.messages().last(),
        )
    }

    @Test
    fun `one click is enough and says what it did`() {
        val game = game(listOf(plate), *meleeArmor)
        game.clickHeld(0)
        assertEquals(
            listOf("You fortify your rune_platelegs. It now has 1 of 3 plates: +3 defence."),
            game.messages(),
        )
    }

    @Test
    fun `with three fortified pieces on, those are filled and a better fourth one is not`() {
        val game = game(List(2) { plate }, *meleeArmor)
        for (wearpos in listOf(Wearpos.Torso, Wearpos.Hat, Wearpos.Feet)) {
            val armor = checkNotNull(game.player.worn[wearpos.slot])
            val plates = List(2) { Fortification.Iron }
            game.player.worn[wearpos.slot] = FortifiedArmor.withFortifications(armor, plates)
        }
        game.clickHeld(0)
        assertEquals(mapOf(Wearpos.Torso to 2, Wearpos.Hat to 3, Wearpos.Feet to 2), game.worn())
        game.clickHeld(1)
        assertEquals(mapOf(Wearpos.Torso to 3, Wearpos.Hat to 3, Wearpos.Feet to 2), game.worn())
    }

    @Test
    fun `a plate that broke off the best piece is the first one to be replaced`() {
        val game = game(List(5) { plate }, *meleeArmor)
        (0..3).forEach { game.clickHeld(it) }
        val legs = checkNotNull(game.player.worn[Wearpos.Legs.slot])
        game.player.worn[Wearpos.Legs.slot] =
            FortifiedArmor.withFortifications(legs, List(2) { Fortification.Runite })
        game.clickHeld(4)
        assertEquals(mapOf(Wearpos.Legs to 3, Wearpos.LeftHand to 1), game.worn())
    }

    @Test
    fun `fabric goes on the best armor that it fits on`() {
        val green = shard_objs.fabric("runite", "green")
        val blue = shard_objs.fabric("runite", "blue")
        val worn =
            arrayOf(
                Wearpos.Legs to TestGame.PLATELEGS,
                Wearpos.Torso to TestGame.GREEN_DHIDE,
                Wearpos.Hat to TestGame.FULL_HELM,
            )
        val game = game(listOf(blue, green, plate), *worn)
        game.clickHeld(0)
        assertEquals(blue.id, game.player.inv[0]?.id)
        assertEquals(
            "This fabric doesn't match any armor you're wearing. " +
                "It's made of blue dragon leather.",
            game.messages().last(),
        )
        // That did not take any time, so the next one can go on right away.
        game.clickHeld(1, wait = 0)
        assertEquals(mapOf(Wearpos.Torso to 1), game.worn())
        game.clickHeld(2)
        assertEquals(mapOf(Wearpos.Torso to 1, Wearpos.Legs to 1), game.worn())
    }

    @Test
    fun `fabric is refused for the right reason once the only armor that it fits on is full`() {
        val green = shard_objs.fabric("runite", "green")
        val worn =
            arrayOf(
                Wearpos.Torso to TestGame.GREEN_DHIDE,
                Wearpos.Legs to TestGame.PLATELEGS,
                Wearpos.Hat to TestGame.FULL_HELM,
            )
        val game = game(List(4) { green } + plate, *worn)
        (0..3).forEach { game.clickHeld(it) }
        assertEquals(green.id, game.player.inv[3]?.id)
        assertEquals(
            "The armor that matches this fabric can't hold any more.",
            game.messages().last(),
        )
        game.clickHeld(4)
        assertEquals(mapOf(Wearpos.Torso to 3, Wearpos.Legs to 1), game.worn())
    }

    @Test
    fun `another colour of fabric on the only armor that it fits on is the reason that is given`() {
        val green = shard_objs.fabric("runite", "green")
        val blue = shard_objs.fabric("runite", "blue")
        val game =
            game(
                listOf(green, blue),
                Wearpos.Torso to TestGame.OTHER_RANGED,
                Wearpos.Legs to TestGame.PLATELEGS,
            )
        game.clickHeld(0)
        game.clickHeld(1)
        assertEquals(blue.id, game.player.inv[1]?.id)
        assertEquals(mapOf(Wearpos.Torso to 1), game.worn())
        assertTrue(
            game.messages().last().endsWith("All fabric on one piece of armor has to be the same.")
        ) {
            game.messages().last()
        }
    }

    @Test
    fun `nothing happens without armor that can be fortified`() {
        val worn =
            arrayOf(
                Wearpos.LeftHand to TestGame.DEFENDER,
                Wearpos.Front to TestGame.AMULET,
                Wearpos.Torso to TestGame.CLOTHING,
            )
        for (armor in listOf(emptyArray(), worn)) {
            val game = game(listOf(plate), *armor)
            game.clickHeld(0)
            assertEquals(plate.id, game.player.inv[0]?.id)
            assertEquals(emptyMap<Wearpos, Int>(), game.worn())
            assertEquals(
                "You aren't wearing any armor that you can fortify.",
                game.messages().last(),
            )
            assertEquals(-1, game.player.plateDelay)
        }
    }

    @Test
    fun `fast clicks put on one plate every two ticks, and never hold up an attack`() {
        val game = game(List(3) { plate }, *meleeArmor)
        game.player.actionDelay = 100
        val added =
            (0..4).map { tick ->
                val slot = game.player.inv.indexOfFirst { it != null }
                game.clickHeld(slot, wait = if (tick == 0) 0 else 1)
                game.clickHeld(game.player.inv.indexOfFirst { it != null }.coerceAtLeast(0), 0)
                game.worn().values.sum()
            }
        assertEquals(listOf(1, 1, 2, 2, 3), added)
        assertEquals(100, game.player.actionDelay)
    }

    @Test
    fun `a player who can't do anything for a moment keeps the plate`() {
        val game = game(listOf(plate), *meleeArmor)
        game.cycle()
        game.player.delay(3)
        game.clickHeld(0, wait = 0)
        assertEquals(plate.id, game.player.inv[0]?.id)
        game.clickHeld(0, wait = 4)
        assertEquals(mapOf(Wearpos.Legs to 1), game.worn())
    }

    @Test
    fun `every finished plate and fabric has the option, and nothing unfinished does`() {
        val finished = Reinforcement.entries.flatMap { it.kinds }.map { it.internalNameValue }
        val (withOption, others) = TestObjs.built().partition { it.iop[0] == FortifiedObjs.FORTIFY }
        assertEquals(finished.toSet(), withOption.map { it.internalNameValue }.toSet())
        assertTrue(others.all { it.iop[0] == null })
    }

    private fun game(inv: List<ObjType>, vararg worn: Pair<Wearpos, Int>): TestGame {
        val game = TestGame()
        worn.forEach { (wearpos, obj) -> game.player.worn[wearpos.slot] = InvObj(obj, 1) }
        inv.forEachIndexed { slot, type -> game.player.inv[slot] = InvObj(type) }
        game.client.sent.clear()
        return game
    }

    /** How many plates there are on each fortified piece that the player wears. */
    private fun TestGame.worn(): Map<Wearpos, Int> =
        FortifiedArmor.fortifiedWearpos(player.worn).associateWith {
            FortifiedArmor.fortifications(player.worn[it.slot], it).size
        }
}
