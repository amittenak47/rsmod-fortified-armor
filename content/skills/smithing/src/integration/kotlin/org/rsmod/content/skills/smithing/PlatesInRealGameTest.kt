@file:OptIn(InternalApi::class, UncheckedType::class)

package org.rsmod.content.skills.smithing

import com.google.inject.Injector
import com.google.inject.Key
import com.google.inject.TypeLiteral
import io.netty.buffer.ByteBufUtil
import java.nio.ByteBuffer
import net.rsprot.protocol.api.NetworkService
import net.rsprot.protocol.common.game.outgoing.inv.InventoryObject
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.incoming.buttons.IfButtonD
import net.rsprot.protocol.game.incoming.buttons.IfButtonT
import net.rsprot.protocol.game.incoming.locs.OpLocT
import net.rsprot.protocol.game.incoming.objs.OpObj
import net.rsprot.protocol.game.incoming.players.OpPlayer
import net.rsprot.protocol.game.incoming.players.OpPlayerT
import net.rsprot.protocol.game.incoming.resumed.ResumePauseButton
import net.rsprot.protocol.game.outgoing.interfaces.IfSetText
import net.rsprot.protocol.game.outgoing.inv.UpdateInvFull
import net.rsprot.protocol.game.outgoing.inv.UpdateInvPartial
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import net.rsprot.protocol.game.outgoing.varp.VarpSmall
import net.rsprot.protocol.message.IncomingGameMessage
import net.rsprot.protocol.util.CombinedId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.openrs2.cache.Cache
import org.rsmod.annotations.InternalApi
import org.rsmod.annotations.Js5Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.api.combat.commons.magic.Spellbook
import org.rsmod.api.combat.commons.styles.MeleeAttackStyle.Aggressive
import org.rsmod.api.combat.commons.styles.RangedAttackStyle.Rapid
import org.rsmod.api.combat.commons.types.MeleeAttackType.Slash
import org.rsmod.api.combat.commons.types.RangedAttackType.Standard
import org.rsmod.api.combat.formulas.AccuracyFormulae
import org.rsmod.api.combat.formulas.MaxHitFormulae
import org.rsmod.api.config.refs.content
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.config.refs.varps
import org.rsmod.api.game.process.GameCycle
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.net.rsprot.handlers.If3ButtonHandler
import org.rsmod.api.net.rsprot.handlers.IfButtonDHandler
import org.rsmod.api.net.rsprot.handlers.IfButtonTHandler
import org.rsmod.api.net.rsprot.handlers.MessageHandler
import org.rsmod.api.net.rsprot.handlers.OpLocTHandler
import org.rsmod.api.net.rsprot.handlers.OpObjHandler
import org.rsmod.api.net.rsprot.handlers.OpPlayerHandler
import org.rsmod.api.net.rsprot.handlers.OpPlayerTHandler
import org.rsmod.api.net.rsprot.handlers.ResumePauseButtonHandler
import org.rsmod.api.net.rsprot.provider.SimpleXteaProvider
import org.rsmod.api.npc.interact.AiPlayerInteractions
import org.rsmod.api.npc.opPlayer2
import org.rsmod.api.obj.charges.ObjChargeManager
import org.rsmod.api.obj.charges.ObjChargeManager.Companion.isFailure
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.bonus.WornBonuses
import org.rsmod.api.player.events.PlayerAttackedEvent
import org.rsmod.api.player.output.UpdateInventory
import org.rsmod.api.realm.Realm
import org.rsmod.api.realm.RealmConfig
import org.rsmod.api.registry.loc.LocRegistry
import org.rsmod.api.registry.npc.NpcRegistry
import org.rsmod.api.registry.npc.isSuccess
import org.rsmod.api.repo.obj.ObjRepository
import org.rsmod.api.testing.capture.CaptureClient
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornModelDecoder
import org.rsmod.api.type.updater.fortified.WornModelEncoder
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Npc
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.entity.player.SessionStateEvent
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.type.comp.ComponentTypeList
import org.rsmod.game.type.content.ContentGroupType
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.FortifiedTextures.Fabric
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType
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
    fun `three bars become a plate on worn armor, all at a real anvil`() {
        val player = logIn()
        repeat(3) { player.inv[it] = InvObj(obj("runite_bar"), 1) }
        player.inv[3] = InvObj(obj("hammer"), 1)
        val xp = player.statMap.getXP(stats.smithing)
        player.standNextTo(content.anvil, VARROCK)

        player.useOnLoc(content.anvil, slot = 0)
        player.pickInMenu(count = 2)
        tick(2 * 3 + 2)
        player.useOnLoc(content.anvil, slot = 2)
        player.pickInMenu(count = 1, option = 'b')
        tick(6)
        val made = setOf("runite_shards" to 10, "runite_armor_plate" to 1, "hammer" to 1)
        assertEquals(made, player.held().toSet()) { "Messages: ${player.messages()}" }

        val plate = player.inv.indices.first { player.inv[it]?.id == obj("runite_armor_plate") }
        player.useOnLoc(content.anvil, plate)
        player.pickInMenu(count = 1)
        tick(6)
        assertEquals(setOf("runite_fortified_plate" to 1, "hammer" to 1), player.held().toSet())
        assertEquals(3 * 75, player.statMap.getXP(stats.smithing) - xp)

        val finished = obj("runite_fortified_plate")
        val slot = player.inv.indices.first { player.inv[it]?.id == finished }
        player.worn[Wearpos.Torso.slot] = InvObj(obj("rune_platebody"), 1)
        val before = bonuses(player)
        player.useOnWorn(slot, "wornitems:slot4")
        tick()
        assertNull(player.inv[slot])
        assertEquals(listOf(Fortification.Runite), player.plates(Wearpos.Torso))
        assertEquals("+3", player.shownNumbers().last())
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
    fun `metal fabric is sewn, enchanted and worn on real dragonhide, and tears off`() {
        val player = logIn()
        val held = listOf("needle" to 1, "thread" to 3, "runite_shards" to 30)
        val runes = listOf("dragonstone_studs" to 4, "earthrune" to 18, "waterrune" to 18)
        (held + runes + ("cosmicrune" to 2)).forEachIndexed { slot, (name, count) ->
            player.inv[slot] = InvObj(obj(name), count)
        }
        repeat(9) { player.inv[10 + it] = InvObj(obj("dragon_leather_black"), 1) }

        player.useOnHeld(slot = 2, target = 10)
        tick()
        player.pickInMenu(count = 3)
        tick(3 * 4 + 2)
        val fabric = obj("runite_fabric_black")
        val made = player.inv.indices.filter { player.inv[it]?.id == fabric }
        assertEquals(3, made.size) { "Messages: ${player.messages()}" }
        assertEquals(1, player.inv[0]?.count)
        assertFalse(player.held().any { it.first in listOf("thread", "runite_shards") })
        assertFalse(player.held().any { it.first == "dragon_leather_black" })

        player.castOnHeld("magic_spellbook:enchant_5", slot = made.last())
        tick()
        assertEquals("runite_enchanted_fabric_black", player.held().last().first)

        val body = named("Black d'hide body", Wearpos.Torso)
        player.worn[Wearpos.Torso.slot] = InvObj(body, 1)
        val before = bonuses(player)
        for (slot in made) {
            player.useOnWorn(slot, "wornitems:slot4")
            tick(2)
        }
        val kinds =
            listOf(
                Fortification.RuniteFabric,
                Fortification.RuniteFabric,
                Fortification.EnchantedRuniteFabric,
            )
        assertEquals(kinds, player.plates(Wearpos.Torso)) { "Messages: ${player.messages()}" }
        val after = bonuses(player)
        assertEquals(before.defStab + 9, after.defStab)
        assertEquals(before.meleeStr + 4, after.meleeStr)
        assertEquals("+9", player.shownNumbers().last())

        // The client is sent the copy that is fortified with three pieces of fabric.
        val solid = fortified(body, List(3) { Fortification.Runite })
        val woven = sentId(player, player.worn, Wearpos.Torso.slot)
        assertEquals(FortifiedObjs.clientId(solid) + FortifiedObjs.MAX_PLATES, woven)

        val goblinType = get<NpcTypeList>().values.first { it.name == "Goblin" && it.vislevel == 2 }
        val goblin = Npc(goblinType, player.coords.translateX(1))
        assertTrue(get<NpcRegistry>().add(goblin).isSuccess())
        var ticks = 0
        while (player.plates(Wearpos.Torso).isNotEmpty() && ticks < 600) {
            goblin.opPlayer2(player, get<AiPlayerInteractions>())
            goblin.hitpoints = goblinType.hitpoints
            player.statMap.setCurrentLevel(stats.hitpoints, 99)
            tick()
            ticks++
        }
        assertEquals(InvObj(body, 1), player.worn[Wearpos.Torso.slot])
        val name = "Black d'hide body"
        val left = "layers of fabric left."
        val torn = player.messages().filter { "tears off" in it || "shrapnel" in it }
        assertEquals(
            listOf(
                "A layer of fabric on your $name (f) tears off! It has 2 of 3 $left",
                "A layer of fabric on your $name (f) tears off! It has 1 of 3 $left",
                "The last layer of fabric on your $name bursts into shrapnel!",
            ),
            torn,
        )
    }

    @Test
    fun `a real mystic robe is cut up with shears and sewn into fabric for magic armor`() {
        val player = logIn()
        player.inv[0] = InvObj(obj("shears"), 1)
        player.inv[1] = InvObj(obj("mystic_robe_top_dusk"), 1)
        // The inventory is full, and the robe makes the room for its own fabric.
        (2 until player.inv.size).forEach { player.inv[it] = InvObj(obj("iron_bar"), 1) }
        player.useOnHeld(slot = 0, target = 1)
        tick()
        player.answerDestroy(yes = false)
        tick()
        assertEquals(obj("mystic_robe_top_dusk"), player.inv[1]?.id)

        player.useOnHeld(slot = 0, target = 1)
        tick()
        player.answerDestroy(yes = true)
        tick()
        assertEquals(InvObj(obj("mystic_fabric"), 12), player.inv[1]) { "${player.messages()}" }

        player.inv[2] = InvObj(obj("needle"), 1)
        player.inv[3] = InvObj(obj("thread"), 1)
        player.inv[4] = InvObj(obj("iron_shards"), 5)
        player.useOnHeld(slot = 2, target = 1)
        tick()
        player.pickInMenu(count = 1)
        tick(6)
        val made = obj("iron_blighted_fabric_mystic")
        val slot = player.inv.indices.first { player.inv[it]?.id == made }
        assertEquals(10, player.inv[1]?.count)

        val robe = named("Mystic robe bottom", Wearpos.Legs)
        player.worn[Wearpos.Legs.slot] = InvObj(robe, 1)
        player.useOnWorn(slot, "wornitems:slot7")
        tick()
        assertEquals(listOf(Fortification.BlightedIronFabric), player.plates(Wearpos.Legs))
    }

    @Test
    fun `every piece of armor in the game takes the right kind of fabric`() {
        val types = get<ObjTypeList>()
        val leathers = listOf("green", "blue", "red", "black")
        val mystic = listOf("mystic")
        val player = logIn()
        val taken =
            FortifiedObjs.armor(types.values).associateWith { type ->
                (leathers + mystic).filter { player.takesFabric(type, it) }
            }
        for ((type, materials) in taken) {
            val colour = leathers.firstOrNull { type.name.startsWith("$it d'hide ", true) }
            val expected =
                when (ArmorStyle.of(type)) {
                    ArmorStyle.Melee -> emptyList()
                    ArmorStyle.Ranged -> if (colour == null) leathers else listOf(colour)
                    ArmorStyle.Magic -> mystic
                }
            // Spiky vambraces are made from dragonhide, but do not have that in their name.
            if (!type.name.contains("spiky", ignoreCase = true)) {
                assertEquals(expected, materials) { type.name }
            }
        }

        for (colour in leathers) {
            for (piece in
                listOf("d'hide body", "d'hide chaps", "d'hide shield", "spiky vambraces")) {
                val name = "$colour $piece"
                val materials = taken.entries.first { it.key.name.equals(name, true) }.value
                assertEquals(listOf(colour), materials) { name }
            }
        }
        for (piece in listOf("hat", "robe_top", "robe_bottom", "gloves", "boots")) {
            for (colour in listOf("", "_dark", "_light", "_dusk")) {
                assertEquals(mystic, taken[types.getValue(obj("mystic_$piece$colour"))])
            }
        }
        val counts = taken.values.groupingBy { it }.eachCount()
        println("Number of pieces that take each fabric: $counts")
    }

    /** Puts on a piece of armor and uses fabric on it, like in the game. */
    private fun Player.takesFabric(type: UnpackedObjType, material: String): Boolean {
        val wearpos = checkNotNull(Wearpos[type.wearpos1])
        inv[0] = InvObj(obj("iron_fabric_$material"), 1)
        worn[wearpos.slot] = InvObj(type.id, 1)
        plateDelay = -1
        useOnWorn(slot = 0, wornComponents.getValue(wearpos))
        val fabric = plates(wearpos)
        worn[wearpos.slot] = null
        assertEquals(fabric.isEmpty(), inv[0] != null)
        assertTrue(fabric.isEmpty() || fabric == listOf(Fortification.IronFabric))
        return fabric.isNotEmpty()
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
    fun `melee, ranged and magic attacks of another player all break plates off`() {
        for (style in listOf("melee", "ranged", "magic")) {
            val target = logIn()
            val attacker = logIn()
            target.jumpTo(WILDERNESS)
            attacker.jumpTo(WILDERNESS.translateX(1))
            attacker.arm(style)
            val armor = InvObj(obj("rune_platebody"), 1)
            val plates = List(3) { Fortification.BlightedRunite }
            target.worn[Wearpos.Torso.slot] = FortifiedArmor.withFortifications(armor, plates)

            var ticks = 0
            while (target.plates(Wearpos.Torso).isNotEmpty() && ticks < 900) {
                if (ticks % 5 == 0) {
                    if (style == "magic") attacker.cast(target) else attacker.attack(target)
                }
                target.statMap.setCurrentLevel(stats.hitpoints, 99)
                tick()
                ticks++
            }
            println("Three blighted plates lasted $ticks ticks of $style attacks.")
            assertEquals(armor, target.worn[Wearpos.Torso.slot]) {
                "$style: ${attacker.messages()} ${target.messages()}"
            }
            val broken = target.messages().filter { "shatters" in it || "shrapnel" in it }
            assertEquals(3, broken.size)
            assertEquals(
                "The last plate on your Rune platebody bursts into shrapnel!",
                broken.last(),
            )
        }
    }

    @Test
    fun `the chance to lose a plate is the same for melee, ranged and magic attacks`() {
        val hits = mutableMapOf<Int, Int>()
        get<EventBus>().subscribeUnbound(PlayerAttackedEvent::class.java) {
            hits.merge(player.slotId, 1, Int::plus)
        }
        val plates = List(3) { Fortification.BlightedRunite }
        val armor = FortifiedArmor.withFortifications(InvObj(obj("rune_platebody"), 1), plates)
        // All styles are measured at the same time, each with its own two players.
        val fights =
            listOf("melee", "ranged", "magic").map { style ->
                val target = logIn().apply { jumpTo(WILDERNESS) }
                val attacker = logIn().apply { jumpTo(WILDERNESS.translateX(1)) }
                attacker.arm(style)
                Triple(style, target, attacker)
            }
        val broken = mutableMapOf<String, Int>()
        repeat(MEASURED_TICKS) { tick ->
            for ((style, target, attacker) in fights) {
                val left = target.plates(Wearpos.Torso).size
                broken.merge(style, if (tick == 0) 0 else 3 - left, Int::plus)
                target.worn[Wearpos.Torso.slot] = armor
                target.statMap.setCurrentLevel(stats.hitpoints, 99)
                if (tick % 5 == 0) {
                    if (style == "magic") attacker.cast(target) else attacker.attack(target)
                }
            }
            tick()
        }
        for ((style, target, _) in fights) {
            val count = hits[target.slotId] ?: 0
            println("$style: $count hits in $MEASURED_TICKS ticks broke ${broken[style]} plates.")
            assertTrue(count > MEASURED_TICKS / 10) { "$style only hit $count times" }
            val share = 100.0 * broken.getValue(style) / count
            assertTrue(share in 5.0..21.0) { "$style: $share% of the hits broke a plate" }
        }
        val percent = 100.0 * broken.values.sum() / fights.sumOf { hits.getValue(it.second.slotId) }
        println("That is %.1f%% of all hits.".format(percent))
        assertTrue(percent in 7.0..19.0) { "$percent% of all hits broke a plate" }
    }

    @Test
    fun `blighted plates switch on and off at the real border`() {
        val player = logIn()
        val armor = InvObj(obj("rune_platebody"), 1)
        val without = bonuses(player.apply { worn[Wearpos.Torso.slot] = armor }).defStab
        player.worn[Wearpos.Torso.slot] =
            FortifiedArmor.withFortifications(armor, listOf(Fortification.BlightedRunite))
        for ((coords, extra) in listOf(EDGEVILLE to 0, WILDERNESS to 3, EDGEVILLE to 0)) {
            player.jumpTo(coords)
            tick(2)
            assertEquals(without + extra, bonuses(player).defStab)
        }
        val border = player.messages().filter { "the Wilderness" in it }
        assertEquals(2, border.size) { "Messages: ${player.messages()}" }
        assertEquals("+3", player.shownNumbers().last())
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
    fun `everything that is an anvil works, and nothing else does`() {
        val locs = get<LocTypeList>().values
        val anvils = locs.filter { it.isContentType(content.anvil) }
        val smiths = locs.filter { "Smith" in it.op && it.name.contains("anvil", true) }
        assertEquals(emptyList<String>(), (smiths - anvils.toSet()).map { it.internalName })
        val wrong = anvils.filterNot { it.name.contains("anvil", true) }
        assertEquals(emptyList<String>(), wrong.map { "${it.internalName}: ${it.name}" })
    }

    @Test
    fun `the client has copies for every number of plates and layers, and they lead back`() {
        val types = get<ObjTypeList>()
        val cache = injector.getInstance(Key.get(Cache::class.java, Js5Cache::class.java))
        val clientTypes = ObjTypeDecoder.decodeAll(cache)
        val names = types.values.map { it.name }.toSet()
        val armor = FortifiedObjs.armor(types.values)
        println("There are copies of ${armor.size} pieces of armor.")
        // Clothing without attack or defence bonuses is left out.
        assertTrue(armor.size in 1_500..2_000)
        assertEquals(armor.map { it.id }.toSet(), FortifiedObjs.armorIds)

        val copies = mutableSetOf<Int>()
        for (type in armor) {
            val normal = clientTypes.getValue(type.id)
            assertEquals(FortifiedObjs.FORTIFY, normal.option(FortifiedObjs.FORTIFY_PARAM))
            val isShield = type.id in FortifiedObjs.freeRuneShields
            val both = if (isShield) FortifiedObjs.UNFORTIFY else null
            assertEquals(both, normal.option(FortifiedObjs.UNFORTIFY_PARAM))
            // Params that only the server uses are left out of everything it packs for the client.
            val options = setOf(FortifiedObjs.FORTIFY_PARAM, FortifiedObjs.UNFORTIFY_PARAM)
            val clientParams =
                normal.paramMap?.primitiveMap.orEmpty() - params.attackrate.id - options
            // Melee armor never has metal fabric on it, so there are no copies for that.
            val kinds = if (FortifiedObjs.canBeWoven(type)) listOf(false, true) else listOf(false)
            for ((isWoven, plates) in kinds.flatMap { kind -> (1..3).map { kind to it } }) {
                val obj = fortified(type.id, List(plates) { Fortification.Iron }, isWoven)
                val id = FortifiedObjs.clientId(obj)
                assertEquals(type.id, FortifiedObjs.serverId(id))
                assertTrue(copies.add(id))

                val copy = checkNotNull(clientTypes[id]) { "${type.name}: $id" }
                assertEquals(FortifiedObjs.name(obj, type), copy.name)
                val endings = listOf("(f)", "(f++)", "(fortified)")
                assertTrue(copy.name != type.name && endings.any(copy.name::endsWith))
                assertFalse(copy.name in names) { copy.name }
                // No more plates fit on armor that has three, but they can always be taken off.
                val unfortify = mapOf(FortifiedObjs.UNFORTIFY_PARAM to FortifiedObjs.UNFORTIFY)
                val fortify = mapOf(FortifiedObjs.FORTIFY_PARAM to FortifiedObjs.FORTIFY)
                val copyParams = clientParams + if (plates == 3) unfortify else unfortify + fortify
                assertEquals(copyParams, copy.paramMap?.primitiveMap.orEmpty()) { copy.name }
                val expected =
                    normal.copy(name = copy.name, stockmarket = false, paramMap = copy.paramMap)
                val actual = copy.copy(internalId = type.id)
                assertEquals(expected.withoutLooks(), actual.withoutLooks()) { copy.name }
            }
        }
        // The client is sent the id of worn objs plus 2,048 in two bytes.
        assertTrue(copies.max() + 2_048 <= 0xffff)
        assertEquals(copies, clientTypes.keys.filter { it in FortifiedObjs.copyIds }.toSet())
    }

    @Test
    fun `plates and fabric can be taken off with the option of the worn armor`() {
        assertEquals(FortifiedObjs.FORTIFY_PARAM, params.wear_op7.id)
        assertEquals(FortifiedObjs.UNFORTIFY_PARAM, params.wear_op8.id)
        val cases =
            listOf(
                Triple("Torva platebody", "runite_fortified_plate", Fortification.Runite),
                Triple("Masori body (f)", "runite_fabric_red", Fortification.RuniteFabric),
                Triple("Ancestral robe top", "iron_fabric_mystic", Fortification.IronFabric),
            )
        for ((name, plate, kind) in cases) {
            val player = logIn()
            val armor = InvObj(named(name, Wearpos.Torso), 1)
            player.worn[Wearpos.Torso.slot] = armor
            repeat(2) { player.inv[it] = InvObj(obj(plate), 1) }
            tick()
            // Normal armor does not have the option, and nothing happens without it.
            player.takeOff("wornitems:slot4")
            tick()
            assertEquals(armor, player.worn[Wearpos.Torso.slot])

            repeat(2) {
                player.useOnWorn(it, "wornitems:slot4")
                tick(2)
            }
            assertEquals(listOf(kind, kind), player.plates(Wearpos.Torso)) { player.said() }
            for (left in listOf(1, 0)) {
                player.takeOff("wornitems:slot4")
                tick(2)
                assertEquals(left, player.plates(Wearpos.Torso).size) { player.said() }
            }
            assertEquals(List(2) { plate to 1 }, player.held())
            assertEquals(armor, player.worn[Wearpos.Torso.slot])
        }
    }

    @Test
    fun `a click on a plate in a fight costs no attack, and the target is not lost`() {
        val target = logIn().apply { jumpTo(WILDERNESS) }
        val attacker = logIn().apply { jumpTo(WILDERNESS.translateX(1)) }
        // In the first ticks of a new server everyone still counts as being under attack.
        tick(10)
        // Otherwise a lost target would be attacked again as soon as it hits back.
        listOf(target, attacker).forEach { it.vars.backing[varps.option_nodef.id] = 1 }
        attacker.arm("melee")
        attacker.worn[Wearpos.Torso.slot] = InvObj(obj("rune_platebody"), 1)
        repeat(3) { attacker.inv[it] = InvObj(obj("runite_fortified_plate"), 1) }
        attacker.attack(target)
        val first = (1..20).first { tick().let { attacker.actionDelay > attacker.currentMapClock } }
        assertTrue(first > 0)
        // A scimitar attacks every four ticks, also while three plates are put on one by one.
        val next = attacker.actionDelay
        val attacks =
            (0..8).mapNotNull { tick ->
                val fight = checkNotNull(attacker.interaction) { "No target in tick $tick." }
                when (tick) {
                    0,
                    2 -> attacker.pickOption(INVENTORY, tick / 2, FORTIFY_BEST)
                    4 -> attacker.useOnWorn(slot = 2, "wornitems:slot4")
                }
                assertSame(fight, attacker.interaction)
                val before = attacker.actionDelay
                tick()
                attacker.currentMapClock.takeIf { attacker.actionDelay != before }
            }
        assertEquals(3, attacker.plates(Wearpos.Torso).size) { attacker.said() }
        assertEquals(listOf(next, next + 4), attacks.take(2))
    }

    @Test
    fun `all worn armor is sent with an id that has the option to take plates off`() {
        assertEquals(FREE_RUNE_SHIELDS.toSet(), FortifiedObjs.freeRuneShields)
        val cache = injector.getInstance(Key.get(Cache::class.java, Js5Cache::class.java))
        val clientTypes = ObjTypeDecoder.decodeAll(cache)
        val types = get<ObjTypeList>()
        val player = logIn()
        for (id in FortifiedObjs.armorIds) {
            val slot = types.getValue(id).wearpos1
            player.worn[slot] = fortified(id, listOf(Fortification.Runite))
            val sent = sentId(player, player.worn, slot)
            val option = clientTypes.getValue(sent).option(FortifiedObjs.UNFORTIFY_PARAM)
            assertEquals("Unfortify", option) { "${types.getValue(id).name} ($id)" }
            player.worn[slot] = null
        }
    }

    @Test
    fun `plates can be taken off a shield that gives runes`() {
        val player = logIn()
        val shield = InvObj(FREE_RUNE_SHIELDS.first(), 1)
        player.worn[Wearpos.LeftHand.slot] = shield
        player.inv[0] = InvObj(obj("runite_fortified_plate"), 1)
        tick()
        player.useOnWorn(0, "wornitems:slot5")
        tick(2)
        assertEquals(listOf(Fortification.Runite), player.plates(Wearpos.LeftHand))
        repeat(2) {
            player.send(
                get<If3ButtonHandler>(),
                If3Button(component("wornitems:slot5"), -1, shield.id, 9),
            )
            tick(2)
        }
        assertEquals(shield, player.worn[Wearpos.LeftHand.slot])
        assertEquals(listOf("runite_fortified_plate" to 1), player.held())
        assertEquals(
            "There is nothing on your ${nameOf(shield)} to take off.",
            player.messages().last(),
        )
    }

    @Test
    fun `the equipment stats screen shows the new bonuses after a plate is taken off there`() {
        val player = logIn()
        val armor = InvObj(obj("rune_platebody"), 1)
        player.worn[Wearpos.Torso.slot] = armor
        val without = bonuses(player).defStab
        player.worn[Wearpos.Torso.slot] =
            FortifiedArmor.withFortifications(armor, List(2) { Fortification.Runite })
        tick()
        player.send(get<If3ButtonHandler>(), If3Button(component("wornitems:equipment"), -1, -1, 1))
        tick()
        assertEquals("Stab: +${without + 6}", player.shownDefence())
        for (extra in listOf(3, 0)) {
            player.takeOff("equipment:slot4")
            tick(2)
            assertEquals("Stab: +${without + extra}", player.shownDefence()) { player.said() }
        }
        assertEquals(2, player.held().size)
    }

    @Test
    fun `worn armor is fortified with its option, and asks which plate if there are several`() {
        val player = logIn()
        player.worn[Wearpos.Torso.slot] = InvObj(obj("rune_platebody"), 1)
        tick()
        player.pickOption("wornitems:slot4", -1, FORTIFY)
        tick()
        assertTrue("You don't have a finished plate" in player.messages().last())

        player.inv[3] = InvObj(obj("iron_fortified_plate"), 1)
        player.pickOption("wornitems:slot4", -1, FORTIFY)
        tick(2)
        assertEquals(listOf(Fortification.Iron), player.plates(Wearpos.Torso)) { player.said() }

        val kinds = listOf("steel_fortified_plate", "runite_fabric_red")
        kinds.forEachIndexed { slot, name -> player.inv[slot] = InvObj(obj(name), 1) }
        player.inv[2] = InvObj(obj("runite_fortified_plate"), 1)
        player.pickOption("wornitems:slot4", -1, FORTIFY)
        tick()
        // Fabric does not fit on melee armor. The strongest one is the first in the menu.
        player.choosePlate('a')
        tick(2)
        val expected = listOf(Fortification.Iron, Fortification.Runite)
        assertEquals(expected, player.plates(Wearpos.Torso)) { player.said() }
        assertEquals(listOf("steel_fortified_plate" to 1, "runite_fabric_red" to 1), player.held())
    }

    @Test
    fun `the menu shows the ten strongest kinds if the player carries more`() {
        val player = logIn()
        player.worn[Wearpos.Torso.slot] = InvObj(obj("rune_platebody"), 1)
        val metals = listOf("iron", "steel", "mithril", "adamantite", "runite")
        val kinds =
            metals.flatMap { metal ->
                listOf("", "_enchanted", "_blighted").map { "$metal${it}_fortified_plate" }
            }
        kinds.forEachIndexed { slot, name -> player.inv[slot] = InvObj(obj(name), 1) }
        player.pickOption("wornitems:slot4", -1, FORTIFY)
        tick()
        player.choosePlate('j')
        tick(2)
        // Three of each metal from runite down, so the tenth one is made of steel.
        val put = player.plates(Wearpos.Torso).single()
        assertEquals(Fortification.Steel.defence, put.defence) { player.said() }
        assertEquals(kinds.size - 1, player.held().size)
    }

    @Test
    fun `armor in the inventory is fortified and unfortified with its options`() {
        val player = logIn()
        val armor = InvObj(obj("rune_platebody"), 1)
        player.inv[7] = armor
        repeat(2) { player.inv[it] = InvObj(obj("runite_fortified_plate"), 1) }
        tick()
        player.pickOption(INVENTORY, 7, FORTIFY)
        tick(2)
        player.useOnHeld(1, 7)
        tick(2)
        val fortified = fortified(armor.id, List(2) { Fortification.Runite })
        assertEquals(fortified, player.inv[7]) { player.said() }
        assertEquals(1, player.inv.count { it != null })

        // It is still on the armor after it was put on.
        player.pickOption(INVENTORY, 7, 3)
        tick()
        assertEquals(fortified, player.worn[Wearpos.Torso.slot])
        player.pickOption("wornitems:slot4", -1, 1)
        tick()
        val slot = player.inv.indexOfFirst { it == fortified }
        for (left in listOf(1, 0)) {
            player.pickOption(INVENTORY, slot, UNFORTIFY)
            tick(2)
            val plates = FortifiedArmor.fortifications(player.inv[slot], Wearpos.Torso)
            assertEquals(left, plates.size) { player.said() }
        }
        assertEquals(armor, player.inv[slot])
        assertEquals(3, player.inv.count { it != null })
    }

    @Test
    fun `a click on a plate puts it on the best real armor that the player wears`() {
        // Each set is in the order in which the pieces should get their plates.
        val sets =
            listOf(
                listOf(
                    "Torva platebody" to Wearpos.Torso,
                    "Rune platelegs" to Wearpos.Legs,
                    "Rune full helm" to Wearpos.Hat,
                    "Barrows gloves" to Wearpos.Hands,
                ),
                listOf(
                    "Bandos tassets" to Wearpos.Legs,
                    "Iron platebody" to Wearpos.Torso,
                    "Dragon boots" to Wearpos.Feet,
                ),
                listOf(
                    "Elysian spirit shield" to Wearpos.LeftHand,
                    "Ancestral robe top" to Wearpos.Torso,
                    "Ancestral robe bottom" to Wearpos.Legs,
                    "Ancestral hat" to Wearpos.Hat,
                ),
            )
        for (set in sets) {
            val player = logIn()
            for ((name, wearpos) in set) {
                player.worn[wearpos.slot] = InvObj(named(name, wearpos), 1)
            }
            repeat(10) { player.inv[it] = InvObj(obj("runite_fortified_plate"), 1) }
            tick()
            repeat(10) {
                player.pickOption(INVENTORY, it, FORTIFY_BEST)
                tick(2)
                val piece = set[minOf(it / 3, 2)].second
                val expected = if (it == 9) 3 else it % 3 + 1
                assertEquals(expected, player.plates(piece).size) { "$it $set: ${player.said()}" }
            }
            assertEquals(1, player.held().size)
            assertTrue("Your armor can't hold any more." in player.messages().last())
        }
    }

    @Test
    fun `a click on a plate next to the equipment stats puts it on, and the bonuses follow`() {
        val player = logIn()
        player.worn[Wearpos.Torso.slot] = InvObj(obj("rune_platebody"), 1)
        player.inv[4] = InvObj(obj("runite_fortified_plate"), 1)
        player.inv[5] = InvObj(obj("runite_shards"), 1)
        tick()
        val before = bonuses(player).defStab
        player.pickOption("wornitems:equipment", -1, 1)
        tick()
        player.pickOption("equipment_side:items", 4, 1)
        tick()
        assertEquals(1, player.plates(Wearpos.Torso).size) { player.said() }
        assertEquals("Stab: +${before + 3}", player.shownDefence())
        player.pickOption("equipment_side:items", 5, 1)
        tick()
        assertEquals("You can't equip that.", player.messages().last())
    }

    @Test
    fun `both options work on the equipment stats screen, and the bonuses follow`() {
        val player = logIn()
        player.worn[Wearpos.Torso.slot] = InvObj(obj("rune_platebody"), 1)
        player.inv[0] = InvObj(obj("runite_enchanted_fortified_plate"), 1)
        player.inv[1] = InvObj(obj("rune_platelegs"), 1)
        player.inv[2] = InvObj(obj("runite_fortified_plate"), 1)
        tick()
        val before = bonuses(player)
        player.pickOption("wornitems:equipment", -1, 1)
        tick()
        assertEquals("Stab: +${before.defStab}", player.shownDefence())
        player.pickOption("equipment:slot4", -1, FORTIFY)
        tick()
        player.choosePlate('a')
        tick(2)
        assertEquals(1, player.plates(Wearpos.Torso).size) { player.said() }
        assertEquals("Stab: +${before.defStab + 3}", player.shownDefence())
        // The legs next to it can be fortified as well, and count as soon as they are put on.
        player.pickOption("equipment_side:items", 1, FORTIFY)
        tick(2)
        player.pickOption("equipment_side:items", 1, 1)
        tick(2)
        assertEquals(1, player.plates(Wearpos.Legs).size) { player.said() }
        val legs = bonuses(player)
        assertEquals("Stab: +${legs.defStab}", player.shownDefence())
        assertEquals(before.meleeStr + 4, legs.meleeStr)
        player.pickOption("equipment:slot7", -1, UNFORTIFY)
        tick(2)
        assertEquals(0, player.plates(Wearpos.Legs).size) { player.said() }
        assertEquals("Stab: +${bonuses(player).defStab}", player.shownDefence())
    }

    @Test
    fun `every bonus that a plate should give shows on the equipment stats screen`() {
        val player = logIn()
        for (kind in Fortification.entries) {
            val name = if (kind.isWoven) "Masori body (f)" else "Rune platebody"
            val armor = InvObj(named(name, Wearpos.Torso), 1)
            player.jumpTo(if (kind.isBlighted) WILDERNESS else LUMBRIDGE)
            player.worn[Wearpos.Torso.slot] = armor
            player.pickOption("wornitems:equipment", -1, 1)
            tick()
            val before = player.shownStats()
            player.worn[Wearpos.Torso.slot] = fortified(armor.id, List(3) { kind })
            player.pickOption("wornitems:equipment", -1, 1)
            tick()
            val added = player.shownStats().mapValues { (name, value) -> value - before[name]!! }
            val defence = kotlin.math.ceil(3 * kind.defence).toInt()
            val expected =
                added.mapValues { (name, _) ->
                    when (name) {
                        "stabatt",
                        "slashatt",
                        "crushatt" -> 3 * kind.meleeAccuracy
                        "meleestrength" -> 3 * kind.meleeStrength
                        "stabdef",
                        "slashdef",
                        "crushdef",
                        "rangedef",
                        "magicdef" -> defence
                        else -> 0
                    }
                }
            assertEquals(expected, added) { "$kind" }
        }
    }

    @Test
    fun `plates lower the chance to be hit, and enchanted ones hit harder and more often`() {
        val attacker = logIn()
        val target = logIn()
        val armor = listOf("rune_platebody", "rune_platelegs", "rune_full_helm")
        val slots = listOf(Wearpos.Torso, Wearpos.Legs, Wearpos.Hat)
        fun Player.wear(kind: Fortification?) {
            for ((slot, name) in slots.zip(armor)) {
                val plates = if (kind == null) emptyList() else List(3) { kind }
                worn[slot.slot] = fortified(obj(name), plates)
            }
        }
        val accuracy = get<AccuracyFormulae>()
        val maxHits = get<MaxHitFormulae>()
        val spell = get<ObjTypeList>().values.first { it.internalName == "01_wind_strike" }
        fun slash() =
            accuracy.getMeleeHitChance(attacker, target, Slash, Aggressive, Slash, 1.0) / 100.0
        fun arrow() = accuracy.getRangedHitChance(attacker, target, Standard, Rapid, 1.0) / 100.0
        fun magic() =
            accuracy.getSpellHitChance(attacker, target, spell, Spellbook.Standard, false) / 100.0
        fun maxHit() = maxHits.getMeleeMaxHit(attacker, target, Slash, Aggressive, 1.0)

        attacker.arm("melee")
        attacker.wear(null)
        target.wear(null)
        val before = listOf(slash(), arrow(), magic())
        target.wear(Fortification.Runite)
        val after = listOf(slash(), arrow(), magic())
        println("Chance to hit with melee, ranged and magic: $before. With 9 plates: $after.")
        for ((old, new) in before.zip(after)) assertTrue(new < old)

        val (chance, hit) = slash() to maxHit()
        attacker.wear(Fortification.EnchantedSteel)
        println("Chance to hit: $chance. With 9 enchanted steel plates: ${slash()}.")
        assertTrue(slash() > chance)
        assertEquals(hit, maxHit())
        attacker.wear(Fortification.EnchantedRunite)
        println("Highest hit: $hit. With 9 enchanted runite plates: ${maxHit()}.")
        assertEquals(chance, slash())
        assertTrue(maxHit() > hit)
    }

    private fun Player.shownStats(): Map<String, Int> =
        STATS.associateWith { name ->
            val target = component("equipment:$name").combinedId
            val sent = (client as CaptureClient).filterIsInstance<IfSetText>()
            val text = sent.last { it.combinedId == target }.text
            checkNotNull(Regex("[+-]\\d+").find(text)) { text }.value.toInt()
        }

    private fun Player.shownDefence(): String {
        val target = component("equipment:stabdef")
        return (client as CaptureClient)
            .filterIsInstance<IfSetText>()
            .last { it.combinedId == target.combinedId }
            .text
    }

    @Test
    fun `the client is told when to show the attack options, also if they were never changed`() {
        val settings = (logIn().client as CaptureClient).filterIsInstance<VarpSmall>()
        for (varp in listOf(varps.option_attackpriority, varps.option_attackpriority_npc)) {
            assertEquals(listOf(0), settings.filter { it.id == varp.id }.map { it.value.toInt() })
        }
    }

    @Test
    fun `all real ids stay the same, also for weapons that use the same bits`() {
        val types = get<ObjTypeList>()
        assertTrue(types.keys.containsAll((60_000..60_105).toList()))
        for (type in types.values) {
            assertFalse(type.id in FortifiedObjs.copyIds)
            assertEquals(type.id, FortifiedObjs.serverId(type.id))
            assertEquals(type.id, FortifiedObjs.clientId(type.id, vars = 0))
        }
        val blowpipe = named("Toxic blowpipe", Wearpos.RightHand)
        assertEquals(blowpipe, FortifiedObjs.clientId(blowpipe, vars = -1))
    }

    @Test
    fun `inventories are sent with the copies, except for worn shields that give runes`() {
        val player = logIn()
        val shield = Wearpos.LeftHand
        val plates = listOf(Fortification.Runite, Fortification.Iron)
        val normal = named("Rune kiteshield", shield)
        for (id in FREE_RUNE_SHIELDS + normal) {
            assertTrue(id in FortifiedObjs.armorIds) { "$id" }
            val obj = fortified(id, plates)
            val copy = FortifiedObjs.clientId(obj)
            player.worn[shield.slot] = obj
            player.inv[3] = obj
            assertEquals(copy, sentId(player, player.inv, slot = 3))
            val worn = if (id == normal) copy else id
            assertEquals(worn, sentId(player, player.worn, shield.slot))

            player.worn[shield.slot] = InvObj(id, 1)
            assertEquals(id, sentId(player, player.worn, shield.slot))
        }
    }

    @Test
    fun `the clicked one of two pieces on the same tile is picked up`() {
        val body = obj("rune_platebody")
        val plain = InvObj(body, 1)
        val fortified = fortified(body, listOf(Fortification.Runite))
        for ((first, second) in listOf(plain to fortified, fortified to plain)) {
            for ((clicked, other) in listOf(first to second, second to first)) {
                val player = logIn()
                val repo = get<ObjRepository>()
                listOf(first, second).forEach { repo.add(it, player.coords, 100, player) }

                val id = FortifiedObjs.clientId(clicked)
                val message = OpObj(id, player.coords.x, player.coords.z, false, 3)
                player.send(get<OpObjHandler>(), message)
                tick(3)
                assertEquals(listOf(clicked), player.inv.filterNotNull())
                val left = repo.findAll(player.coords).filter { it.isVisibleTo(player) }.toList()
                assertEquals(listOf(other.vars), left.map { it.vars })
                left.forEach { repo.del(it) }
            }
        }
    }

    @Test
    fun `fortified armor in the inventory can be worn, moved and used like any other`() {
        val player = logIn()
        val body = fortified(obj("rune_platebody"), listOf(Fortification.Runite))
        player.inv[0] = body
        player.inv[1] = InvObj(obj("chisel"), 1)
        player.useOnHeld(slot = 1, target = 0)
        tick()
        assertEquals("Nothing interesting happens.", player.messages().last())

        val inventory = component(INVENTORY)
        val id = FortifiedObjs.clientId(body)
        assertTrue(id != body.id)
        player.send(get<IfButtonDHandler>(), IfButtonD(inventory, 0, id, inventory, 5, 6512))
        tick()
        assertEquals(listOf(null, body), listOf(player.inv[0], player.inv[5]))

        player.send(get<If3ButtonHandler>(), If3Button(inventory, 5, id, 3))
        tick()
        assertNull(player.inv[5])
        assertEquals(body, player.worn[Wearpos.Torso.slot])

        // Most buttons are not about an obj, and then the client sends this.
        player.send(get<If3ButtonHandler>(), If3Button(inventory, 5, -1, 3))
    }

    @Test
    fun `the client has every model and texture that the plates on all armor need`() {
        val cache = injector.getInstance(Key.get(Cache::class.java, Js5Cache::class.java))
        val clientTypes = ObjTypeDecoder.decodeAll(cache)
        for (id in FortifiedTextures.ids) {
            val texture = cache.bytes(Js5Archives.TEXTURES, group = 0, file = id)
            val sprite = ByteBuffer.wrap(texture).getShort().toInt() and 0xffff
            val pixels = cache.bytes(Js5Archives.SPRITES, sprite, file = 0)
            val size = ByteBuffer.wrap(pixels).getShort(pixels.size - 15).toInt()
            assertTrue(size == 64 || size == 128) { "$id: $size" }
            // The first colour is transparent in the client. Only threads have something around
            // them, and everything else should have no holes.
            val hasHoles = pixels.drop(1).take(size * size).any { it == 0.toByte() }
            assertEquals(id >= FortifiedTextures.EDGES, hasHoles) { "$id" }
        }

        val frames = mutableMapOf<Int, Int>()
        val decoded = mutableMapOf<Int, WornModel>()
        fun decode(id: Int): WornModel =
            decoded.getOrPut(id) {
                val data = cache.bytes(Js5Archives.MODELS, id, file = 0)
                frames[id] = textureFrames(data)
                WornModelDecoder.decode(data)
            }

        val mostFrames = mutableMapOf<Int, Int>()
        val mostFaces = mutableMapOf<Int, Int>()
        val mostPoints = mutableMapOf<Int, Int>()
        var withPlates = 0
        val copies = clientTypes.values.filter { it.id in FortifiedObjs.copyIds }
        for (copy in copies) {
            val own = copy.retexS.map(Short::toInt)
            assertEquals(2, own.size) { copy.name }
            assertEquals(own, copy.retexD.map(Short::toInt)) { copy.name }
            val armor = clientTypes.getValue(FortifiedObjs.serverId(copy.id))
            for ((normal, fortified) in armor.wornModels().zip(copy.wornModels())) {
                // The client stops at the first missing one, and needs all others.
                val used = fortified.takeWhile { it != -1 }
                assertEquals(used, fortified.filter { it != -1 }) { copy.name }
                val before = normal.takeWhile { it != -1 }
                assertEquals(before.isEmpty(), used.isEmpty()) { copy.name }

                val textures = used.flatMap { decode(it).textures.toList() }
                val plates = textures.filter { it in FortifiedTextures.ids }
                assertTrue(plates.all { it in own }) { "${copy.name}: ${plates.distinct()}" }
                val faces = used.sumOf { decode(it).faceCount }
                val facesBefore = before.sumOf { decode(it).faceCount }
                assertTrue(faces == facesBefore || (faces > facesBefore && plates.isNotEmpty()))
                withPlates += if (plates.isNotEmpty()) 1 else 0
                val count = used.sumOf(frames::getValue)
                mostFrames.merge(copy.wearpos1, count, ::maxOf)
                mostFaces.merge(copy.wearpos1, faces, ::maxOf)
                mostPoints.merge(copy.wearpos1, used.sumOf { decode(it).pointCount }, ::maxOf)
            }
        }
        println(
            "$withPlates of ${copies.size * 2} worn copies have plates, with ${decoded.size} " +
                "models. Most texture frames: $mostFrames, faces: $mostFaces, points: $mostPoints"
        )
        assertTrue(withPlates > copies.size)
        // The client counts these in one byte for everything that a player wears.
        assertTrue(mostFrames.values.sum() <= WornModelEncoder.MAX_FRAMES) { "$mostFrames" }
        // The client has this much room for one player, and capes and weapons need some as well.
        assertTrue(mostFaces.values.sum() < 6500) { "$mostFaces" }
        assertTrue(mostPoints.values.sum() < 6500) { "$mostPoints" }
    }

    @Test
    fun `other players are told which plates are on worn armor`() {
        val player = logIn()
        val torso = Wearpos.Torso
        val client = player.useRealLooks()
        val body = obj("rune_platebody")
        player.worn[torso.slot] = InvObj(body, 1)
        player.worn[Wearpos.Legs.slot] = InvObj(obj("rune_platelegs"), 1)
        player.rebuildAppearance()
        tick()
        val normal = client.appearance()
        assertEquals(body, normal.objs[torso])
        assertEquals(emptyMap<Wearpos, Map<Int, Int>>(), normal.textures)

        // Puts the plates on in the same way as a player does, so the game has to notice it.
        val expected =
            mapOf(
                "mithril_fortified_plate" to
                    listOf(
                        FortifiedTextures.metal(metal = 2, isBlighted = false),
                        FortifiedTextures.metalStuds(metal = 2, isBlighted = false),
                    ),
                "runite_enchanted_fortified_plate" to
                    listOf(
                        FortifiedTextures.metal(metal = 4, isBlighted = false),
                        FortifiedTextures.gemStuds(metal = 4),
                    ),
                "iron_blighted_fortified_plate" to
                    listOf(
                        FortifiedTextures.metal(metal = 0, isBlighted = true),
                        FortifiedTextures.metalStuds(metal = 0, isBlighted = true),
                    ),
            )
        for ((plate, textures) in expected) {
            player.worn[torso.slot] = InvObj(body, 1)
            for (plates in 1..3) {
                player.inv[0] = InvObj(obj(plate), 1)
                player.useOnWorn(slot = 0, "wornitems:slot4")
                // The next plate does not fit any earlier than that.
                tick(TICKS_PER_PLATE)
                assertEquals(plates, player.plates(torso).size) { player.said() }
                val looks = client.appearance()
                val copy = FortifiedObjs.clientId(checkNotNull(player.worn[torso.slot]))
                assertEquals(body, FortifiedObjs.serverId(copy))
                assertEquals(normal.objs + (torso to copy), looks.objs) { plate }
                val sent = textures.withIndex().associate { it.index to it.value }
                assertEquals(mapOf(torso to sent), looks.textures) { plate }
            }
        }

        // The textures belong to the slot, so other armor would get them without a reset.
        player.worn[torso.slot] = InvObj(obj("iron_platebody"), 1)
        player.rebuildAppearance()
        tick()
        assertEquals(normal.objs + (torso to obj("iron_platebody")), client.appearance().objs)
        assertEquals(emptyMap<Wearpos, Map<Int, Int>>(), client.appearance().textures)
        player.worn[torso.slot] = fortified(body, listOf(Fortification.Iron))
        player.rebuildAppearance()
        tick()
        assertEquals(setOf(torso), client.appearance().textures.keys)
        player.worn[torso.slot] = null
        player.rebuildAppearance()
        tick()
        assertEquals(normal.objs - torso, client.appearance().objs)
        assertEquals(emptyMap<Wearpos, Map<Int, Int>>(), client.appearance().textures)
    }

    @Test
    fun `other players are told about metal fabric, and only if their client has it`() {
        val player = logIn()
        val client = player.useRealLooks()
        val torso = Wearpos.Torso
        val legs = Wearpos.Legs
        val hide = named("Black d'hide body", torso)
        val plates = List(2) { Fortification.Adamantite }
        player.worn[torso.slot] = fortified(hide, plates, isWoven = true)
        // This can not happen in the game. There are no copies for it, so it looks like plates.
        player.worn[legs.slot] = fortified(obj("rune_platelegs"), plates, isWoven = true)
        player.rebuildAppearance()
        tick()
        val looks = client.appearance()
        val edge = FortifiedTextures.edge(metal = 3, Fabric.Normal)
        val thread = FortifiedTextures.thread(metal = 3, Fabric.Normal)
        val metal = FortifiedTextures.metal(metal = 3, isBlighted = false)
        val studs = FortifiedTextures.metalStuds(metal = 3, isBlighted = false)
        assertEquals(
            mapOf(torso to mapOf(0 to edge, 1 to thread), legs to mapOf(0 to metal, 1 to studs)),
            looks.textures,
        )
        val solid = FortifiedObjs.clientId(fortified(hide, plates))
        assertEquals(solid + FortifiedObjs.MAX_PLATES, looks.objs[torso])

        // The light in the threads is different for these, so both textures change.
        val kinds =
            mapOf(
                Fortification.EnchantedRunite to (4 to Fabric.Enchanted),
                Fortification.BlightedIron to (0 to Fabric.Blighted),
            )
        for ((kind, look) in kinds) {
            val (own, fabric) = look
            player.worn[torso.slot] = fortified(hide, listOf(kind), isWoven = true)
            player.rebuildAppearance()
            tick()
            val sent = client.appearance().textures[torso]
            val expected =
                mapOf(
                    0 to FortifiedTextures.edge(own, fabric),
                    1 to FortifiedTextures.thread(own, fabric),
                )
            assertEquals(expected, sent) { "$kind" }
        }

        // Without copies the client gets the normal id, and does not know about the textures.
        val types = get<ObjTypeList>().values
        val cache = injector.getInstance(Key.get(Cache::class.java, Js5Cache::class.java))
        try {
            FortifiedObjs.load(types)
            player.rebuildAppearance()
            tick()
            val without = client.appearance()
            assertEquals(hide, without.objs[torso])
            assertEquals(emptyMap<Wearpos, Map<Int, Int>>(), without.textures)
        } finally {
            FortifiedObjs.load(ObjTypeDecoder.decodeAll(cache).values)
        }
    }

    @Test
    fun `other players see it when a monster breaks a plate off`() {
        val player = logIn()
        val client = player.useRealLooks()
        val torso = Wearpos.Torso
        val body = obj("rune_platebody")
        player.worn[torso.slot] = fortified(body, listOf(Fortification.Runite))
        player.rebuildAppearance()
        tick()
        assertTrue(client.appearance().objs[torso] in FortifiedObjs.copyIds)

        val goblinType = get<NpcTypeList>().values.first { it.name == "Goblin" && it.vislevel == 2 }
        val goblin = Npc(goblinType, player.coords.translateX(1))
        assertTrue(get<NpcRegistry>().add(goblin).isSuccess())
        var ticks = 0
        while (player.plates(torso).isNotEmpty() && ticks++ < 600) {
            goblin.opPlayer2(player, get<AiPlayerInteractions>())
            goblin.hitpoints = goblinType.hitpoints
            player.statMap.setCurrentLevel(stats.hitpoints, 99)
            tick()
        }
        assertEquals(body, client.appearance().objs[torso])
        assertEquals(emptyMap<Wearpos, Map<Int, Int>>(), client.appearance().textures)
    }

    @Test
    fun `other players see it when a worn obj runs out of charges`() {
        val player = logIn()
        val client = player.useRealLooks()
        val hand = Wearpos.RightHand
        val charged = obj("tumekens_shadow")
        val vars = varobjs.tumeken_charges
        player.worn[hand.slot] = InvObj(charged, 1, vars = 2 shl vars.bits.first)
        player.rebuildAppearance()
        for (left in listOf("tumekens_shadow", "tumekens_shadow_uncharged")) {
            val result = get<ObjChargeManager>().reduceWornCharges(player, hand, vars, 1)
            assertFalse(result.isFailure())
            tick()
            assertEquals(obj(left), player.worn[hand.slot]?.id)
            assertEquals(obj(left), client.appearance().objs[hand])
        }
    }

    /** From now on the server prepares the looks of this player for a client, in every tick. */
    private fun Player.useRealLooks(): AppearanceClientCycle {
        val service =
            injector.getInstance(Key.get(object : TypeLiteral<NetworkService<Player>>() {}))
        val client = AppearanceClientCycle(slotId, service, get<SimpleXteaProvider>(), get(), get())
        clientCycle = client
        return client
    }

    /** Everything except for the worn models and textures, which the plates are added to. */
    private fun UnpackedObjType.withoutLooks(): UnpackedObjType =
        copy(
            manwear = -1,
            manwear2 = -1,
            manwear3 = -1,
            womanwear = -1,
            womanwear2 = -1,
            womanwear3 = -1,
            retexS = ShortArray(0),
            retexD = ShortArray(0),
        )

    /** The models for a man, and the ones for a woman. */
    private fun UnpackedObjType.wornModels(): List<List<Int>> =
        listOf(listOf(manwear, manwear2, manwear3), listOf(womanwear, womanwear2, womanwear3))

    /** Also counts the ones that no face uses, because the client does that too. */
    private fun textureFrames(model: ByteArray): Int {
        val isNewest = model.last() == (-3).toByte()
        val end = model.size - if (isNewest) 26 else 23
        return model[end + 4].toInt() and 0xff
    }

    private fun Cache.bytes(archive: Int, group: Int, file: Int): ByteArray {
        val buf = read(archive, group, file)
        return ByteBufUtil.getBytes(buf).also { buf.release() }
    }

    private fun fortified(id: Int, plates: List<Fortification>, isWoven: Boolean = false): InvObj {
        val obj = FortifiedArmor.withFortifications(InvObj(id, 1), plates)
        val woven = if (isWoven) FortifiedObjs.wovenBits.sumOf { 1 shl it.first } else 0
        return obj.copy(vars = obj.vars or woven)
    }

    /** Sends [inv] in both ways that there are, and returns the id that the client got twice. */
    private fun sentId(player: Player, inv: Inventory, slot: Int): Int {
        val sent = player.client as CaptureClient
        UpdateInventory.updateInvFull(player, inv)
        val full = sent.filterIsInstance<UpdateInvFull>().last().getObject(slot)
        inv.modifiedSlots.clear()
        inv.modifiedSlots.set(slot)
        UpdateInventory.updateInvPartial(player, inv)
        val partial = sent.filterIsInstance<UpdateInvPartial>().last().getObject(0)
        assertEquals(slot, InventoryObject.getSlot(partial))
        assertEquals(InventoryObject.getId(full), InventoryObject.getId(partial))
        return InventoryObject.getId(full)
    }

    /** The client only knows the objs that the player holds by these ids. */
    private fun Player.shownId(slot: Int): Int = FortifiedObjs.clientId(checkNotNull(inv[slot]))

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
        for (stat in
            listOf<StatType>(stats.hitpoints, stats.magic, stats.defence, stats.smithing)) {
            player.statMap.setBaseLevel(stat, 99)
            player.statMap.setCurrentLevel(stat, 99)
        }
        player.inv.indices.forEach { player.inv[it] = null }
        player.worn.indices.forEach { player.worn[it] = null }
        tick()
        return player
    }

    private fun Player.useOnWorn(slot: Int, component: String) =
        click(INVENTORY, slot, shownId(slot), component, -1, -1)

    /** Picks the last option of worn armor before `Examine`. */
    private fun Player.takeOff(component: String) {
        pickOption(component, -1, UNFORTIFY)
    }

    private fun Player.pickOption(component: String, slot: Int, option: Int) =
        send(get<If3ButtonHandler>(), If3Button(component(component), slot, -1, option))

    private fun nameOf(obj: InvObj): String = get<ObjTypeList>()[obj].name

    private fun UnpackedObjType.option(param: Int): Any? = paramMap?.primitiveMap?.get(param)

    private fun Player.said(): String = "Messages: ${messages()}"

    private fun Player.useOnHeld(slot: Int, target: Int) =
        click(INVENTORY, slot, shownId(slot), INVENTORY, target, shownId(target))

    private fun Player.castOnHeld(spell: String, slot: Int) =
        click(spell, -1, -1, INVENTORY, slot, shownId(slot))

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

    private fun Player.arm(style: String) {
        when (style) {
            "melee" -> worn[Wearpos.RightHand.slot] = InvObj(obj("rune_scimitar"), 1)
            "ranged" -> {
                worn[Wearpos.RightHand.slot] = InvObj(obj("shortbow"), 1)
                worn[Wearpos.Quiver.slot] = InvObj(obj("bronze_arrow"), 10_000)
            }
            "magic" -> {
                inv[0] = InvObj(obj("airrune"), 10_000)
                inv[1] = InvObj(obj("mindrune"), 10_000)
            }
        }
    }

    private fun Player.attack(target: Player) =
        send(get<OpPlayerHandler>(), OpPlayer(target.slotId, false, 2))

    private fun Player.cast(target: Player) {
        val spell = component("magic_spellbook:wind_strike")
        send(get<OpPlayerTHandler>(), OpPlayerT(target.slotId, false, spell, -1, -1))
    }

    private fun Player.pickInMenu(count: Int, option: Char = 'a') {
        val button = ResumePauseButton(component("skillmulti:$option"), count)
        send(get<ResumePauseButtonHandler>(), button)
    }

    /** The client sends a `0` if there is no quantity to pick in the menu. */
    private fun Player.choosePlate(option: Char) = pickInMenu(count = 0, option = option)

    private fun Player.answerDestroy(yes: Boolean) {
        val button = ResumePauseButton(component("confirmdestroy:universe"), if (yes) 1 else 0)
        send(get<ResumePauseButtonHandler>(), button)
    }

    /** Uses an obj on the closest loc of [group], walks to it, and waits for the menu. */
    private fun Player.useOnLoc(group: ContentGroupType, slot: Int) {
        val loc = closest(group, coords)
        val obj = shownId(slot)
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
        jumpTo(free.first())
    }

    private fun Player.jumpTo(coords: CoordGrid) {
        PathingEntityCommon.telejump(this, get<CollisionFlagMap>(), coords)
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
        /** How long a player has to wait before the next plate can be put on. */
        private const val TICKS_PER_PLATE = 2

        private const val MEASURED_TICKS = 1_500

        private const val INVENTORY = "inventory:items"
        private const val WORN_TEXT = 20_000
        private const val FORTIFY = 8
        private const val UNFORTIFY = 9

        /** The first option of a plate or metal fabric in the inventory. */
        private const val FORTIFY_BEST = 2

        private val STATS =
            listOf("stabatt", "slashatt", "crushatt", "magicatt", "rangeatt") +
                listOf("stabdef", "slashdef", "crushdef", "rangedef", "magicdef") +
                listOf("meleestrength", "rangestrength", "prayer")

        private val wornComponents =
            mapOf(
                Wearpos.Hat to "wornitems:slot0",
                Wearpos.Torso to "wornitems:slot4",
                Wearpos.LeftHand to "wornitems:slot5",
                Wearpos.Legs to "wornitems:slot7",
                Wearpos.Hands to "wornitems:slot9",
                Wearpos.Feet to "wornitems:slot10",
            )

        /** Tome of fire, tome of water, tome of earth and devil's element. */
        private val FREE_RUNE_SHIELDS = listOf(20_714, 25_574, 30_064, 30_371)

        private val LUMBRIDGE = CoordGrid(3222, 3218, 0)
        private val VARROCK = CoordGrid(3188, 3425, 0)
        private val EDGEVILLE = CoordGrid(3087, 3510, 0)
        private val WILDERNESS = CoordGrid(3087, 3535, 0)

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
