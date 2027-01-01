@file:OptIn(InternalApi::class, UncheckedType::class)

package org.rsmod.content.skills.smithing

import java.nio.file.Path
import kotlin.io.path.createDirectory
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.openrs2.cache.Cache
import org.openrs2.cache.DiskStore
import org.openrs2.cache.Store
import org.rsmod.annotations.InternalApi
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.events.PlayerAttackedEvent
import org.rsmod.api.player.worn.HeldEquipOp
import org.rsmod.api.player.worn.WornUnequipOp
import org.rsmod.api.registry.player.PlayerRegistry
import org.rsmod.api.registry.zone.ZonePlayerActivityBitSet
import org.rsmod.api.type.updater.orbit.FortifiedOrbitPacker
import org.rsmod.api.type.updater.orbit.OrbitColours
import org.rsmod.content.skills.smithing.configs.GemColours
import org.rsmod.content.skills.smithing.configs.MetalColours
import org.rsmod.content.skills.smithing.configs.SmithingSpotanims
import org.rsmod.content.skills.smithing.scripts.OrbitingPlatesScript
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.cheat.CheatCommandMap
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.player.SessionStateEvent
import org.rsmod.game.hit.Hit
import org.rsmod.game.hit.HitType
import org.rsmod.game.hit.Hitmark
import org.rsmod.game.inv.InvObj
import org.rsmod.game.queue.EngineQueueCache
import org.rsmod.game.spot.EntitySpotanim
import org.rsmod.game.type.npc.NpcTypeBuilder
import org.rsmod.game.type.obj.FortifiedLook
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedOrbit.Pace
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.ParamMap
import org.rsmod.game.type.util.UncheckedType
import org.rsmod.map.CoordGrid
import org.rsmod.map.zone.ZoneKey
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.routefinder.collision.CollisionFlagMap

/** Checks which spot animations the clients are sent at the end of every tick. */
class OrbitingPlatesTest {
    @Test
    fun `the first plate starts to orbit at once, and is sent again after every loop`() {
        val game = OrbitGame()
        game.game.player.inv[0] = InvObj(ShardMetal.Runite.fortifiedPlate)
        game.wear(Wearpos.Torso)
        assertEquals(emptyList<Sent>(), game.tick(12))

        game.game.useOnWorn(slot = 0, Wearpos.Torso)
        val first = game.tick().single()
        assertEquals(ring(Wearpos.Torso, plates = 1, RUNITE, game.clock), first)
        repeat(3) {
            assertEquals(emptyList<Sent>(), game.tick(19))
            assertEquals(listOf(first), game.tick())
        }
    }

    @Test
    fun `every plate changes the look at once, and the loop goes on`() {
        val game = OrbitGame()
        val plates = List(3) { ShardMetal.Runite.fortifiedPlate }
        plates.forEachIndexed { slot, plate -> game.game.player.inv[slot] = InvObj(plate) }
        game.wear(Wearpos.Torso)
        for (slot in plates.indices) {
            game.game.useOnWorn(slot, Wearpos.Torso)
            assertEquals(listOf(ring(Wearpos.Torso, slot + 1, RUNITE, game.clock + 1)), game.tick())
            assertEquals(emptyList<Sent>(), game.tick(2))
        }
    }

    @Test
    fun `plates come and go with the armor`() {
        val game = OrbitGame()
        val player = game.game.player
        player.inv[0] = fortified(Fortification.Iron, Fortification.Runite)
        game.game.get(HeldEquipOp::class.java).equip(player, invSlot = 0, player.inv)
        // The look is the one of the first plate.
        assertEquals(listOf(ring(Wearpos.Torso, plates = 2, IRON, game.clock + 1)), game.tick())

        val torso = Wearpos.Torso.slot
        game.game.get(WornUnequipOp::class.java).unequip(player, torso, player.worn, player.inv)
        assertEquals(listOf(cleared(Wearpos.Torso)), game.tick())
        assertEquals(emptyList<Sent>(), game.tick(25))
    }

    @Test
    fun `swapping armor replaces the plates without clearing the slot first`() {
        val game = OrbitGame()
        val player = game.game.player
        game.wear(Wearpos.Torso, Fortification.Iron)
        game.logIn()
        game.tick()
        player.inv[0] = fortified(Fortification.EnchantedRunite)
        game.game.get(HeldEquipOp::class.java).equip(player, invSlot = 0, player.inv)
        val expected = ring(Wearpos.Torso, plates = 1, ENCHANTED_RUNITE, game.clock + 1)
        assertEquals(listOf(expected), game.tick())

        // Armor without plates.
        player.inv[0] = InvObj(TestGame.PLATEBODY, 1)
        game.game.get(HeldEquipOp::class.java).equip(player, invSlot = 0, player.inv)
        assertEquals(listOf(cleared(Wearpos.Torso)), game.tick())
        assertEquals(emptyList<Sent>(), game.tick(25))
    }

