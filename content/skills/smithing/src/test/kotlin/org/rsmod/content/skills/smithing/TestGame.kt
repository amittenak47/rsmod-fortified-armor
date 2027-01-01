@file:OptIn(InternalApi::class)

package org.rsmod.content.skills.smithing

import com.google.inject.AbstractModule
import com.google.inject.Guice
import com.google.inject.Injector
import com.google.inject.Scopes
import java.lang.reflect.Field
import net.rsprot.protocol.game.incoming.buttons.If3Button
import net.rsprot.protocol.game.incoming.buttons.IfButtonT
import net.rsprot.protocol.game.incoming.resumed.ResumePauseButton
import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import net.rsprot.protocol.util.CombinedId
import org.rsmod.annotations.InternalApi
import org.rsmod.api.area.checker.AreaChecker
import org.rsmod.api.combat.commons.magic.MagicSpell
import org.rsmod.api.combat.commons.magic.MagicSpellType
import org.rsmod.api.combat.commons.magic.Spellbook
import org.rsmod.api.config.refs.BaseCategories
import org.rsmod.api.config.refs.BaseComponents
import org.rsmod.api.config.refs.BaseContent
import org.rsmod.api.config.refs.BaseInterfaces
import org.rsmod.api.config.refs.BaseObjs
import org.rsmod.api.config.refs.BaseQueues
import org.rsmod.api.config.refs.BaseStats
import org.rsmod.api.config.refs.BaseSynths
import org.rsmod.api.config.refs.categories
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.enums
import org.rsmod.api.config.refs.headbars
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.stats
import org.rsmod.api.config.refs.varbits
import org.rsmod.api.config.refs.varps
import org.rsmod.api.game.process.player.PlayerQueueProcessor
import org.rsmod.api.inv.HeldOpScript
import org.rsmod.api.inv.HeldUOpScript
import org.rsmod.api.invtx.InvTransactionsScript
import org.rsmod.api.market.MarketPrices
import org.rsmod.api.net.rsprot.handlers.If3ButtonHandler
import org.rsmod.api.net.rsprot.handlers.IfButtonTHandler
import org.rsmod.api.net.rsprot.handlers.ResumePauseButtonHandler
import org.rsmod.api.player.dialogue.align.TextAlignment
import org.rsmod.api.player.events.PlayerTimerEvent
import org.rsmod.api.player.hit.processor.DamageOnlyPlayerHitProcessor
import org.rsmod.api.player.hit.processor.InstantPlayerHitProcessor
import org.rsmod.api.player.interact.LocInteractions
import org.rsmod.api.player.interact.LocUInteractions
import org.rsmod.api.player.interact.NpcInteractions
import org.rsmod.api.player.interact.PlayerInteractions
import org.rsmod.api.player.interact.WornInteractions
import org.rsmod.api.player.music.MusicPlayer
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.protect.ProtectedAccessLauncher
import org.rsmod.api.player.protect.clearPendingAction
import org.rsmod.api.player.ui.closeSubs
import org.rsmod.api.player.ui.ifOpenOverlay
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.random.GameRandom
import org.rsmod.api.registry.zone.ZoneUpdateMap
import org.rsmod.api.spells.MagicSpellRegistry
import org.rsmod.api.spells.runes.combo.ComboRuneRepository
import org.rsmod.api.spells.runes.compact.CompactRuneRepository
import org.rsmod.api.spells.runes.fake.FakeRuneRepository
import org.rsmod.api.spells.runes.staves.StaffSubstituteRepository
import org.rsmod.api.spells.runes.subs.RuneSubstituteRepository
import org.rsmod.api.spells.runes.unlimited.UnlimitedRuneRepository
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.api.testing.factory.invFactory
import org.rsmod.api.testing.factory.locTypeFactory
import org.rsmod.api.testing.factory.objTypeFactory
import org.rsmod.api.testing.factory.playerFactory
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.updater.FortifiedObjPacker
import org.rsmod.content.skills.smithing.configs.PlateClientScripts
import org.rsmod.content.skills.smithing.configs.ShardObjBuilds
import org.rsmod.content.skills.smithing.configs.ShardObjs
import org.rsmod.content.skills.smithing.configs.SmithingQueues
import org.rsmod.content.skills.smithing.configs.SmithingSeqs
import org.rsmod.content.skills.smithing.configs.SmithingSpotanims
import org.rsmod.content.skills.smithing.configs.SmithingSynths
import org.rsmod.content.skills.smithing.configs.SmithingTimers
import org.rsmod.content.skills.smithing.configs.SmithingVarBits
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.content.skills.smithing.scripts.EnchantPlateScript
import org.rsmod.content.skills.smithing.scripts.FortifyArmorScript
import org.rsmod.content.skills.smithing.scripts.MysticFabricScript
import org.rsmod.content.skills.smithing.scripts.ShardScript
import org.rsmod.events.EventBus
import org.rsmod.game.cheat.CheatCommandMap
import org.rsmod.game.client.Client
import org.rsmod.game.entity.NpcList
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.PlayerList
import org.rsmod.game.enums.EnumTypeMapResolver
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.loc.LocEntity
import org.rsmod.game.loc.LocInfo
import org.rsmod.game.queue.EngineQueueCache
import org.rsmod.game.type.TypeResolver
import org.rsmod.game.type.comp.ComponentType
import org.rsmod.game.type.comp.ComponentTypeBuilder
import org.rsmod.game.type.comp.ComponentTypeList
import org.rsmod.game.type.content.ContentGroupType
import org.rsmod.game.type.enums.EnumTypeBuilder
import org.rsmod.game.type.enums.EnumTypeList
import org.rsmod.game.type.enums.UnpackedEnumType
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.interf.InterfaceTypeList
import org.rsmod.game.type.inv.InvTypeList
import org.rsmod.game.type.loc.LocTypeList
import org.rsmod.game.type.npc.NpcTypeList
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.param.ParamType
import org.rsmod.game.type.proj.ProjAnimTypeList
import org.rsmod.game.type.seq.SeqTypeList
import org.rsmod.game.type.stat.StatType
import org.rsmod.game.type.util.ParamMap
import org.rsmod.game.type.varbit.VarBitType
import org.rsmod.game.type.varbit.VarBitTypeList
import org.rsmod.game.type.varp.VarpTypeBuilder
import org.rsmod.game.type.varp.VarpTypeList
import org.rsmod.game.ui.Component
import org.rsmod.map.CoordGrid
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext
import org.rsmod.routefinder.collision.CollisionFlagMap

