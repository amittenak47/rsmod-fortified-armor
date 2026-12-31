@file:OptIn(InternalApi::class, UncheckedType::class)

package org.rsmod.content.skills.smithing

import com.google.inject.Injector
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.incoming.buttons.IfButtonT
import net.rsprot.protocol.game.incoming.locs.OpLocT
import net.rsprot.protocol.game.incoming.resumed.ResumePauseButton
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import net.rsprot.protocol.message.IncomingGameMessage
import net.rsprot.protocol.util.CombinedId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.annotations.InternalApi
import org.rsmod.api.config.refs.content
import org.rsmod.api.config.refs.stats
import org.rsmod.api.game.process.GameCycle
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.net.rsprot.handlers.If3ButtonHandler
import org.rsmod.api.net.rsprot.handlers.IfButtonTHandler
import org.rsmod.api.net.rsprot.handlers.MessageHandler
import org.rsmod.api.net.rsprot.handlers.OpLocTHandler
import org.rsmod.api.net.rsprot.handlers.ResumePauseButtonHandler
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.npc.opPlayer2
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.bonus.WornBonuses
import org.rsmod.api.realm.Realm
import org.rsmod.api.realm.RealmConfig
import org.rsmod.api.registry.loc.LocRegistry
import org.rsmod.api.registry.npc.NpcRegistry
import org.rsmod.api.registry.npc.isSuccess
import org.rsmod.api.testing.capture.CaptureClient
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.player.SessionStateEvent
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.inv.InvObj
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.type.comp.ComponentTypeList
import org.rsmod.game.type.content.ContentGroupType
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.stat.StatType
import org.rsmod.game.type.util.UncheckedType
import org.rsmod.map.CoordGrid
import org.rsmod.map.zone.ZoneKey
import org.rsmod.routefinder.collision.CollisionFlagMap
import org.rsmod.routefinder.flag.CollisionFlag
import org.rsmod.server.app.GameServer

/**
 * Starts the whole server with the real game cache and all of its scripts, only without opening the
 * network port. A player is logged in and sends the same messages as the game client does. The
 * tests share that server, so they have to run one after another.
 */
@Execution(ExecutionMode.SAME_THREAD)
class PlatesInRealGameTest {
    @Test
    fun `28 bars become a plate on worn armor, at a real furnace and anvil`() {
        val player = logIn()
        repeat(28) { player.inv[it] = InvObj(obj("runite_bar"), 1) }

        player.standNextTo(content.furnace, LUMBRIDGE)
        player.useOnLoc(content.furnace, slot = 0)
        player.pickInMenu(count = 28)
        tick(28 * 3 + 2)
        assertEquals(listOf("runite_shards" to 140), player.held())

        player.clickHeld(IfButtonOp.Op2, slot = 0)
        tick()
        assertEquals(listOf("runite_armor_plate" to 1), player.held())

        player.standNextTo(content.anvil, VARROCK)
        player.useOnLoc(content.anvil, slot = 0)
        player.pickInMenu(count = 1)
        tick(6)
        assertEquals(listOf("runite_fortified_plate" to 1), player.held())

        player.worn[Wearpos.Torso.slot] = InvObj(obj("rune_platebody"), 1)
        val before = bonuses(player)
        player.useOnWorn(slot = 0, "wornitems:slot4")
        tick()
        assertNull(player.inv[0])
        assertEquals(listOf(Fortification.Runite), player.plates(Wearpos.Torso))
        assertEquals("+2.5", player.shownNumbers().last())
        val after = bonuses(player)
        assertEquals(before.defStab + 3, after.defStab)
        assertEquals(before.defMagic + 3, after.defMagic)
        assertEquals(before.meleeStr, after.meleeStr)
    }

    @Test
    fun `every metal can be enchanted with the studs of its gem and the real spell`() {
        val spells =
            listOf(
                Triple("iron", "sapphire", listOf("waterrune" to 2)),
                Triple("steel", "emerald", listOf("airrune" to 4)),
                Triple("mithril", "ruby", listOf("firerune" to 6)),
                Triple("adamantite", "diamond", listOf("earthrune" to 12)),
                Triple("runite", "dragonstone", listOf("earthrune" to 18, "waterrune" to 18)),
            )
        spells.forEachIndexed { index, (metal, gem, runes) ->
            val player = logIn()
            player.inv[0] = InvObj(obj("chisel"), 1)
            player.inv[1] = InvObj(obj(gem), 1)
            player.useOnHeld(slot = 0, target = 1)
            tick()
            player.pickInMenu(count = 1)
            tick(4)
            assertEquals(listOf("chisel" to 1, "${gem}_studs" to 4), player.held())

            player.inv[2] = InvObj(obj("${metal}_fortified_plate"), 1)
            val cost = runes + ("cosmicrune" to 2)
            cost.forEachIndexed { slot, (rune, count) ->
                player.inv[3 + slot] = InvObj(obj(rune), count)
            }
            player.castOnHeld("magic_spellbook:enchant_${index + 1}", slot = 2)
            tick()
            val expected = listOf("chisel" to 1, "${metal}_enchanted_fortified_plate" to 1)
            assertEquals(expected, player.held()) { "Messages: ${player.messages()}" }
        }
    }

