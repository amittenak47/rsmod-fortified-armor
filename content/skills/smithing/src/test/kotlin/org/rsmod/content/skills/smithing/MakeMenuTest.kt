@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.content
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.util.UncheckedType

/** Opens the "What would you like to make?" menu, clicks an option in it and waits. */
class MakeMenuTest {
    @Test
    fun `a bar on an anvil shows shards and an unfinished plate of every metal held`() {
        val game = atAnvil()
        game.give(ShardMetal.Mithril.bar, ShardMetal.Iron.bar, ShardMetal.Iron.bar)
        game.useOnLoc(content.anvil, slot = 1)

        val menu = game.menus().single()
        assertEquals(25, menu.values[0])
        val names =
            listOf("iron_shards", "iron_armor_plate", "mithril_shards", "mithril_armor_plate")
        assertEquals("What would you like to make?|" + names.joinToString("|"), menu.values[1])
        assertEquals(2, menu.values[2])
        val shown = menu.values.subList(3, 13)
        val expected =
            listOf(ShardMetal.Iron, ShardMetal.Mithril).flatMap {
                listOf(it.shards.id, it.unfinishedPlate.id)
            }
        assertEquals(expected + List(6) { -1 }, shown)
    }

    @Test
    fun `picking an option and an amount uses that many bars, one every three cycles`() {
        val game = atAnvil()
        val iron = ShardMetal.Iron
        game.give(*Array(5) { iron.bar }, ShardMetal.Runite.bar)
        game.useOnLoc(content.anvil, slot = 5)
        game.pickInMenu(option = 'a', count = 3)

        game.cycle(2)
        assertEquals(0, game.count(iron.shards))
        game.cycle(1)
        assertEquals(5, game.count(iron.shards))
        game.cycle(20)
        assertEquals(15, game.count(iron.shards))
        assertEquals(2, game.count(iron.bar))
        assertEquals(1, game.count(ShardMetal.Runite.bar))
    }

    @Test
    fun `27 bars become 135 shards, and with 13 more bars those are 13 fortified plates`() {
        for (metal in ShardMetal.entries) {
            val game = atAnvil()
            game.give(*Array(27) { metal.bar })
            game.useOnLoc(content.anvil, slot = 0)
            game.pickInMenu(option = 'a', count = 27)
            game.cycle(27 * ShardRecipe.CYCLES_PER_BAR)
            assertEquals(135, game.count(metal.shards))
            assertEquals(0, game.count(metal.bar))

            repeat(13) { game.player.inv[it + 1] = InvObj(metal.bar) }
            game.useOnLoc(content.anvil, slot = 1)
            game.pickInMenu(option = 'b', count = 13)
            game.cycle(13 * ShardRecipe.CYCLES_PER_UNFINISHED_PLATE)
            assertEquals(13, game.count(metal.unfinishedPlate))

            game.useOnLoc(content.anvil, slot = 1)
            val menu = game.menus().last().values
            val made = listOf(metal.fortifiedPlate.id, metal.blightedPlate.id)
            assertEquals(made, menu.subList(3, 5))
            assertEquals(13, menu[2])
            game.pickInMenu(option = 'a', count = 13)
            game.cycle(13 * ShardRecipe.CYCLES_PER_PLATE)
            assertEquals(13, game.count(metal.fortifiedPlate))
            // The plates, the hammer, and the 5 shards that are left.
            assertEquals(5, game.count(metal.shards))
            assertEquals(15, game.player.inv.filterNotNull().size)
        }
    }

    @Test
    fun `two bars are enough for a blighted plate, also when the shards are used on the anvil`() {
        for (metal in ShardMetal.entries) {
            val game = atAnvil()
            game.give(metal.unfinishedPlate)
            game.player.inv[1] = InvObj(metal.shards, ShardRecipe.SHARDS_PER_BAR)
            game.useOnLoc(content.anvil, slot = 1)
            assertEquals(metal.blightedPlate.id, game.menus().last().values[3])
            assertEquals(-1, game.menus().last().values[4])
            game.pickInMenu(option = 'a', count = 1)
            game.cycle(ShardRecipe.CYCLES_PER_PLATE)
            assertEquals(listOf(InvObj(metal.blightedPlate)), game.heldExceptHammer())
        }
    }