/**
 * The real scripts, packet handlers and queues of the server around one player, without the game
 * cache. Everything that would come from the cache (e.g., which worn slot belongs to which part of
 * the worn equipment tab) is filled in by hand here.
 */
internal class TestGame {
    val random = TestRolls()
    val client = RecordingClient()

    private val injector: Injector = Guice.createInjector(TestModule(random))
    private val eventBus: EventBus = injector.getInstance(EventBus::class.java)
    private val queues = injector.getInstance(PlayerQueueProcessor::class.java)

    private val invItems = Component(components.inv_items.packed)

    val player: Player = createPlayer()

    init {
        setUpMagic()
        val context = ScriptContext(eventBus, CheatCommandMap(), EngineQueueCache())
        val scripts: List<Class<out PluginScript>> =
            listOf(
                InvTransactionsScript::class.java,
                HeldOpScript::class.java,
                HeldUOpScript::class.java,
                ShardScript::class.java,
                EnchantPlateScript::class.java,
                FortifyArmorScript::class.java,
                MysticFabricScript::class.java,
            )
        for (script in scripts) {
            with(injector.getInstance(script)) { context.startup() }
        }
        logIn(player)
    }

    fun createPlayer(): Player =
        playerFactory.create {
            this.client = this@TestGame.client
            this.coords = CoordGrid(3222, 3218, 0)
            this.inv = invFactory.createInv()
            this.worn = invFactory.createWorn()
            this.invMap.backing[inv.type.id] = inv
            this.invMap.backing[worn.type.id] = worn
            this.statMap.setBaseLevel(stats.hitpoints, 99)
            this.statMap.setCurrentLevel(stats.hitpoints, 99)
            this.statMap.setBaseLevel(stats.smithing, 99)
            this.statMap.setCurrentLevel(stats.smithing, 99)
        }