    @Test
    fun `players who log in with plates on all pieces see one ring for each`() {
        val game = OrbitGame()
        FortifiedOrbit.wearpos.forEach { game.wear(it, Fortification.BlightedRunite) }
        assertEquals(emptyList<Sent>(), game.tick())
        game.logIn()
        val rings =
            FortifiedOrbit.wearpos.map { ring(it, plates = 1, BLIGHTED_RUNITE, game.clock + 1) }
        assertEquals(rings, game.tick())
        assertEquals(rings.size, rings.map { it.slot }.toSet().size)
        // They are all sent together again, also if one of them was put on later.
        game.tick(4)
        game.wear(Wearpos.Hat, Fortification.Iron)
        val hat = ring(Wearpos.Hat, plates = 1, IRON, game.clock + 1)
        assertEquals(listOf(hat), game.tick())
        assertEquals(emptyList<Sent>(), game.tick(14))
        assertEquals(6, game.tick().size)
    }

    @Test
    fun `the last plate stops at once when it shatters, and the burst is still shown`() {
        val game = OrbitGame()
        game.wear(Wearpos.Torso, Fortification.Runite, Fortification.Runite)
        game.logIn()
        game.tick()
        game.game.random.nextDouble = { 0.0 }
        game.attack()
        assertEquals(listOf(ring(Wearpos.Torso, plates = 1, RUNITE, game.clock + 1)), game.tick())
        game.attack()
        val burst = Sent(SmithingSpotanims.burst.id, slot = 0)
        val blast = Sent(SmithingSpotanims.blast.id, slot = 1)
        assertEquals(listOf(burst, blast, cleared(Wearpos.Torso)), game.tick())
        assertEquals(emptyList<Sent>(), game.tick(25))
    }

    @Test
    fun `nothing orbits players while they are transformed or hidden`() {
        val game = OrbitGame()
        val player = game.game.player
        game.wear(Wearpos.Torso, Fortification.Runite)
        game.logIn()
        game.tick()
        val changes: List<Pair<() -> Unit, () -> Unit>> =
            listOf(
                { player.transmog = npc } to { player.transmog = null },
                { player.appearance.softHidden = true } to { player.appearance.softHidden = false },
                { player.hidden = true } to { player.hidden = false },
            )
        for ((change, undo) in changes) {
            change()
            assertEquals(listOf(cleared(Wearpos.Torso)), game.tick())
            assertEquals(emptyList<Sent>(), game.tick(13))
            undo()
            assertEquals(listOf(ring(Wearpos.Torso, 1, RUNITE, game.clock + 1)), game.tick())
        }
    }

    @Test
    fun `players who come into view see the plates soon, at the right point of the loop`() {
        val game = OrbitGame()
        game.wear(Wearpos.Torso, Fortification.Runite)
        game.logIn()
        game.tick(5)
        val other = game.game.createPlayer()
        game.move(other, game.game.player.coords.translate(16, 0))
        assertEquals(emptyList<Sent>(), game.tick())
        game.move(other, game.game.player.coords.translate(15, 0))
        assertEquals(listOf(ring(Wearpos.Torso, 1, RUNITE, game.clock + 1)), game.tick())

        // Somebody who stays is not new, and this is the start of the next loop.
        game.move(other, game.game.player.coords.translate(10, -3))
        assertEquals(emptyList<Sent>(), game.tick(19))
        assertEquals(1, game.tick().size)

        // The plates are not sent on every tick while many players are coming and going.
        val sent =
            (1..6).map {
                game.move(game.game.createPlayer(), game.game.player.coords)
                game.tick().size
            }
        assertEquals(listOf(0, 0, 1, 0, 0, 1), sent)

        // Players on other floors can not see each other.
        game.tick(4)
        game.move(game.game.createPlayer(), game.game.player.coords.translate(0, 0, 1))
        assertEquals(emptyList<Sent>(), game.tick(3))
    }

