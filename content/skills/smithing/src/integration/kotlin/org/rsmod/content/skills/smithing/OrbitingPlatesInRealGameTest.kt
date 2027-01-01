@file:OptIn(InternalApi::class, UncheckedType::class)

package org.rsmod.content.skills.smithing

import com.google.inject.Injector
import com.google.inject.Key
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.openrs2.cache.Cache
import org.rsmod.annotations.InternalApi
import org.rsmod.annotations.Js5Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.Js5Configs
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.api.cache.types.seq.SeqTypeDecoder
import org.rsmod.api.cache.types.spot.SpotanimTypeDecoder
import org.rsmod.api.game.process.GameCycle
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.worn.WornUnequipOp
import org.rsmod.api.realm.Realm
import org.rsmod.api.realm.RealmConfig
import org.rsmod.api.testing.capture.CaptureClient
import org.rsmod.events.EventBus
import org.rsmod.game.MapClock
import org.rsmod.game.client.ClientCycle
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.player.SessionStateEvent
import org.rsmod.game.inv.InvObj
import org.rsmod.game.spot.EntitySpotanim
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedOrbit.Pace
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.UncheckedType
import org.rsmod.map.CoordGrid
import org.rsmod.server.app.GameServer

/**
 * Starts the whole server with the real game cache and all of its scripts, and looks at which spot
 * animations it has for the clients when it is about to send them.
 */
@Execution(ExecutionMode.SAME_THREAD)
class OrbitingPlatesInRealGameTest {
    @Test
    fun `the cache for the client has everything that the plates need`() {
        val cache = injector.getInstance(Key.get(Cache::class.java, Js5Cache::class.java))
        val spotanims = SpotanimTypeDecoder.decodeAll(cache)
        val seqs = SeqTypeDecoder.decodeAll(cache)
        for (id in FortifiedOrbit.spotanims) {
            val spotanim = spotanims.getValue(id)
            assertTrue(spotanim.model in FortifiedOrbit.models)
            assertTrue(cache.exists(Js5Archives.MODELS, spotanim.model))
            val seq = seqs.getValue(spotanim.anim)
            assertTrue(spotanim.anim in FortifiedOrbit.seqs)
            val ticks = seq.totalDelay / FortifiedOrbit.TICK_FRAMES - FortifiedOrbit.SPARE_TICKS
            assertTrue(ticks in Pace.entries.map(FortifiedOrbit::resendDelay))
        }
        for (wearpos in FortifiedOrbit.wearpos) {
            for (pace in Pace.entries) {
                val group = FortifiedOrbit.frameGroup(wearpos, pace)
                val files = cache.list(Js5Archives.ANIMS, group).asSequence().map { it.id }.toList()
                assertEquals((0 until FortifiedOrbit.frames(pace)).toList(), files)
            }
        }
        assertTrue(cache.exists(Js5Archives.BASES, FortifiedOrbit.BASE))

        // The models must not have been used for the plates on other armor as well.
        val worn =
            ObjTypeDecoder.decodeAll(cache).values.flatMap {
                listOf(it.manwear, it.manwear2, it.manwear3) +
                    listOf(it.womanwear, it.womanwear2, it.womanwear3)
            }
        assertTrue(worn.none { it in FortifiedOrbit.models })
    }

    @Test
    fun `the game itself does not use any of the ids`() {
        Cache.open(Path.of(".data", "cache", "vanilla")).use { cache ->
            fun ids(archive: Int): Set<Int> = cache.list(archive).asSequence().map { it.id }.toSet()
            fun configs(group: Int): Set<Int> =
                cache.list(Js5Archives.CONFIG, group).asSequence().map { it.id }.toSet()
            assertTrue(FortifiedOrbit.models.none(ids(Js5Archives.MODELS)::contains))
            assertTrue(FortifiedOrbit.frameGroups.none(ids(Js5Archives.ANIMS)::contains))
            assertFalse(FortifiedOrbit.BASE in ids(Js5Archives.BASES))
            assertTrue(FortifiedOrbit.seqs.none(configs(Js5Configs.SEQ)::contains))
            assertTrue(FortifiedOrbit.spotanims.none(configs(Js5Configs.SPOTANIM)::contains))
        }
    }

    @Test
    fun `plates on real mystic armor are sent once per loop until it is taken off`() {
        val worn =
            mapOf(
                Wearpos.Hat to "Mystic hat",
                Wearpos.Torso to "Mystic robe top",
                Wearpos.Legs to "Mystic robe bottom",
                Wearpos.Hands to "Mystic gloves",
                Wearpos.Feet to "Mystic boots",
            )
        val plates = listOf(Fortification.BlightedMithril, Fortification.Runite)
        val (player, sent) =
            logIn(worn.mapValues { (wearpos, name) -> real(name, wearpos) }, plates)
        tick(2 * FortifiedOrbit.LOOP_TICKS + 5)

        // Blighted plates look the same everywhere, also here in Lumbridge.
        for (wearpos in worn.keys) {
            val ring = sent.filter { it.slot == FortifiedOrbit.slot(wearpos) }
            for (spotanim in ring) {
                val tick = spotanim.clock % FortifiedOrbit.LOOP_TICKS
                val id =
                    FortifiedOrbit.spotanim(wearpos, plates.size, BLIGHTED_MITHRIL, Pace.Calm, tick)
                assertEquals(id, spotanim.id)
            }
            val clocks = ring.map(Sent::clock)
            // The second time is for the players who see this one log in.
            val waits = clocks.zipWithNext { a, b -> b - a }.drop(1)
            assertEquals(List(2) { FortifiedOrbit.LOOP_TICKS }, waits) { "Clocks: $clocks" }
        }

        sent.clear()
        val torso = Wearpos.Torso.slot
        get<WornUnequipOp>().unequip(player, torso, player.worn, player.inv)
        tick()
        val cleared = sent.single { it.id == FortifiedOrbit.NO_SPOTANIM }
        assertEquals(FortifiedOrbit.slot(Wearpos.Torso), cleared.slot)
        sent.clear()
        tick(FortifiedOrbit.LOOP_TICKS)
        assertEquals(worn.size - 1, sent.size)
        logOut(player)
    }