    /** Opens the tabs that are always open, and sends the same item events as the server does. */
    fun logIn(player: Player) {
        player.ifOpenOverlay(interfaces.inventory, components.toplevel_target_side3, eventBus)
        player.ifOpenOverlay(interfaces.wornitems, components.toplevel_target_side4, eventBus)
        player.ifOpenOverlay(interfaces.magic_spellbook, components.toplevel_target_side6, eventBus)
        player.ifSetEvents(
            components.inv_items,
            player.inv.indices,
            IfEvent.Op2,
            IfEvent.TgtCom,
            IfEvent.TgtInv,
            IfEvent.TgtLoc,
            IfEvent.Target,
        )
    }

    /**
     * Clicks on the obj in [slot] of the inventory, which picks its first option.
     *
     * @param wait how long to wait first. By default there is enough time to fit the last plate.
     */
    fun clickHeld(slot: Int, wait: Int = ShardRecipe.CYCLES_PER_FITTING) {
        cycle(wait)
        val obj = player.inv[slot]?.id ?: -1
        val message = If3Button(CombinedId(invItems.packed), slot, obj, op = 2)
        get(If3ButtonHandler::class.java).handle(player, message)
    }

    /**
     * Selects the obj in [slot] of the inventory and clicks on a part of the worn equipment tab.
     *
     * @param wait how long to wait first. By default there is enough time to fit the last plate.
     */
    fun useOnWorn(slot: Int, wearpos: Wearpos, wait: Int = ShardRecipe.CYCLES_PER_FITTING) {
        cycle(wait)
        val target = Component(wornComponents.getValue(wearpos).packed)
        clickTarget(invItems, slot, checkNotNull(player.inv[slot]).id, target, -1, -1)
    }

    /** Picks the option of worn armor that takes a plate off. */
    fun takeOffWorn(wearpos: Wearpos, wait: Int = ShardRecipe.CYCLES_PER_FITTING) {
        cycle(wait)
        access {
            get(WornInteractions::class.java).interact(this, worn, wearpos.slot, IfButtonOp.Op9)
        }
    }

    /** Selects the obj in [slot] of the inventory and clicks on the obj in the [target] slot. */
    fun useOnHeld(slot: Int, target: Int) {
        val selected = checkNotNull(player.inv[slot]).id
        clickTarget(invItems, slot, selected, invItems, target, checkNotNull(player.inv[target]).id)
    }

    /** Selects the enchant spell of [gem] and clicks on the obj in [slot] of the inventory. */
    fun castOnInv(gem: StudGem, slot: Int) {
        val spell = Component(enchantSpells.getValue(gem.enchantSpell.id).component.packed)
        clickTarget(spell, -1, -1, invItems, slot, checkNotNull(player.inv[slot]).id)
    }

    private fun clickTarget(
        selected: Component,
        selectedSub: Int,
        selectedObj: Int,
        target: Component,
        targetSub: Int,
        targetObj: Int,
    ) {
        val message =
            IfButtonT(
                CombinedId(selected.packed),
                selectedSub,
                selectedObj,
                CombinedId(target.packed),
                targetSub,
                targetObj,
            )
        get(IfButtonTHandler::class.java).handle(player, message)
    }

    /** Uses the obj in [slot] of the inventory on a loc that the player is standing next to. */
    fun useOnLoc(group: ContentGroupType, slot: Int) {
        val type = locTypeFactory.create(1) { this.contentGroup = group.id }
        val info = LocInfo(layer = 2, coords = CoordGrid(0), entity = LocEntity(1, 10, 0))
        val loc = BoundLocInfo(info, type)
        val obj = objTypes[checkNotNull(player.inv[slot])]
        access {
            get(LocUInteractions::class.java).interactOp(this, loc, loc, type, obj, inv, slot)
        }
    }

    /** Puts the player on [coords] and lets the server notice that. */
    fun moveTo(coords: CoordGrid) {
        player.coords = coords
        eventBus.publish(PlayerTimerEvent.Soft(player, SmithingTimers.wilderness_check.id))
    }