    @Test
    fun `the plates get faster while the player runs, without a jump in their loop`() {
        val game = OrbitGame()
        game.wear(Wearpos.Torso, Fortification.Runite)
        game.logIn()
        game.tick()
        // Walking changes nothing.
        repeat(5) { assertEquals(emptyList<Sent>(), game.step(tiles = 1)) }

        var phase = (game.clock + 1) % 20
        assertEquals(listOf(running(Pace.SpeedingUp, phase)), game.step(tiles = 2))
        repeat(9) { assertEquals(emptyList<Sent>(), game.step(tiles = 2)) }
        // Ten ticks of running are a whole loop.
        assertEquals(listOf(running(Pace.Running, phase)), game.step(tiles = 2))
        // The last step is a single tile.
        assertEquals(emptyList<Sent>(), game.step(tiles = 1))
        phase = (phase + 4) % 20
        assertEquals(listOf(running(Pace.SlowingDown, phase)), game.tick())
        assertEquals(emptyList<Sent>(), game.tick(19))
        assertEquals(listOf(running(Pace.Calm, phase)), game.tick())
        assertEquals(emptyList<Sent>(), game.tick(19))
    }

    @Test
    fun `stopping for a single tick does not slow the plates down`() {
        val game = OrbitGame()
        game.wear(Wearpos.Torso, Fortification.Runite)
        game.logIn()
        game.tick()
        assertEquals(1, game.step(tiles = 2).size)
        repeat(4) {
            assertEquals(emptyList<Sent>(), game.tick())
            assertEquals(emptyList<Sent>(), game.step(tiles = 2))
        }
    }

    @Test
    fun `other changes while running keep the pace`() {
        val game = OrbitGame()
        game.wear(Wearpos.Torso, Fortification.Runite)
        game.logIn()
        game.tick()
        val phase = (game.clock + 1) % 20
        game.step(tiles = 2)
        game.wear(Wearpos.Hat, Fortification.Runite)
        val hat = running(Pace.Running, (phase + 2) % 20, Wearpos.Hat)
        assertEquals(listOf(hat), game.step(tiles = 2))
        val other = game.game.createPlayer()
        game.move(other, game.game.player.coords)
        game.step(tiles = 2)
        val rings = listOf(Wearpos.Torso, Wearpos.Hat)
        val sent = game.step(tiles = 2)
        assertEquals(
            rings.map { running(Pace.Running, (phase + 6) % 20, it) }.toSet(),
            sent.toSet(),
        )
    }

    @Test
    fun `the plates are calm and sent again after a teleport`() {
        val game = OrbitGame()
        val player = game.game.player
        game.wear(Wearpos.Torso, Fortification.Runite)
        game.logIn()
        game.tick()
        game.move(player, player.coords.translate(0, 3))
        assertEquals(listOf(ring(Wearpos.Torso, 1, RUNITE, game.clock + 1)), game.tick())
        game.move(player, player.coords.translate(0, 0, 1))
        assertEquals(listOf(ring(Wearpos.Torso, 1, RUNITE, game.clock + 1)), game.tick())

        val phase = (game.clock + 1) % 20
        game.step(tiles = 2)
        game.move(player, player.coords.translate(0, 20))
        assertEquals(listOf(running(Pace.Calm, (phase + 2) % 20)), game.tick())
        assertEquals(emptyList<Sent>(), game.tick(19))
    }

    @Test
    fun `nothing is sent for other armor, or after the player has left`() {
        val game = OrbitGame(magic = false)
        game.wear(Wearpos.Torso, Fortification.Runite)
        game.logIn()
        assertEquals(emptyList<Sent>(), game.tick(25))

        val leaving = OrbitGame()
        leaving.wear(Wearpos.Torso, Fortification.Runite)
        leaving.logIn()
        assertEquals(1, leaving.tick().size)
        leaving.game
            .get(EventBus::class.java)
            .publish(SessionStateEvent.Delete(leaving.game.player))
        assertEquals(emptyList<Sent>(), leaving.tick(25))
    }

    @Test
    fun `nothing is sent if the client would not know the ids`(@TempDir directory: Path) {
        DiskStore.create(directory).use { it.create(Store.ARCHIVESET) }
        Cache.open(directory).use { empty ->
            val game = OrbitGame(cache = empty)
            game.wear(Wearpos.Torso, Fortification.Runite)
            game.logIn()
            assertEquals(emptyList<Sent>(), game.tick(25))
        }
    }

    @Test
    fun `the plates in the air have the same colours as the ones in the inventory`() {
        val metals = with(MetalColours) { listOf(iron, steel, mithril, adamantite, runite) }
        val gems = with(GemColours) { listOf(sapphire, emerald, ruby, diamond, dragonstone) }
        for (metal in 0 until FortifiedLook.METALS) {
            val look = FortifiedLook(1, metal, isEnchanted = false, isBlighted = false, false)
            assertEquals(metals[metal].light, OrbitColours.metal(look))
            assertEquals(metals[metal].shine, OrbitColours.studs(look))
            assertEquals(gems[metal].light, OrbitColours.studs(look.copy(isEnchanted = true)))
        }
    }