    @Test
    fun `a real monster breaks the plates off, but not the armor`() {
        val player = logIn()
        val plates = List(3) { Fortification.EnchantedRunite }
        val armor = InvObj(obj("rune_platebody"), 1)
        player.worn[Wearpos.Torso.slot] = FortifiedArmor.withFortifications(armor, plates)

        val goblinType = get<NpcTypeList>().values.first { it.name == "Goblin" && it.vislevel == 2 }
        val goblin = Npc(goblinType, player.coords.translateX(1))
        assertTrue(get<NpcRegistry>().add(goblin).isSuccess())

        var ticks = 0
        val left = mutableListOf(3)
        while (left.last() > 0 && ticks < 600) {
            goblin.opPlayer2(player, get<AiPlayerInteractions>())
            // The player fights back, so the goblin has to be kept alive as well.
            goblin.hitpoints = goblinType.hitpoints
            player.statMap.setCurrentLevel(stats.hitpoints, 99)
            tick()
            ticks++
            val count = player.plates(Wearpos.Torso).size
            if (count != left.last()) {
                left += count
            }
        }
        println("Three plates lasted $ticks ticks against one goblin.")
        assertEquals(listOf(3, 2, 1, 0), left)
        assertEquals(armor, player.worn[Wearpos.Torso.slot])
        assertTrue(player.messages().any { "shatters" in it })
        assertEquals("", player.shownNumbers().last())
    }

    @Test
    fun `real unique armor can be fortified and real defenders can not`() {
        val armor =
            listOf(
                Triple("Serpentine helm", Wearpos.Hat, "wornitems:slot0"),
                Triple("Bandos chestplate", Wearpos.Torso, "wornitems:slot4"),
                Triple("Bandos tassets", Wearpos.Legs, "wornitems:slot7"),
                Triple("Barrows gloves", Wearpos.Hands, "wornitems:slot9"),
                Triple("Dragon boots", Wearpos.Feet, "wornitems:slot10"),
                Triple("Dragonfire shield", Wearpos.LeftHand, "wornitems:slot5"),
            )
        for ((name, wearpos, component) in armor) {
            val player = logIn()
            player.inv[0] = InvObj(obj("iron_fortified_plate"), 1)
            player.worn[wearpos.slot] = InvObj(named(name, wearpos), 1)
            player.useOnWorn(slot = 0, component)
            tick()
            assertEquals(listOf(Fortification.Iron), player.plates(wearpos)) { name }
        }

        val shields = get<ObjTypeList>().values.filter { it.wearpos1 == Wearpos.LeftHand.slot }
        val defenders = shields.filter { it.name.endsWith("defender", ignoreCase = true) }
        assertTrue(defenders.size >= 8)
        val allowed = defenders.filterNot(FortifiedArmor::isDefender).map { it.name to it.id }
        assertEquals(emptyList<Pair<String, Int>>(), allowed)
    }

    @Test
    fun `everything that smelts or is an anvil works, and nothing else does`() {
        val locs = get<LocTypeList>().values
        val furnaces = locs.filter { it.isContentType(content.furnace) }
        val anvils = locs.filter { it.isContentType(content.anvil) }
        val smelts = locs.filter { "Smelt" in it.op }
        val smiths = locs.filter { "Smith" in it.op && it.name.contains("anvil", true) }
        assertEquals(emptyList<String>(), (smelts - furnaces.toSet()).map { it.internalName })
        assertEquals(emptyList<String>(), (smiths - anvils.toSet()).map { it.internalName })

        val furnaceName = Regex("furnace|forge", RegexOption.IGNORE_CASE)
        val wrong =
            furnaces.filterNot { furnaceName in it.name } +
                anvils.filterNot { it.name.contains("anvil", true) }
        assertEquals(emptyList<String>(), wrong.map { "${it.internalName}: ${it.name}" })
    }