    /** How many pieces of metal were sent flying so far. */
    fun flyingPieces(): Int = get(ZoneUpdateMap::class.java).updatedZones.values.sumOf { it.size }

    /** Clicks on an [option] of the open "make" menu while [count] is the selected amount. */
    fun pickInMenu(option: Char, count: Int) {
        val button = CombinedId(TestSymbols.components.getValue("skillmulti:$option"))
        get(ResumePauseButtonHandler::class.java).handle(player, ResumePauseButton(button, count))
    }

    /** Clicks on "Yes" or "No" when the player is asked if an obj can be destroyed. */
    fun answerDestroy(yes: Boolean) {
        val button = CombinedId(components.confirmdestroy_pbutton.packed)
        val choice = ResumePauseButton(button, if (yes) 1 else 0)
        get(ResumePauseButtonHandler::class.java).handle(player, choice)
    }

    fun closeMenu() {
        player.clearPendingAction(eventBus)
    }

    /** The messages in the chatbox. */
    fun messages(): List<String> = client.sent.filterIsInstance<MessageGame>().map { it.message }

    /** The numbers that were written on the worn equipment tab, with their colours. */
    fun shownNumbers(): List<Pair<String, Int>> =
        client.sent
            .filterIsInstance<RunClientScript>()
            .filter { it.id == PlateClientScripts.WORN_TEXT }
            .map { it.values[2] as String to it.values[1] as Int }

    fun <T : Any> get(type: Class<T>): T = injector.getInstance(type)

    fun access(block: suspend ProtectedAccess.() -> Unit) {
        val launched = get(ProtectedAccessLauncher::class.java).launch(player, block = block)
        check(launched) { "Player is busy." }
    }

    /** Runs the parts of the server's main loop that matter here, in the same order. */
    fun cycle(count: Int = 1) {
        repeat(count) {
            player.currentMapClock++
            player.processedMapClock = player.currentMapClock
            if (player.isNotDelayed) {
                player.advanceActiveCoroutine()
            }
            for (target in player.ui.closeQueue.intIterator()) {
                player.closeSubs(Component(target), eventBus)
            }
            player.ui.closeQueue.clear()
            queues.process(player)
        }
    }

    private fun setUpMagic() {
        setField(get(MagicSpellRegistry::class.java), "objSpells", enchantSpells)
        setField(get(ComboRuneRepository::class.java), "combos", emptyMap<Int, Any>())
        setField(get(ComboRuneRepository::class.java), "comboRunes", emptyList<Any>())
        setField(get(CompactRuneRepository::class.java), "compactIds", emptyMap<Int, Int>())
        setField(get(CompactRuneRepository::class.java), "reverseLookup", emptyMap<Int, Any>())
        setField(get(FakeRuneRepository::class.java), "fakes", emptyMap<Int, Any>())
        setField(get(StaffSubstituteRepository::class.java), "subs", emptyMap<Int, Any>())
        setField(get(RuneSubstituteRepository::class.java), "subs", emptyMap<Int, Any>())
        val fireStaff = mapOf(objs.fire_rune.id to setOf(STAFF_OF_FIRE))
        setField(get(UnlimitedRuneRepository::class.java), "highPriority", fireStaff)
        setField(get(UnlimitedRuneRepository::class.java), "lowPriority", emptyMap<Int, Any>())
    }

    private fun setField(target: Any, name: String, value: Any) {
        val field: Field = target.javaClass.getDeclaredField(name)
        field.isAccessible = true
        field.set(target, value)
    }