    @Test
    fun `the player is told what is missing, and nothing is used up`() {
        val metal = ShardMetal.Runite
        val shards = InvObj(metal.shards, 4)
        val game = atAnvil()
        game.player.inv[0] = shards
        game.player.inv[1] = InvObj(ShardMetal.Iron.unfinishedPlate)
        game.useOnLoc(content.anvil, slot = 0)
        assertEquals(
            "You need an unfinished runite armor plate to hammer these shards into.",
            game.messages().last(),
        )

        game.player.inv[1] = InvObj(metal.unfinishedPlate)
        for (slot in 0..1) {
            game.useOnLoc(content.anvil, slot)
            assertEquals(
                "You need 10 runite shards to fill the plate, or 5 to make a blighted one. " +
                    "You have 4.",
                game.messages().last(),
            )
        }
        assertEquals(emptyList<RunClientScript>(), game.menus())
        assertEquals(listOf(shards, InvObj(metal.unfinishedPlate)), game.heldExceptHammer())
    }

    @Test
    fun `a hammer is needed for every step, and any kind of hammer will do`() {
        val metal = ShardMetal.Steel
        val game = TestGame()
        game.give(metal.bar, metal.unfinishedPlate)
        game.player.inv[2] = InvObj(metal.shards, 10)
        for (slot in 0..2) {
            game.useOnLoc(content.anvil, slot)
            assertEquals("You need a hammer to work the metal with.", game.messages().last())
        }
        assertEquals(emptyList<RunClientScript>(), game.menus())

        for (hammer in shard_objs.hammers) {
            game.player.inv[3] = InvObj(hammer)
            val menus = game.menus().size
            game.useOnLoc(content.anvil, slot = 0)
            assertEquals(menus + 1, game.menus().size)
            game.closeMenu()
        }

        // It can also be dropped after the menu was opened.
        game.useOnLoc(content.anvil, slot = 0)
        game.pickInMenu(option = 'a', count = 1)
        game.player.inv[3] = null
        game.cycle(10)
        assertEquals(1, game.count(metal.bar))
    }

    @Test
    fun `each metal needs its own Smithing level, and lower ones can still be worked`() {
        val levels = listOf(15, 30, 50, 70, 85)
        for ((metal, level) in ShardMetal.entries.zip(levels)) {
            val game = atAnvil()
            game.give(metal.bar, metal.unfinishedPlate, ShardMetal.Iron.bar)
            game.player.inv[3] = InvObj(metal.shards, 10)
            game.setSmithing(level - 1)
            for (slot in listOf(0, 1, 3)) {
                game.useOnLoc(content.anvil, slot)
                val name = metal.displayName
                val message = "You need a Smithing level of $level to work $name."
                assertEquals(message, game.messages().last())
            }
            assertEquals(emptyList<RunClientScript>(), game.menus())
            if (metal != ShardMetal.Iron) {
                // The metal that is out of reach is not in the menu either.
                game.useOnLoc(content.anvil, slot = 2)
                val iron = listOf(ShardMetal.Iron.shards.id, ShardMetal.Iron.unfinishedPlate.id)
                assertEquals(iron + -1, game.menus().last().values.subList(3, 6))
                game.closeMenu()
            }

            game.setSmithing(level)
            game.useOnLoc(content.anvil, slot = 0)
            assertTrue(metal.shards.id in game.menus().last().values.subList(3, 13))
        }
    }

    @Test
    fun `every bar gives the normal Smithing experience, and filling a plate gives none`() {
        val xp = listOf(25.0, 37.5, 50.0, 62.5, 75.0)
        for ((metal, perBar) in ShardMetal.entries.zip(xp)) {
            val game = atAnvil()
            game.give(metal.bar, metal.bar, metal.bar)
            val before = game.smithingXp()
            game.useOnLoc(content.anvil, slot = 0)
            game.pickInMenu(option = 'a', count = 2)
            game.cycle(2 * ShardRecipe.CYCLES_PER_BAR)
            assertEquals(2 * perBar, game.smithingXp() - before)

            val bar = game.player.inv.indices.first { game.player.inv[it]?.id == metal.bar.id }
            game.useOnLoc(content.anvil, bar)
            game.pickInMenu(option = 'b', count = 1)
            game.cycle(ShardRecipe.CYCLES_PER_UNFINISHED_PLATE)
            assertEquals(3 * perBar, game.smithingXp() - before)

            val plate = metal.unfinishedPlate.id
            val slot = game.player.inv.indices.first { game.player.inv[it]?.id == plate }
            game.useOnLoc(content.anvil, slot)
            game.pickInMenu(option = 'a', count = 1)
            game.cycle(ShardRecipe.CYCLES_PER_PLATE)
            assertEquals(1, game.count(metal.fortifiedPlate))
            assertEquals(3 * perBar, game.smithingXp() - before)
        }
    }