    private data class Sent(val spotanim: Int, val slot: Int)

    /** The loop follows the clock for players who have not been running. */
    private fun ring(wearpos: Wearpos, plates: Int, colour: Int, clock: Int): Sent {
        val tick = clock % FortifiedOrbit.LOOP_TICKS
        val spotanim = FortifiedOrbit.spotanim(wearpos, plates, colour, Pace.Calm, tick)
        return Sent(spotanim, FortifiedOrbit.slot(wearpos))
    }

    private fun running(pace: Pace, phase: Int, wearpos: Wearpos = Wearpos.Torso): Sent =
        Sent(
            FortifiedOrbit.spotanim(wearpos, plates = 1, RUNITE, pace, phase),
            FortifiedOrbit.slot(wearpos),
        )

    private fun cleared(wearpos: Wearpos): Sent =
        Sent(FortifiedOrbit.NO_SPOTANIM, FortifiedOrbit.slot(wearpos))

    /** @param magic if the armor that is used in these tests is for magic. */
    private class OrbitGame(magic: Boolean = true, cache: Cache = packed) {
        val game = TestGame()
        private val events = game.get(EventBus::class.java)
        private val mapClock = MapClock(cycle = 1236)
        private val registry =
            PlayerRegistry(PlayerList(), CollisionFlagMap(), ZonePlayerActivityBitSet(), events)
        private val zones = HashMap<Player, ZoneKey>()

        val clock: Int
            get() = mapClock.cycle

        init {
            val bonus = if (magic) MAGIC_ATTACK else STAB_ATTACK
            val armor =
                TestGame.objTypes[InvObj(TestGame.PLATEBODY, 1)].copy(
                    paramMap = ParamMap(mapOf(bonus to 30))
                )
            val types = ObjTypeList(mutableMapOf(armor.id to armor))
            val script = OrbitingPlatesScript(cache, mapClock, types, registry)
            val context = ScriptContext(events, CheatCommandMap(), EngineQueueCache())
            with(script) { context.startup() }
            move(game.player, game.player.coords)
        }

        fun wear(wearpos: Wearpos, vararg plates: Fortification) {
            game.player.worn[wearpos.slot] = fortified(*plates)
        }

        fun logIn() {
            events.publish(SessionStateEvent.Login(game.player))
        }

        fun attack() {
            val mark = Hitmark.fromNpcSource(self = 1, source = 1, null, 3, delay = 0, slotId = 1)
            val hit = Hit(HitType.Ranged, mark, sourceUid = 1, righthandObj = null, null)
            events.publish(PlayerAttackedEvent(game.player, hit))
        }

        fun move(player: Player, coords: CoordGrid) {
            val zone = ZoneKey.from(coords)
            registry.change(player, from = zones[player] ?: ZoneKey.NULL, to = zone)
            zones[player] = zone
            player.coords = coords
        }

        /** Moves the player and returns everything that was sent during that tick. */
        fun step(tiles: Int): List<Sent> {
            move(game.player, game.player.coords.translate(tiles, 0))
            return tick()
        }

        /** Returns everything that was sent during this number of ticks. */
        fun tick(count: Int = 1): List<Sent> =
            (1..count).flatMap {
                mapClock.tick()
                events.publish(GameLifecycle.LateCycle)
                val sent = game.player.pendingSpotanims.map(::EntitySpotanim)
                game.player.pendingSpotanims.clear()
                assertTrue(sent.all { it.slot <= 1 || it.height == 0 && it.delay == 0 })
                sent.map { Sent(it.id, it.slot) }
            }
    }

    private companion object {
        private const val STAB_ATTACK = 0
        private const val MAGIC_ATTACK = 3

        private const val IRON = 0
        private const val RUNITE = 4
        private const val ENCHANTED_RUNITE = 9
        private const val BLIGHTED_RUNITE = 14

        private val npc = NpcTypeBuilder("test_npc").apply { name = "Test" }.build(1)

        private lateinit var packed: Cache

        private fun fortified(vararg plates: Fortification): InvObj =
            FortifiedArmor.withFortifications(InvObj(TestGame.PLATEBODY, 1), plates.toList())

        @JvmStatic
        @BeforeAll
        fun packCache(@TempDir directory: Path) {
            val path = directory.resolve("js5").createDirectory()
            DiskStore.create(path).use { it.create(Store.ARCHIVESET) }
            Cache.open(path).use(FortifiedOrbitPacker::encodeAll)
            packed = Cache.open(path)
        }

        @JvmStatic
        @AfterAll
        fun closeCache() {
            packed.close()
        }
    }
}