    private class TestModule(private val random: GameRandom) : AbstractModule() {
        @Suppress("UNCHECKED_CAST")
        override fun configure() {
            val enumTypes =
                EnumTypeList(mapOf(WORN_TAB_ENUM to wornTabEnum() as UnpackedEnumType<Any, Any>))
            bind(EventBus::class.java).`in`(Scopes.SINGLETON)
            bind(MagicSpellRegistry::class.java).`in`(Scopes.SINGLETON)
            bind(ComboRuneRepository::class.java).`in`(Scopes.SINGLETON)
            bind(CompactRuneRepository::class.java).`in`(Scopes.SINGLETON)
            bind(FakeRuneRepository::class.java).`in`(Scopes.SINGLETON)
            bind(StaffSubstituteRepository::class.java).`in`(Scopes.SINGLETON)
            bind(RuneSubstituteRepository::class.java).`in`(Scopes.SINGLETON)
            bind(UnlimitedRuneRepository::class.java).`in`(Scopes.SINGLETON)
            bind(ZoneUpdateMap::class.java).`in`(Scopes.SINGLETON)
            bind(ProjAnimTypeList::class.java).toInstance(ProjAnimTypeList(mutableMapOf()))
            bind(GameRandom::class.java).toInstance(random)
            bind(NpcList::class.java).toInstance(NpcList())
            bind(PlayerList::class.java).toInstance(PlayerList())
            bind(CollisionFlagMap::class.java).toInstance(CollisionFlagMap())
            bind(ObjTypeList::class.java).toInstance(objTypes)
            bind(ComponentTypeList::class.java).toInstance(componentTypes)
            bind(InterfaceTypeList::class.java)
                .toInstance(InterfaceTypeList.from(componentTypes.values))
            bind(EnumTypeMapResolver::class.java).toInstance(EnumTypeMapResolver(enumTypes))
            bind(InvTypeList::class.java).toInstance(InvTypeList(mutableMapOf()))
            bind(LocTypeList::class.java).toInstance(LocTypeList(mutableMapOf()))
            bind(NpcTypeList::class.java).toInstance(NpcTypeList(emptyMap()))
            bind(SeqTypeList::class.java).toInstance(SeqTypeList(mutableMapOf()))
            bind(MarketPrices::class.java)
                .toInstance(
                    object : MarketPrices {
                        override fun get(type: UnpackedObjType): Int? = null
                    }
                )
            bind(InstantPlayerHitProcessor::class.java).toInstance(DamageOnlyPlayerHitProcessor())
            // These are not used by anything in the tests.
            bindUnused(AreaChecker::class.java)
            bindUnused(TextAlignment::class.java)
            bind(VarpTypeList::class.java).toInstance(VarpTypeList(mutableMapOf()))
            bind(VarBitTypeList::class.java).toInstance(VarBitTypeList(mutableMapOf()))
            bindUnused(LocInteractions::class.java)
            bindUnused(NpcInteractions::class.java)
            bindUnused(PlayerInteractions::class.java)
            bind(XpModifiers::class.java).toInstance(XpModifiers(emptySet()))
            bindUnused(MusicPlayer::class.java)
        }

        /** Creates the object without calling its constructor, so that it needs nothing else. */
        private fun <T : Any> bindUnused(type: Class<T>) {
            val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe")
            unsafe.isAccessible = true
            val allocate = unsafe.type.getMethod("allocateInstance", Class::class.java)
            bind(type).toInstance(type.cast(allocate.invoke(unsafe.get(null), type)))
        }
    }