    @Test
    fun `shards can not be put into a plate without an anvil`() {
        val metal = ShardMetal.Steel
        val game = TestGame()
        game.player.inv[0] = InvObj(metal.shards, 10)
        game.player.inv[1] = InvObj(metal.unfinishedPlate)
        for ((selected, target) in listOf(0 to 1, 1 to 0)) {
            game.useOnHeld(selected, target)
            assertEquals(
                "You need an anvil to hammer the shards into the plate.",
                game.messages().last(),
            )
        }
        assertEquals(2, game.messages().size)
        assertEquals(10, game.count(metal.shards))
    }

    @Test
    fun `making plates stops when the shards run out`() {
        val metal = ShardMetal.Mithril
        val game = atAnvil()
        game.give(*Array(4) { metal.unfinishedPlate })
        game.player.inv[4] = InvObj(metal.shards, 25)
        game.useOnLoc(content.anvil, slot = 0)
        game.pickInMenu(option = 'a', count = 4)
        game.cycle(40)
        assertEquals(2, game.count(metal.fortifiedPlate))
        assertEquals(2, game.count(metal.unfinishedPlate))
        assertEquals(5, game.count(metal.shards))
    }

    @Test
    fun `a chisel on a gem makes four studs from each`() {
        for (gem in StudGem.entries) {
            val game = TestGame()
            game.give(objs.chisel, gem.gem, gem.gem)
            game.useOnHeld(slot = 0, target = 2)
            val menu = game.menus().single()
            assertEquals(12, menu.values[0])
            assertEquals(gem.studs.id, menu.values[3])
            game.pickInMenu(option = 'a', count = 2)
            game.cycle(2 * ShardRecipe.CYCLES_PER_GEM)
            assertEquals(8, game.count(gem.studs))
            assertEquals(0, game.count(gem.gem))
            assertEquals(1, game.count(objs.chisel))
        }
    }

    @Test
    fun `an option that is not in the menu can not be picked`() {
        val game = atAnvil()
        game.give(ShardMetal.Iron.bar)
        game.useOnLoc(content.anvil, slot = 0)
        game.pickInMenu(option = 'c', count = 1)
        game.pickInMenu(option = 'a', count = 2)
        game.cycle(10)
        assertEquals(1, game.count(ShardMetal.Iron.bar))
    }

    @Test
    fun `clicking away from the menu makes nothing`() {
        val game = atAnvil()
        game.give(ShardMetal.Iron.bar)
        game.useOnLoc(content.anvil, slot = 0)
        game.closeMenu()
        game.pickInMenu(option = 'a', count = 1)
        game.cycle(10)
        assertEquals(1, game.count(ShardMetal.Iron.bar))
        assertTrue(game.menus().isNotEmpty())
    }

    /** The hammer is in the last slot of the inventory. */
    private fun atAnvil(): TestGame =
        TestGame().apply { player.inv[player.inv.indices.last] = InvObj(objs.hammer) }

    private fun TestGame.heldExceptHammer(): List<InvObj> =
        player.inv.filterNotNull().filter { it.id != objs.hammer.id }

    private fun TestGame.setSmithing(level: Int) {
        player.statMap.setBaseLevel(stats.smithing, level.toByte())
        player.statMap.setCurrentLevel(stats.smithing, level.toByte())
    }

    private fun TestGame.smithingXp(): Double = player.statMap.getFineXP(stats.smithing) / 10.0

    private fun TestGame.give(vararg objs: ObjType) {
        objs.forEachIndexed { slot, type -> player.inv[slot] = InvObj(type) }
    }

    private fun TestGame.count(type: ObjType): Int =
        player.inv.filterNotNull().filter { it.id == type.id }.sumOf { it.count }

    /** The messages that open the menu, as sent to the client. */
    private fun TestGame.menus(): List<RunClientScript> =
        client.sent.filterIsInstance<RunClientScript>().filter { it.id == SKILL_MULTI_SETUP }

    private companion object {
        private const val SKILL_MULTI_SETUP = 2046
    }
}
