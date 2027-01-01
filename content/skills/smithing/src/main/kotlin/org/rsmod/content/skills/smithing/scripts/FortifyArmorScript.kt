package org.rsmod.content.skills.smithing.scripts

import jakarta.inject.Inject
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.enums
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.invtx.invAdd
import org.rsmod.api.player.Wilderness
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.events.FortifyEvents
import org.rsmod.api.player.events.PlayerAttackedEvent
import org.rsmod.api.player.output.UpdateInventory.resendSlot
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.runClientScript
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.protect.ProtectedAccessLauncher
import org.rsmod.api.player.protect.clearPendingAction
import org.rsmod.api.player.ui.IfOverlayButtonT
import org.rsmod.api.player.ui.WornTabIcon
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.player.vars.boolVarBit
import org.rsmod.api.random.GameRandom
import org.rsmod.api.repo.world.WorldRepository
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onIfOpen
import org.rsmod.api.script.onIfOverlayButtonT
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.api.script.onPlayerSoftTimer
import org.rsmod.api.script.onProtectedEvent
import org.rsmod.content.skills.smithing.ArmorFortifying
import org.rsmod.content.skills.smithing.PlateBurst
import org.rsmod.content.skills.smithing.Reinforcement
import org.rsmod.content.skills.smithing.ShardRecipe
import org.rsmod.content.skills.smithing.configs.PlateClientScripts
import org.rsmod.content.skills.smithing.configs.smithing_spotanims
import org.rsmod.content.skills.smithing.configs.smithing_synths
import org.rsmod.content.skills.smithing.configs.smithing_timers
import org.rsmod.content.skills.smithing.configs.smithing_varbits
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.enums.EnumTypeMapResolver
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.inv.isType
import org.rsmod.game.type.comp.ComponentType
import org.rsmod.game.type.comp.ComponentTypeList
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Putting plates and metal fabric on armor, the "+N" shown on it in the worn equipment tab, and the
 * chance for attacks to break them off again.
 *
 * There are three ways to put one on:
 * - The option `Fortify` of armor that is worn or in the inventory.
 * - Using the plate on armor in the inventory or in the worn equipment tab.
 * - Using the plate on the icon of the worn equipment tab, and then clicking on the armor. The
 *   client drops the selected obj when the icon is clicked, so the server has to remember it.
 */
