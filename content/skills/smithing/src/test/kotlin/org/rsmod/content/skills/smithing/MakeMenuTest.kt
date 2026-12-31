@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.content
import org.rsmod.api.config.refs.objs
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.util.UncheckedType

/** Opens the "What would you like to make?" menu, clicks an option in it and waits. */
class MakeMenuTest {
    @Test
    fun `a bar on a furnace shows the shards of every metal that the player has bars of`() {
        val game = TestGame()
        game.give(ShardMetal.Mithril.bar, ShardMetal.Iron.bar, ShardMetal.Iron.bar)
        game.useOnLoc(content.furnace, slot = 1)

        val menu = game.menus().single()
        assertEquals(13, menu.values[0])
        assertEquals("What would you like to make?|iron_shards|mithril_shards", menu.values[1])
        assertEquals(2, menu.values[2])
        val shown = menu.values.subList(3, 13)
        val expected = listOf(ShardMetal.Iron.shards.id, ShardMetal.Mithril.shards.id)
        assertEquals(expected + List(8) { -1 }, shown)
    }

    @Test
    fun `picking a metal and an amount melts that many bars, one every three cycles`() {
        val game = TestGame()
        val iron = ShardMetal.Iron
        game.give(*Array(5) { iron.bar }, ShardMetal.Runite.bar)
        game.useOnLoc(content.furnace, slot = 5)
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
    fun `28 bars become 140 shards, one plate, and one fortified plate`() {
        for (metal in ShardMetal.entries) {
            val game = TestGame()
            game.give(*Array(28) { metal.bar })
            game.useOnLoc(content.furnace, slot = 0)
            game.pickInMenu(option = 'a', count = 28)
            game.cycle(28 * ShardRecipe.CYCLES_PER_BAR)
            assertEquals(140, game.count(metal.shards))
            assertEquals(0, game.count(metal.bar))

            game.clickHeld(metal.shards)
            assertEquals(0, game.count(metal.shards))
            assertEquals(1, game.count(metal.armorPlate))

            val slot = game.player.inv.indices.first { game.player.inv[it] != null }
            game.useOnLoc(content.anvil, slot)
            assertEquals(25, game.menus().last().values[0])
            game.pickInMenu(option = 'a', count = 1)
            game.cycle(ShardRecipe.CYCLES_PER_PLATE)
            assertEquals(listOf(InvObj(metal.fortifiedPlate)), game.player.inv.filterNotNull())
        }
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
        val game = TestGame()
        game.give(ShardMetal.Iron.bar)
        game.useOnLoc(content.furnace, slot = 0)
        game.pickInMenu(option = 'b', count = 1)
        game.pickInMenu(option = 'a', count = 2)
        game.cycle(10)
        assertEquals(1, game.count(ShardMetal.Iron.bar))
    }

    @Test
    fun `clicking away from the menu makes nothing`() {
        val game = TestGame()
        game.give(ShardMetal.Iron.bar)
        game.useOnLoc(content.furnace, slot = 0)
        game.closeMenu()
        game.pickInMenu(option = 'a', count = 1)
        game.cycle(10)
        assertEquals(1, game.count(ShardMetal.Iron.bar))
        assertTrue(game.menus().isNotEmpty())
    }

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