    @Test
    fun `plates on real melee and ranged armor do not orbit the player`() {
        val worn =
            mapOf(
                Wearpos.Hat to real("Rune full helm", Wearpos.Hat),
                Wearpos.Torso to real("Black d'hide body", Wearpos.Torso),
            )
        val (player, sent) = logIn(worn, listOf(Fortification.Runite))
        tick(15)
        assertEquals(emptyList<Sent>(), sent.filter { it.slot != 0 })
        logOut(player)
    }

    @Test
    fun `the robes that mages wear in the game are all seen as magic armor`() {
        val types = get<ObjTypeList>()
        val robes =
            listOf(
                "Mystic hat" to Wearpos.Hat,
                "Mystic robe top" to Wearpos.Torso,
                "Mystic robe bottom" to Wearpos.Legs,
                "Ahrim's robetop" to Wearpos.Torso,
                "Ancestral robe top" to Wearpos.Torso,
                "Infinity boots" to Wearpos.Feet,
                "Mage's book" to Wearpos.LeftHand,
            )
        for ((name, wearpos) in robes) {
            val type = types.getValue(real(name, wearpos))
            assertEquals(ArmorStyle.Magic, ArmorStyle.of(type)) { name }
        }
    }

    private data class Sent(val id: Int, val slot: Int, val clock: Int)

    /** The server asks this what to send at the end of every tick, like for a real connection. */
    private class RecordingCycle(private val sent: MutableList<Sent>) : ClientCycle {
        override fun update(player: Player) {
            for (packed in player.pendingSpotanims.longIterator()) {
                val spotanim = EntitySpotanim(packed)
                sent += Sent(spotanim.id, spotanim.slot, get<MapClock>().cycle)
            }
        }

        override fun flush(player: Player) {}

        override fun release() {}
    }

    private fun logIn(
        worn: Map<Wearpos, Int>,
        plates: List<Fortification>,
    ): Pair<Player, MutableList<Sent>> {
        val players = get<PlayerList>()
        val events = get<EventBus>()
        val sent = mutableListOf<Sent>()
        val player = Player()
        val slot = checkNotNull(players.nextFreeSlot())
        player.coords = LUMBRIDGE
        player.slotId = slot
        player.client = CaptureClient()
        player.clientCycle = RecordingCycle(sent)
        player.uuid = slot.toLong()
        player.accountId = slot
        player.characterId = slot
        player.accountHash = slot.toLong()
        player.userId = slot.toLong()
        player.observerUUID = slot.toLong()
        player.displayName = "Tester $slot"
        player.assignUid()
        players[slot] = player
        events.publish(SessionStateEvent.Initialize(player))
        for ((wearpos, obj) in worn) {
            player.worn[wearpos.slot] = FortifiedArmor.withFortifications(InvObj(obj, 1), plates)
        }
        events.publish(SessionStateEvent.Login(player))
        events.publish(SessionStateEvent.EngineLogin(player))
        return player to sent
    }

    private fun logOut(player: Player) {
        get<PlayerList>().remove(player.slotId)
        get<EventBus>().publish(SessionStateEvent.Delete(player))
    }

    private fun real(name: String, wearpos: Wearpos): Int =
        get<ObjTypeList>().values.first { it.name == name && it.wearpos1 == wearpos.slot }.id

    private companion object {
        private const val BLIGHTED_MITHRIL = 12

        private val LUMBRIDGE = CoordGrid(3222, 3218, 0)

        private lateinit var injector: Injector

        private inline fun <reified T : Any> get(): T = injector.getInstance(T::class.java)

        private fun tick(count: Int = 1) = repeat(count) { get<GameCycle>().tick() }

        @JvmStatic
        @BeforeAll
        fun startServer() {
            val server = GameServer(skipTypeVerificationOverride = false)
            injector = server.createInjector()
            server.prepareGame(injector)
            get<Realm>()
                .updateConfig(
                    RealmConfig(
                        id = 1,
                        loginMessage = null,
                        loginBroadcast = null,
                        baseXpRate = 1.0,
                        globalXpRate = 1.0,
                        spawnCoord = LUMBRIDGE,
                        respawnCoord = LUMBRIDGE,
                        devMode = false,
                        requireRegistration = false,
                        ignorePasswords = true,
                        autoAssignDisplayNames = true,
                    )
                )
            get<EventBus>().publish(GameLifecycle.Startup)
        }
    }
}
