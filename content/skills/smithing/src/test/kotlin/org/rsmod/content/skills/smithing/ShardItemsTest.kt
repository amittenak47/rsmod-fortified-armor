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
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.events.EventBus
import org.rsmod.game.cheat.CheatCommandMap
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.queue.EngineQueueCache
import org.rsmod.game.type.obj.ObjType
import org.rsmod.plugin.scripts.ScriptContext

/* Obj transaction system is not thread-safe. */
@Execution(ExecutionMode.SAME_THREAD)
class ShardItemsTest {
    @Test
    fun `every metal can be made into every plate`() {
        for (metal in ShardMetal.entries) {
            val player = createPlayer()
            repeat(3) { player.inv[it] = InvObj(metal.bar) }
            repeat(2) { assertTrue(player.make(metal.shards)) }
            assertTrue(player.make(metal.unfinishedPlate))
            assertFalse(player.make(metal.shards))
            assertTrue(player.make(metal.fortifiedPlate))
            assertEquals(InvObj(metal.fortifiedPlate), player.inv.single())
        }
    }

    @Test
    fun `9 shards are not enough for a fortified plate, and 4 not for a blighted one`() {
        val metal = ShardMetal.Iron
        for ((plate, shards) in listOf(metal.fortifiedPlate to 9, metal.blightedPlate to 4)) {
            val player = createPlayer()
            player.inv[0] = InvObj(metal.shards, shards)
            player.inv[1] = InvObj(metal.unfinishedPlate)
            assertFalse(player.make(plate))
            assertEquals(InvObj(metal.shards, shards), player.inv[0])
            assertEquals(InvObj(metal.unfinishedPlate), player.inv[1])
        }
    }

    @Test
    fun `shards of another metal do not fit`() {
        val player = createPlayer()
        player.inv[0] = InvObj(ShardMetal.Iron.shards, 100)
        player.inv[1] = InvObj(ShardMetal.Runite.unfinishedPlate)
        for (metal in ShardMetal.entries) {
            assertFalse(player.make(metal.fortifiedPlate))
            assertFalse(player.make(metal.blightedPlate))
        }
        assertEquals(InvObj(ShardMetal.Iron.shards, 100), player.inv[0])
    }

    @Test
    fun `left over shards stay in the inventory`() {
        val player = createPlayer()
        player.inv[0] = InvObj(ShardMetal.Runite.shards, 17)
        player.inv[1] = InvObj(ShardMetal.Runite.unfinishedPlate)
        assertTrue(player.make(ShardMetal.Runite.fortifiedPlate))
        assertEquals(InvObj(ShardMetal.Runite.shards, 7), player.inv[0])
        assertEquals(InvObj(ShardMetal.Runite.fortifiedPlate), player.inv[1])
        assertNull(player.inv[2])
    }