    companion object {
        const val PLATEBODY: Int = 1127
        const val PLATELEGS: Int = 1079
        const val KITESHIELD: Int = 1201
        const val FULL_HELM: Int = 1163
        const val BOOTS: Int = 4131
        const val DEFENDER: Int = 8850
        const val AMULET: Int = 1704
        const val STAFF_OF_FIRE: Int = 1387

        /** These have the names that they have in the game, because the colour is read from it. */
        const val GREEN_DHIDE: Int = 1135
        const val BLUE_DHIDE: Int = 2499
        const val RED_DHIDE: Int = 2501
        const val BLACK_DHIDE: Int = 2503
        const val OTHER_RANGED: Int = 11_828
        const val MYSTIC_TOP: Int = 4091

        /** Something without any attack or defence bonuses. */
        const val CLOTHING: Int = 1005

        // The ids of these params.
        private const val MAGIC_ATTACK = 3
        private const val RANGED_ATTACK = 4
        private const val SLASH_DEFENCE = 6

        /** The order of the parts of the worn equipment tab, with the slot that each one is for. */
        val wornComponents: Map<Wearpos, ComponentType> by lazy {
            mapOf(
                Wearpos.Hat to component("wornitems:slot0"),
                Wearpos.Back to component("wornitems:slot1"),
                Wearpos.Front to component("wornitems:slot2"),
                Wearpos.RightHand to component("wornitems:slot3"),
                Wearpos.Torso to component("wornitems:slot4"),
                Wearpos.LeftHand to component("wornitems:slot5"),
                Wearpos.Legs to component("wornitems:slot7"),
                Wearpos.Hands to component("wornitems:slot9"),
                Wearpos.Feet to component("wornitems:slot10"),
                Wearpos.Ring to component("wornitems:slot12"),
                Wearpos.Quiver to component("wornitems:slot13"),
            )
        }

        /** The normal costs, levels and xp of the five spells. */
        val enchantSpells: Map<Int, MagicSpell> by lazy {
            val water = objs.water_rune
            val air = objs.air_rune
            val fire = objs.fire_rune
            val earth = objs.earth_rune
            val spells =
                listOf(
                    spell(1, StudGem.Sapphire, level = 7, xp = 17.5, water to 1),
                    spell(2, StudGem.Emerald, level = 27, xp = 37.0, air to 3),
                    spell(3, StudGem.Ruby, level = 49, xp = 59.0, fire to 5),
                    spell(4, StudGem.Diamond, level = 57, xp = 67.0, earth to 10),
                    spell(5, StudGem.Dragonstone, level = 68, xp = 78.0, earth to 15, water to 15),
                )
            spells.associateBy { it.obj.id }
        }

        private fun spell(
            number: Int,
            gem: StudGem,
            level: Int,
            xp: Double,
            vararg runes: Pair<ObjType, Int>,
        ): MagicSpell {
            val component = component("magic_spellbook:enchant_$number")
            val reqs = (runes.toList() + (TestObjs.cosmic_rune to 1))
            return MagicSpell(
                obj = gem.enchantSpell,
                name = "Lvl-$number Enchant",
                component = component,
                spellbook = Spellbook.Standard,
                type = MagicSpellType.Utility,
                maxHit = 0,
                levelReq = level,
                castXp = xp,
                objReqs = reqs.map { MagicSpell.ObjRequirement(it.first, it.second, null) },
            )
        }

        private fun component(name: String, events: Int = 0) =
            ComponentTypeBuilder(name)
                .apply {
                    this.v3 = true
                    this.events = events
                }
                .build(TestSymbols.components.getValue(name))

        val componentTypes: ComponentTypeList by lazy {
            // The client and server know from the cache that these spells can target components.
            val target = IfEvent.TgtCom.bitmask.toInt()
            val names =
                listOf("inventory:items", "confirmdestroy:universe") +
                    wornComponents.values.map { it.internalNameValue } +
                    ('a'..'j').map { "skillmulti:$it" }
            val types =
                names.map { component(it) } +
                    (1..5).map { component("magic_spellbook:enchant_$it", target) }
            ComponentTypeList(types.associateBy { it.id }.toMutableMap())
        }

        val objTypes: ObjTypeList by lazy {
            val new =
                ShardMetal.entries.flatMap { metal ->
                    listOf(metal.bar, metal.unfinishedPlate, metal.fortifiedPlate) +
                        listOf(metal.blightedPlate, metal.enchantedPlate)
                }
            val stackable =
                ShardMetal.entries.map { it.shards } +
                    StudGem.entries.map { it.studs } +
                    listOf(
                        shard_objs.needle,
                        shard_objs.thread,
                        shard_objs.mystic_fabric,
                        objs.water_rune,
                        objs.air_rune,
                        objs.fire_rune,
                        objs.earth_rune,
                        TestObjs.cosmic_rune,
                    )
            val leather = FabricMaterial.entries.map { it.obj } - shard_objs.mystic_fabric
            val fabrics =
                Reinforcement.fabrics.flatMap { listOf(it.normal, it.blighted, it.enchanted) }
            val other =
                StudGem.entries.map { it.gem } + objs.chisel + objs.shears + shard_objs.hammers
            val mystic =
                MysticPiece.entries
                    .flatMap { it.objs }
                    .filter { it.id != MYSTIC_TOP }
                    .map { create(it.id, wearpos = Wearpos.Legs, bonus = MAGIC_ATTACK) }
            val types =
                (new + other + leather + fabrics).map { create(it.id) } +
                    mystic +
                    armor(GREEN_DHIDE, "Green d'hide body", RANGED_ATTACK) +
                    armor(BLUE_DHIDE, "Blue d'hide body", RANGED_ATTACK) +
                    armor(RED_DHIDE, "Red d'hide body", RANGED_ATTACK) +
                    armor(BLACK_DHIDE, "Black d'hide body", RANGED_ATTACK) +
                    armor(OTHER_RANGED, "Armadyl chestplate", RANGED_ATTACK) +
                    armor(MYSTIC_TOP, "Mystic robe top", MAGIC_ATTACK) +
                    create(CLOTHING, wearpos = Wearpos.Torso) +
                    stackable.map { create(it.id, stackable = true) } +
                    create(PLATEBODY, wearpos = Wearpos.Torso, bonus = SLASH_DEFENCE) +
                    create(PLATELEGS, wearpos = Wearpos.Legs, bonus = SLASH_DEFENCE, amount = 50) +
                    create(KITESHIELD, Wearpos.LeftHand, bonus = SLASH_DEFENCE, amount = 30) +
                    create(FULL_HELM, wearpos = Wearpos.Hat, bonus = SLASH_DEFENCE, amount = 30) +
                    create(BOOTS, wearpos = Wearpos.Feet, bonus = SLASH_DEFENCE, amount = 5) +
                    create(
                        DEFENDER,
                        wearpos = Wearpos.LeftHand,
                        category = categories.defender.id,
                        bonus = SLASH_DEFENCE,
                    ) +
                    create(AMULET, wearpos = Wearpos.Front) +
                    create(STAFF_OF_FIRE, wearpos = Wearpos.RightHand)
            ObjTypeList(types.associateBy { it.id }.toMutableMap())
        }

        private fun armor(id: Int, name: String, bonus: Int): UnpackedObjType =
            create(id, wearpos = Wearpos.Torso, bonus = bonus, name = name)

        /** @param bonus the param of the attack or defence bonus that it gives, if any. */
        private fun create(
            id: Int,
            wearpos: Wearpos? = null,
            stackable: Boolean = false,
            category: Int = -1,
            bonus: Int? = null,
            amount: Int = 10,
            name: String? = null,
        ): UnpackedObjType {
            val internal = TestSymbols.objs.entries.first { it.value == id }.key
            return objTypeFactory.create(id) {
                this.internal = internal
                this.name = name ?: internal
                this.paramMap = bonus?.let { ParamMap(mapOf(it to amount), mapOf(it to amount)) }
                this.iop[0] = builtOptions[internal]
                this.stackable = stackable
                this.wearpos1 = wearpos?.slot ?: -1
                this.category = category
            }
        }

        private fun wornTabEnum(): UnpackedEnumType<*, *> {
            val builder = EnumTypeBuilder(Int::class, ComponentType::class, "test")
            builder.keyCharId = 'i'
            builder.valCharId = 'I'
            builder.typedMap = wornComponents.entries.associate { it.key.slot to it.value }
            return checkNotNull(builder.build(WORN_TAB_ENUM))
        }

        private fun setParamDefaults() {
            val numbers: List<ParamType<Int>> =
                listOf(
                    params.attack_stab,
                    params.attack_slash,
                    params.attack_crush,
                    params.attack_magic,
                    params.attack_ranged,
                    params.defence_stab,
                    params.defence_slash,
                    params.defence_crush,
                    params.defence_ranged,
                    params.defence_magic,
                    params.melee_strength,
                    params.ranged_strength,
                    params.additive_ranged_strength,
                    params.magic_damage,
                    params.item_prayer_bonus,
                    params.bonus_undead_buff,
                    params.bonus_slayer_buff,
                )
            numbers.forEach { TypeResolver.setDefault(it, 0) }
            TypeResolver.setDefault(params.bonus_undead_meleeonly, false)
            TypeResolver.setDefault(params.bonus_slayer_meleeonly, false)
        }

        /** Which bits a varbit uses is only in the cache, so each gets a varp of its own here. */
        private fun setVarbitBits() {
            val types = TestSymbols.typesOf(varbits) + TestSymbols.typesOf(SmithingVarBits)
            for (varbit in types.filterIsInstance<VarBitType>()) {
                val id = FIRST_VARBIT_VARP + varbit.id
                TypeResolver[varbit] = VarpTypeBuilder("varbit_$id").build(id)
                TypeResolver[varbit] = 0..15
            }
        }

        /** The first option of the new objs, which is the one that a normal click on them picks. */
        private val builtOptions: Map<String, String?> by lazy {
            TestObjs.built().associate { it.internalNameValue to it.iop[0] }
        }

        private const val FIRST_VARBIT_VARP = 100_000

        private const val WORN_TAB_ENUM = 1

        init {
            TestSymbols.resolve(BaseObjs, TestSymbols.objs)
            TestSymbols.resolve(TestObjs, TestSymbols.objs)
            TestSymbols.resolve(ShardObjs, TestSymbols.objs)
            TestSymbols.resolve(BaseComponents, TestSymbols.components)
            TestSymbols.resolve(BaseInterfaces, TestSymbols.read("interface"))
            TestSymbols.resolve(BaseContent, TestSymbols.read("content"))
            TestSymbols.resolve(BaseCategories, TestSymbols.read("category"))
            TestSymbols.resolve(BaseQueues, TestSymbols.read("queue"))
            TestSymbols.resolve(SmithingQueues, TestSymbols.read("queue"))
            TestSymbols.resolve(BaseStats, TestSymbols.read("stat"))
            TestSymbols.resolve(BaseSynths, TestSymbols.read("synth"))
            TestSymbols.resolve(SmithingSynths, TestSymbols.read("synth"))
            TestSymbols.resolve(SmithingSeqs, TestSymbols.read("seq"))
            TestSymbols.resolve(SmithingSpotanims, TestSymbols.read("spotanim"))
            TestSymbols.resolve(SmithingTimers, TestSymbols.read("timer"))
            TestSymbols.resolve(SmithingVarBits, TestSymbols.read("varbit"))
            TestSymbols.resolve(varps, TestSymbols.read("varp"))
            TestSymbols.resolve(varbits, TestSymbols.read("varbit"))
            TestSymbols.resolve(params, TestSymbols.read("param"))
            TestSymbols.resolve(headbars, TestSymbols.read("headbar"))
            TypeResolver[enums.equipment_tab_to_slots_map] = WORN_TAB_ENUM
            setParamDefaults()
            setVarbitBits()
            for (stat in TestSymbols.typesOf(BaseStats).filterIsInstance<StatType>()) {
                TypeResolver.setMaxLevel(stat, 99)
                TypeResolver.setDisplayName(stat, stat.internalNameValue)
            }
            TypeResolver.setSegments(headbars.health_30, 30)
            FortifiedObjs.load(objTypes.values + FortifiedObjPacker.createCopies(objTypes))
        }
    }
}

internal object TestObjs : ObjReferences() {
    val cosmic_rune = find("cosmicrune")

    /** The new objs. The list is not visible to other modules, so this is the only way to it. */
    fun built(): List<UnpackedObjType> {
        val list = ShardObjBuilds.javaClass.getMethod("getCache").invoke(ShardObjBuilds)
        return (list as List<*>).filterIsInstance<UnpackedObjType>()
    }
}

/** Returns whatever the test asks for, and `0` by default. */
internal class TestRolls : GameRandom {
    var next: (maxExclusive: Int) -> Int = { 0 }

    var nextDouble: () -> Double = { 0.0 }

    override fun of(maxExclusive: Int): Int = next(maxExclusive)

    override fun of(minInclusive: Int, maxInclusive: Int): Int =
        minInclusive + next(maxInclusive - minInclusive + 1)

    override fun randomDouble(): Double = nextDouble()
}

/** Keeps everything that is sent to the player's client. */
internal class RecordingClient : Client<Any, Any> {
    val sent = mutableListOf<Any>()

    override fun close() {}

    override fun write(message: Any) {
        sent += message
    }

    override fun read(player: Player) {}

    override fun flush() {}

    override fun flushHighPriority() {}

    override fun unregister(service: Any, player: Player) {}
}