    private fun logIn(): Player {
        val players = get<PlayerList>()
        val events = get<EventBus>()
        val player = Player()
        val slot = checkNotNull(players.nextFreeSlot())
        player.coords = LUMBRIDGE
        player.slotId = slot
        player.client = CaptureClient()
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
        events.publish(SessionStateEvent.Login(player))
        events.publish(SessionStateEvent.EngineLogin(player))
        for (stat in listOf<StatType>(stats.hitpoints, stats.magic, stats.defence)) {
            player.statMap.setBaseLevel(stat, 99)
            player.statMap.setCurrentLevel(stat, 99)
        }
        player.inv.indices.forEach { player.inv[it] = null }
        player.worn.indices.forEach { player.worn[it] = null }
        tick()
        return player
    }

    private fun Player.useOnWorn(slot: Int, component: String) =
        click(INVENTORY, slot, checkNotNull(inv[slot]).id, component, -1, -1)

    private fun Player.useOnHeld(slot: Int, target: Int) {
        val selected = checkNotNull(inv[slot]).id
        click(INVENTORY, slot, selected, INVENTORY, target, checkNotNull(inv[target]).id)
    }

    private fun Player.castOnHeld(spell: String, slot: Int) =
        click(spell, -1, -1, INVENTORY, slot, checkNotNull(inv[slot]).id)

    private fun Player.click(
        selected: String,
        selectedSub: Int,
        selectedObj: Int,
        target: String,
        targetSub: Int,
        targetObj: Int,
    ) {
        val from = component(selected)
        val into = component(target)
        send(
            get<IfButtonTHandler>(),
            IfButtonT(from, selectedSub, selectedObj, into, targetSub, targetObj),
        )
    }

    private fun Player.clickHeld(op: IfButtonOp, slot: Int) {
        val obj = checkNotNull(inv[slot]).id
        send(get<If3ButtonHandler>(), If3Button(component(INVENTORY), slot, obj, op.slot))
    }

    private fun Player.pickInMenu(count: Int) {
        val button = ResumePauseButton(component("skillmulti:a"), count)
        send(get<ResumePauseButtonHandler>(), button)
    }

    /** Uses an obj on the closest loc of [group], walks to it, and waits for the menu. */
    private fun Player.useOnLoc(group: ContentGroupType, slot: Int) {
        val loc = closest(group, coords)
        val obj = checkNotNull(inv[slot]).id
        val message =
            OpLocT(loc.id, loc.coords.x, loc.coords.z, false, component(INVENTORY), slot, obj)
        send(get<OpLocTHandler>(), message)
        tick(15)
    }

    private fun Player.standNextTo(group: ContentGroupType, near: CoordGrid) {
        val collision = get<CollisionFlagMap>()
        val loc = closest(group, near)
        val free =
            (-3..3)
                .flatMap { x -> (-3..3).map { z -> loc.coords.translate(x, z) } }
                .filter { collision[it.x, it.z, it.level] and CollisionFlag.ROOF.inv() == 0 }
        PathingEntityCommon.telejump(this, collision, free.first())
        tick()
    }

    private fun closest(group: ContentGroupType, near: CoordGrid): LocInfo {
        val registry = get<LocRegistry>()
        val types = get<LocTypeList>()
        return (-8..8)
            .flatMap { x -> (-8..8).map { z -> near.translate(x * 8, z * 8) } }
            .flatMap { registry.findAll(ZoneKey.from(it)) }
            .filter { types[it.id]?.isContentType(group) == true }
            .minBy { it.coords.chebyshevDistance(near) }
    }

    private fun <T : IncomingGameMessage> Player.send(handler: MessageHandler<T>, message: T) =
        handler.handle(this, message)

    private fun Player.plates(wearpos: Wearpos): List<Fortification> =
        FortifiedArmor.fortifications(worn[wearpos.slot], wearpos)

    private fun Player.held(): List<Pair<String, Int>> =
        inv.filterNotNull().map { get<ObjTypeList>()[it].internalNameValue to it.count }

    private fun Player.messages(): List<String> =
        (client as CaptureClient).filterIsInstance<MessageGame>().map { it.message }

    private fun Player.shownNumbers(): List<String> =
        (client as CaptureClient)
            .filterIsInstance<RunClientScript>()
            .filter { it.id == WORN_TEXT }
            .map { it.values[2] as String }

    private fun bonuses(player: Player) = get<WornBonuses>().calculate(player)

    private fun obj(name: String): Int =
        get<ObjTypeList>().values.first { it.internalName == name }.id

    private fun named(name: String, wearpos: Wearpos): Int =
        get<ObjTypeList>().values.first { it.name == name && it.wearpos1 == wearpos.slot }.id

    private fun component(name: String): CombinedId =
        CombinedId(get<ComponentTypeList>().values.first { it.internalName == name }.packed)

    private companion object {
        private const val INVENTORY = "inventory:items"
        private const val WORN_TEXT = 20_000

        private val LUMBRIDGE = CoordGrid(3222, 3218, 0)
        private val VARROCK = CoordGrid(3188, 3425, 0)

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