    @Test
    fun `seven gems make enough studs for seven plates`() {
        for (gem in StudGem.entries) {
            val player = createPlayer()
            repeat(7) { player.inv[it] = InvObj(gem.gem) }
            repeat(7) { assertTrue(player.make(gem.studs)) }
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
            assertTrue(player.enchantPlate(Reinforcement.plate(metal), 9).success)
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
        val runite = Reinforcement.plate(ShardMetal.Runite)
        assertFalse(player.enchantPlate(runite, plateSlot = 4).success)
        assertEquals(InvObj(StudGem.Dragonstone.studs, 3), player.inv[2])
        assertEquals(InvObj(ShardMetal.Runite.fortifiedPlate), player.inv[4])
    }

    @Test
    fun `every fabric is made from its own shards and material, and uses up one thread`() {
        for (fabric in Reinforcement.fabrics) {
            for ((output, shards) in listOf(fabric.normal to 10, fabric.blighted to 5)) {
                val material = checkNotNull(fabric.material)
                val player = createPlayer()
                player.inv[0] = InvObj(fabric.metal.shards, shards)
                player.inv[1] = InvObj(shard_objs.thread, 1)
                player.giveMaterial(material, material.count)
                assertTrue(player.make(output)) { output.internalNameValue }
                assertEquals(InvObj(output), player.inv.single())
            }
        }
    }

    @Test
    fun `too little of anything makes no fabric and uses nothing up`() {
        for (material in FabricMaterial.entries) {
            val fabric = Reinforcement.fabric(ShardMetal.Mithril, material)
            for (missing in listOf("shards", "thread", "material")) {
                val player = createPlayer()
                val one = { name: String -> if (name == missing) 1 else 0 }
                player.inv[0] = InvObj(fabric.metal.shards, 10 - one("shards"))
                if (missing != "thread") player.inv[1] = InvObj(shard_objs.thread, 1)
                player.giveMaterial(material, material.count - one("material"))
                val before = player.inv.toList()
                assertFalse(player.make(fabric.normal)) { "$material without enough $missing" }
                assertEquals(before, player.inv.toList())
            }
        }
    }

    @Test
    fun `leather of two colours can not be used for one piece of fabric`() {
        val player = createPlayer()
        player.inv[0] = InvObj(ShardMetal.Iron.shards, 100)
        player.inv[1] = InvObj(shard_objs.thread, 10)
        repeat(2) { player.inv[2 + it] = InvObj(FabricMaterial.Green.obj) }
        repeat(2) { player.inv[4 + it] = InvObj(FabricMaterial.Blue.obj) }
        for (fabric in Reinforcement.fabrics) {
            assertFalse(player.make(fabric.normal) || player.make(fabric.blighted))
        }
        assertEquals(6, player.inv.filterNotNull().size)
    }

    @Test
    fun `mystic pieces give their own amount of fabric, also with a full inventory`() {
        val expected =
            mapOf(
                MysticPiece.Gloves to 1,
                MysticPiece.Boots to 1,
                MysticPiece.Hat to 2,
                MysticPiece.RobeBottom to 8,
                MysticPiece.RobeTop to 12,
            )
        assertEquals(expected, MysticPiece.entries.associateWith { it.fabric })
        for (piece in MysticPiece.entries) {
            assertEquals(4, piece.objs.map { it.id }.toSet().size)
            for (obj in piece.objs) {
                val player = createPlayer()
                player.inv.indices.forEach { player.inv[it] = InvObj(ShardMetal.Iron.bar) }
                player.inv[13] = InvObj(obj)
                assertTrue(player.cutMysticPiece(piece, InvObj(obj), slot = 13).success)
                assertEquals(InvObj(shard_objs.mystic_fabric, piece.fabric), player.inv[13])
                assertEquals(27, player.inv.count { it?.id == ShardMetal.Iron.bar.id })
            }
        }
    }

    @Test
    fun `only the clicked mystic piece is cut up, and nothing if it is not there any more`() {
        val player = createPlayer()
        val top = MysticPiece.RobeTop.objs.first()
        val fortified = InvObj(top, vars = 1 shl 19)
        player.inv[0] = InvObj(top)
        player.inv[5] = fortified
        assertTrue(player.cutMysticPiece(MysticPiece.RobeTop, fortified, slot = 5).success)
        assertEquals(InvObj(top), player.inv[0])
        assertEquals(12, player.inv.filterNotNull().single { it.id != top.id }.count)

        val before = player.inv.toList()
        assertFalse(player.cutMysticPiece(MysticPiece.RobeTop, InvObj(top), slot = 9).success)
        assertEquals(before, player.inv.toList())
    }

    private fun Player.giveMaterial(material: FabricMaterial, count: Int) {
        if (material == FabricMaterial.Mystic) {
            inv[2] = InvObj(material.obj, count)
        } else {
            repeat(count) { inv[2 + it] = InvObj(material.obj) }
        }
    }

    private fun Player.make(output: ObjType): Boolean {
        val recipes =
            MakeRecipe.fromBars + MakeRecipe.fromPlates + MakeRecipe.studs + MakeRecipe.fabrics
        return makeItem(recipes.single { it.output == output }).success
    }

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
