package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.api.invtx.InvTransactionsScript
import org.rsmod.api.testing.factory.invFactory
import org.rsmod.api.testing.factory.playerFactory
import org.rsmod.events.EventBus
import org.rsmod.game.cheat.CheatCommandMap
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.queue.EngineQueueCache
import org.rsmod.plugin.scripts.ScriptContext

/* Obj transaction system is not thread-safe. */
@Execution(ExecutionMode.SAME_THREAD)
class ShardItemsTest {
    @Test
    fun `28 bars turn into 140 shards, and those into a single plate`() {
        for (metal in ShardMetal.entries) {
            val player = createPlayer()
            repeat(28) { player.inv[it] = InvObj(metal.bar) }

            repeat(28) { assertTrue(player.breakBar(metal)) }
            assertEquals(InvObj(metal.shards, 140), player.inv.single())
            assertFalse(player.breakBar(metal))

            assertTrue(player.combine(metal))
            assertEquals(InvObj(metal.armorPlate), player.inv.single())

            assertTrue(player.convertItems(metal.armorPlate, 1, metal.fortifiedPlate, 1).success)
            assertEquals(InvObj(metal.fortifiedPlate), player.inv.single())
        }
    }

    @Test
    fun `139 shards are not enough and are kept`() {
        val player = createPlayer()
        player.inv[0] = InvObj(ShardMetal.Iron.shards, 139)
        assertFalse(player.combine(ShardMetal.Iron))
        assertEquals(InvObj(ShardMetal.Iron.shards, 139), player.inv.single())
    }

    @Test
    fun `shards are kept when there is no space for the plate`() {
        val player = createPlayer()
        repeat(28) { player.inv[it] = InvObj(ShardMetal.Iron.bar) }
        player.inv[3] = InvObj(ShardMetal.Steel.shards, 200)
        assertFalse(player.combine(ShardMetal.Steel))
        assertEquals(InvObj(ShardMetal.Steel.shards, 200), player.inv[3])
    }

    @Test
    fun `left over shards stay in the inventory`() {
        val player = createPlayer()
        player.inv[0] = InvObj(ShardMetal.Runite.shards, 150)
        assertTrue(player.combine(ShardMetal.Runite))
        assertEquals(InvObj(ShardMetal.Runite.shards, 10), player.inv[0])
        assertEquals(InvObj(ShardMetal.Runite.armorPlate), player.inv[1])
        assertNull(player.inv[2])
    }

    @Test
    fun `seven gems make enough studs for seven plates`() {
        for (gem in StudGem.entries) {
            val player = createPlayer()
            repeat(7) { player.inv[it] = InvObj(gem.gem) }
            repeat(7) {
                assertTrue(
                    player.convertItems(gem.gem, 1, gem.studs, ShardRecipe.STUDS_PER_GEM).success
                )
            }
            assertEquals(InvObj(gem.studs, 7 * ShardRecipe.STUDS_PER_ENCHANT), player.inv.single())
        }
    }

    @Test
    fun `enchanting swaps the clicked plate and uses up four studs`() {
        for (metal in ShardMetal.entries) {
            val player = createPlayer()
            player.inv[2] = InvObj(metal.gem.studs, 6)
            player.inv[4] = InvObj(metal.fortifiedPlate)
            player.inv[9] = InvObj(metal.fortifiedPlate)
            assertTrue(player.enchantPlate(metal, plateSlot = 9).success)
            assertEquals(InvObj(metal.gem.studs, 2), player.inv[2])
            assertEquals(InvObj(metal.fortifiedPlate), player.inv[4])
            assertEquals(InvObj(metal.enchantedPlate), player.inv[9])
        }
    }

    @Test
    fun `enchanting without enough studs changes nothing`() {
        val player = createPlayer()
        player.inv[2] = InvObj(StudGem.Dragonstone.studs, 3)
        player.inv[4] = InvObj(ShardMetal.Runite.fortifiedPlate)
        assertFalse(player.enchantPlate(ShardMetal.Runite, plateSlot = 4).success)
        assertEquals(InvObj(StudGem.Dragonstone.studs, 3), player.inv[2])
        assertEquals(InvObj(ShardMetal.Runite.fortifiedPlate), player.inv[4])
    }

    private fun Player.breakBar(metal: ShardMetal): Boolean =
        convertItems(metal.bar, 1, metal.shards, ShardRecipe.SHARDS_PER_BAR).success

    private fun Player.combine(metal: ShardMetal): Boolean =
        convertItems(metal.shards, ShardRecipe.SHARDS_PER_PLATE, metal.armorPlate, 1).success

    private fun Iterable<InvObj?>.single(): InvObj? = filterNotNull().singleOrNull()

    private fun createPlayer(): Player = playerFactory.create { inv = invFactory.createInv() }

    private companion object {
        @JvmStatic
        @BeforeAll
        fun setUp() {
            val script = InvTransactionsScript(TestGame.objTypes)
            val context = ScriptContext(EventBus(), CheatCommandMap(), EngineQueueCache())
            with(script) { context.startup() }
        }
    }
}