class FortifyArmorScript
@Inject
constructor(
    private val eventBus: EventBus,
    private val objTypes: ObjTypeList,
    private val componentTypes: ComponentTypeList,
    private val enumResolver: EnumTypeMapResolver,
    private val protectedAccess: ProtectedAccessLauncher,
    private val random: GameRandom,
    private val world: WorldRepository,
) : PluginScript() {
    private var Player.insideWilderness by boolVarBit(smithing_varbits.inside_wilderness)

    private lateinit var wornComponents: Map<Wearpos, ComponentType>

    override fun ScriptContext.startup() {
        wornComponents = loadWornComponents()
        for ((wearpos, component) in wornComponents) {
            onIfOverlayButtonT(components.inv_items, component) { useOnWorn(wearpos) }
        }
        for (icon in WornTabIcon.all) {
            onIfOverlayButtonT(components.inv_items, icon) { useOnWornTabIcon() }
        }
        for (reinforcement in Reinforcement.entries) {
            for (obj in reinforcement.kinds) {
                onOpHeldU(obj) { useOnHeld(it.first, it.firstSlot, it.secondSlot) }
            }
        }
        onProtectedEvent<FortifyEvents.Fortify>(0) { fortify(it.inventory, it.slot) }
        onProtectedEvent<FortifyEvents.FortifyWithPicked>(0) { useOn(it.inventory, it.slot) }
        onProtectedEvent<FortifyEvents.Unfortify>(0) { player.takeOffPlate(it.inventory, it.slot) }
        onIfOpen(interfaces.wornitems) { player.openWornTab() }
        onWearposChange { player.changeWorn(wearpos) }
        onEvent<PlayerAttackedEvent> { player.rollShatter() }
        onPlayerLogin { player.softTimer(smithing_timers.wilderness_check, cycles = 1) }
        onPlayerSoftTimer(smithing_timers.wilderness_check) {
            player.checkWilderness()
            player.checkPickedPlate()
        }
    }

    private fun loadWornComponents(): Map<Wearpos, ComponentType> {
        val resolver = enumResolver[enums.equipment_tab_to_slots_map]
        return resolver.associate { checkNotNull(Wearpos[it.key]) to checkNotNull(it.value) }
    }

    private fun Player.openWornTab() {
        for ((wearpos, component) in wornComponents) {
            // Setting events replaces the ones that the component starts out with, so its own
            // options (e.g., `Remove`) have to be sent again.
            val options = wornOptions.filter { componentTypes[component].hasEvent(it) }
            ifSetEvents(component, -1..-1, *options.toTypedArray(), IfEvent.Target)
        }
        WornTabIcon.setEvents(this)
        FortifiedArmor.fortifiedWearpos(worn).forEach { showFortifications(it) }
    }

    /** Blighted plates start or stop working when the player crosses the border. */
    private fun Player.checkWilderness() {
        val inside = coords in Wilderness
        if (inside == insideWilderness) {
            return
        }
        insideWilderness = inside
        val fortified = FortifiedArmor.fortifiedWearpos(worn)
        val plates = fortified.flatMap { FortifiedArmor.fortifications(worn[it.slot], it) }
        val blighted = plates.filter(Fortification::isBlighted)
        if (blighted.isEmpty()) {
            return
        }
        fortified.forEach { showFortifications(it) }
        val name = FortifiedArmor.pluralName(blighted)
        mes(
            if (inside) {
                "You enter the Wilderness, and your blighted $name start to work."
            } else {
                "You leave the Wilderness, and your blighted $name stop working."
            }
        )
    }

    private fun Player.changeWorn(wearpos: Wearpos) {
        if (!FortifiedArmor.isArmor(wearpos)) {
            return
        }
        refreshFortifications(wearpos)
        val inWilderness = coords in Wilderness
        val fortified = FortifiedArmor.workingWearpos(worn, inWilderness)
        val ignored = fortified - FortifiedArmor.activeWearpos(worn, inWilderness).toSet()
        // Only when fortified armor was put on, and not when something was taken off.
        if (wearpos in fortified && ignored.isNotEmpty()) {
            val names = ignored.mapNotNull { worn[it.slot] }.joinToString { nameOf(it) }
            val plates = ignored.flatMap { FortifiedArmor.fortifications(worn[it.slot], it) }
            mes(
                "Only ${FortifiedArmor.MAX_PIECES} fortified pieces of armor count at a time. " +
                    "The ${FortifiedArmor.pluralName(plates)} on these do nothing now: $names."
            )
        }
    }

    /** Shows the other pieces again as well, because which ones count can change. */
    private fun Player.refreshFortifications(changed: Wearpos) {
        val others = FortifiedArmor.fortifiedWearpos(worn) - changed
        others.forEach { showFortifications(it) }
        showFortifications(changed)
        eventBus.publish(PlatesChangedEvent(this))
    }

    /**
     * Shows the defence that the working plates add up to, in another colour if any is enchanted.
     * If none of them do anything at the moment then it is the defence that they would have.
     */
    private fun Player.showFortifications(wearpos: Wearpos) {
        val component = wornComponents[wearpos] ?: return
        val armor = worn[wearpos.slot]
        val inWilderness = coords in Wilderness
        val fortifications = FortifiedArmor.fortifications(armor, wearpos)
        val working = FortifiedArmor.workingFortifications(armor, wearpos, inWilderness)
        val shown = working.ifEmpty { fortifications }
        val fortified = fortifications.isNotEmpty()
        val text = if (fortified) "+${FortifiedArmor.defenceText(shown)}" else ""
        val active = wearpos in FortifiedArmor.activeWearpos(worn, inWilderness)
        val colour =
            when {
                fortified && !active -> IGNORED_COLOUR
                shown.any(Fortification::isEnchanted) -> ENCHANTED_COLOUR
                else -> NORMAL_COLOUR
            }
        runClientScript(PlateClientScripts.WORN_TEXT, component.packed, colour, text)
    }

    private fun Player.rollShatter() {
        val shattered = ArmorFortifying.rollShatter(worn, coords in Wilderness, random) ?: return
        worn[shattered.wearpos.slot] = shattered.armor
        rebuildAppearance()
        refreshFortifications(shattered.wearpos)
        val armorName = nameOf(shattered.armor)
        val isWoven = shattered.broken.isWoven
        if (shattered.remaining.isEmpty()) {
            PlateBurst.pieces(coords, PlateBurst.ALL).forEach(world::projAnim)
            spotanim(smithing_spotanims.burst, height = BURST_HEIGHT)
            spotanim(smithing_spotanims.blast, height = BLAST_HEIGHT, slot = BLAST_SLOT)
            soundSynth(smithing_synths.burst)
            soundSynth(smithing_synths.blast)
            val last = if (isWoven) "layer of fabric" else "plate"
            mes("The last $last on your $armorName bursts into shrapnel!")
        } else {
            PlateBurst.pieces(coords, PlateBurst.FEW).forEach(world::projAnim)
            soundSynth(smithing_synths.shatter)
            val left = FortifiedArmor.countText(shattered.remaining)
            val event =
                if (isWoven) {
                    "A layer of fabric on your $armorName tears off!"
                } else {
                    "A plate on your $armorName shatters!"
                }
            mes("$event It has $left left.")
        }
    }

    private fun IfOverlayButtonT.useOnWorn(wearpos: Wearpos) {
        val selectedObj = this.selectedObj ?: return resendSlot(player.inv, 0)
        if (player.isDelayed) {
            return resendSlot(player.inv, 0)
        }
        player.clearPendingAction(eventBus)
        player.resetFaceEntity()
        if (player.isAccessProtected) {
            resendSlot(player.inv, 0)
            return
        }
        protectedAccess.launch(player) { useOn(selectedObj, selectedSlot, worn, wearpos.slot) }
    }

    /** Opens the tab like a normal click on the icon does, and remembers the plate. */
    private fun IfOverlayButtonT.useOnWornTabIcon() {
        WornTabIcon.openTab(player)
        player.dropPickedPlate()
        val selectedObj = this.selectedObj ?: return
        val isPlate = Reinforcement.of(selectedObj) != null
        if (!isPlate || !player.inv[selectedSlot].isType(selectedObj)) {
            return
        }
        player.pickedPlateSlot = selectedSlot
        player.pickedPlateDelay = player.currentMapClock + CYCLES_PER_PICK
        player.showClickOption(FortifiedObjs.FORTIFY)
        player.mes("Click on the armor to put your ${selectedObj.name} on.")
    }

    private fun Player.checkPickedPlate() {
        if (pickedPlateSlot != -1 && pickedPlateDelay <= currentMapClock) {
            dropPickedPlate()
        }
    }

    private fun Player.dropPickedPlate() {
        if (pickedPlateSlot == -1) {
            return
        }
        pickedPlateSlot = -1
        pickedPlateDelay = -1
        showClickOption(REMOVE)
    }

    /** Changes what a normal click on worn armor says that it does. */
    private fun Player.showClickOption(option: String) {
        for (wearpos in FortifiedArmor.armorWearpos) {
            val armor = worn[wearpos.slot] ?: continue
            val component = wornComponents[wearpos] ?: continue
            if (FortifiedObjs.isArmor(objTypes[armor])) {
                runClientScript(PlateClientScripts.REMOVE_OPTION, component.packed, option)
            }
        }
    }

    /** Puts on the plate that was used on the icon of the worn equipment tab. */
    private fun ProtectedAccess.useOn(target: Inventory, slot: Int) {
        val plateSlot = player.pickedPlateSlot
        player.dropPickedPlate()
        val plate = inv[plateSlot]?.let { objTypes[it] }
        if (plate == null || Reinforcement.of(plate) == null) {
            mes("You don't have that plate anymore.")
            return
        }
        useOn(plate, plateSlot, target, slot)
    }

    private fun ProtectedAccess.useOnHeld(plate: UnpackedObjType, plateSlot: Int, slot: Int) {
        val target = inv[slot] ?: return
        if (!FortifiedArmor.isArmor(Wearpos[objTypes[target].wearpos1])) {
            mes(constants.dm_default)
            return
        }
        useOn(plate, plateSlot, inv, slot)
    }

    /** Uses the plate that the player has, and asks which one if several kinds of them fit. */
    private suspend fun ProtectedAccess.fortify(target: Inventory, slot: Int) {
        val armor = target[slot] ?: return
        if (player.isStillFitting()) {
            return
        }
        val carried =
            inv.filterNotNull()
                .map { objTypes[it] }
                .distinctBy { it.id }
                .filter { Reinforcement.of(it) != null }
                .sortedByDescending { fortificationOf(it).defence }
        if (carried.isEmpty()) {
            mes("You don't have a finished plate or metal fabric to put on your ${nameOf(armor)}.")
            return
        }
        val fitting = carried.filter { tryOn(it, target, slot) is ArmorFortifying.Result.Fortified }
        val plate =
            when (fitting.size) {
                // This one does not fit either, and the player is told why.
                0 -> carried.first()
                1 -> fitting.single()
                else -> choose(fitting)
            }
        // The menu stays open while other things happen, so both could be gone by now.
        val plateSlot = inv.indexOfFirst { it != null && it.isType(plate) }
        if (plateSlot == -1 || target[slot] != armor) {
            return
        }
        useOn(plate, plateSlot, target, slot)
    }

    private suspend fun ProtectedAccess.choose(plates: List<UnpackedObjType>): UnpackedObjType {
        val shown = plates.take(MAX_CHOICES)
        val picked = skillMultiChoose("Which one do you want to put on?", MODE_CHOOSE, shown)
        return shown.first { it.id == picked.id }
    }

    private fun fortificationOf(plate: UnpackedObjType): Fortification =
        checkNotNull(Reinforcement.of(plate)?.fortificationOf(plate)) { "Not a plate: $plate" }

    private fun ProtectedAccess.tryOn(
        plate: UnpackedObjType,
        target: Inventory,
        slot: Int,
    ): ArmorFortifying.Result? {
        val armor = target[slot] ?: return null
        val type = objTypes[armor]
        val isWorn = target === worn
        val wearpos = (if (isWorn) Wearpos[slot] else Wearpos[type.wearpos1]) ?: return null
        val material = Reinforcement.of(plate)?.material
        val fortification = fortificationOf(plate)
        val others = if (isWorn) worn else null
        return ArmorFortifying.fortify(others, armor, type, wearpos, fortification, material)
    }

    private fun ProtectedAccess.useOn(
        selectedObj: UnpackedObjType,
        selectedSlot: Int,
        target: Inventory,
        slot: Int,
    ) {
        if (!inv[selectedSlot].isType(selectedObj)) {
            resendSlot(inv, 0)
            return
        }

        val reinforcement = Reinforcement.of(selectedObj)
        val armor = target[slot]
        if (reinforcement == null || armor == null) {
            mes(constants.dm_default)
            return
        }
        if (player.isStillFitting()) {
            return
        }

        val armorName = nameOf(armor)
        when (val result = tryOn(selectedObj, target, slot)) {
            null,
            is ArmorFortifying.Result.NotArmor -> mes("You can only fortify armor.")

            is ArmorFortifying.Result.Defender -> mes("You can't fortify a defender.")

            is ArmorFortifying.Result.NoBonuses ->
                mes(
                    "Your $armorName has no attack or defence bonuses, so you can't fortify it. " +
                        "That only works on real armor."
                )

            is ArmorFortifying.Result.WrongFabric ->
                mes(
                    if (result.needed == null) {
                        "Metal fabric only fits on ranged and magic armor. " +
                            "Your $armorName needs a solid plate."
                    } else {
                        "This fabric doesn't match your $armorName. " +
                            "It needs metal fabric made of ${result.needed}."
                    }
                )

            is ArmorFortifying.Result.OtherFabric ->
                mes(
                    "The fabric on your $armorName is made of ${result.current}. " +
                        "All fabric on one piece of armor has to be the same."
                )

            is ArmorFortifying.Result.Full -> {
                val name = FortifiedArmor.pluralName(result.fortifications)
                mes(
                    "Your $armorName already has ${result.fortifications.size} $name on it. " +
                        "It can't hold any more."
                )
            }

            is ArmorFortifying.Result.TooManyPieces ->
                mes(
                    "You can only have ${FortifiedArmor.MAX_PIECES} fortified pieces of armor on " +
                        "at a time."
                )

            is ArmorFortifying.Result.Fortified -> {
                val plate = invDel(inv, selectedObj, count = 1, slot = selectedSlot)
                if (plate.failure) {
                    return
                }
                player.changePlates(target, slot, result.armor)
                val count = FortifiedArmor.countText(result.fortifications)
                val total = FortifiedArmor.describe(result.fortifications)
                mes("You fortify your $armorName. It now has $count: $total.")
                if (fortificationOf(selectedObj).isBlighted && player.coords !in Wilderness) {
                    val noun = reinforcement.noun
                    mes("The blighted $noun does nothing until you enter the Wilderness.")
                }
            }
        }
    }

    private fun Player.takeOffPlate(target: Inventory, slot: Int) {
        val armor = target[slot] ?: return
        val type = objTypes[armor]
        val wearpos = (if (target === worn) Wearpos[slot] else Wearpos[type.wearpos1]) ?: return
        val taken = ArmorFortifying.takeOff(armor, type, wearpos)
        if (taken == null) {
            mes("There is nothing on your ${nameOf(armor)} to take off.")
            return
        }
        if (isStillFitting()) {
            return
        }
        if (!invAdd(inv, taken.obj).success) {
            mes("You don't have enough inventory space.")
            return
        }
        changePlates(target, slot, taken.armor)
        val noun = if (taken.plate.isWoven) "layer of fabric" else "plate"
        val left =
            if (taken.remaining.isEmpty()) "It has none left."
            else "It has ${FortifiedArmor.countText(taken.remaining)} left."
        mes("You take a $noun off your ${nameOf(taken.armor)}. $left")
    }

    /**
     * It takes a moment to fit a plate, so spare ones can't all be put on at once in a fight. It
     * also holds up the next attack for as long, in the same way as eating something does.
     */
    private fun Player.isStillFitting(): Boolean {
        if (plateDelay <= currentMapClock) {
            return false
        }
        mes("You're still busy with the last one.")
        return true
    }

    private fun Player.changePlates(target: Inventory, slot: Int, armor: InvObj) {
        target[slot] = armor
        plateDelay = currentMapClock + ShardRecipe.CYCLES_PER_FITTING
        val nextAttack = maxOf(attackHoldDelay, actionDelay, currentMapClock)
        attackHoldDelay = nextAttack + ShardRecipe.CYCLES_PER_FITTING
        val wearpos = Wearpos[slot]
        if (target === worn && wearpos != null) {
            rebuildAppearance()
            refreshFortifications(wearpos)
        }
    }

    /** Players see another name while the armor has plates on it. (e.g., `Rune platebody (f)`) */
    private fun nameOf(armor: InvObj): String = FortifiedObjs.name(armor, objTypes[armor])

    private companion object {
        const val NORMAL_COLOUR = 0x00ff00
        const val ENCHANTED_COLOUR = 0x00ffff
        const val IGNORED_COLOUR = 0x9f9f9f

        /** What a click on worn armor does when there is no plate waiting to be put on. */
        const val REMOVE = "Remove"

        /** How long a plate that was used on the icon of the worn equipment tab is remembered. */
        const val CYCLES_PER_PICK = 25

        /** The number of objs that fit in the menu, and the key of the word `Choose` in it. */
        const val MAX_CHOICES = 10
        const val MODE_CHOOSE = 33

        /** Roughly the height of the player's chest. */
        const val BURST_HEIGHT = 96

        /** The height at which the spell hits, in a slot that leaves the other spotanims alone. */
        const val BLAST_HEIGHT = 124
        const val BLAST_SLOT = 1

        val wornOptions =
            listOf(
                IfEvent.Op1,
                IfEvent.Op2,
                IfEvent.Op3,
                IfEvent.Op4,
                IfEvent.Op5,
                IfEvent.Op6,
                IfEvent.Op7,
                IfEvent.Op8,
                IfEvent.Op9,
                IfEvent.Op10,
            )
    }
}
