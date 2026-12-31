package org.rsmod.content.skills.smithing.scripts

import jakarta.inject.Inject
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.enums
import org.rsmod.api.config.refs.interfaces
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.events.PlayerAttackedEvent
import org.rsmod.api.player.output.UpdateInventory.resendSlot
import org.rsmod.api.player.output.mes
import org.rsmod.api.player.output.runClientScript
import org.rsmod.api.player.output.soundSynth
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.protect.ProtectedAccessLauncher
import org.rsmod.api.player.protect.clearPendingAction
import org.rsmod.api.player.ui.IfOverlayButtonT
import org.rsmod.api.player.ui.ifSetEvents
import org.rsmod.api.random.GameRandom
import org.rsmod.api.script.advanced.onWearposChange
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onIfOpen
import org.rsmod.api.script.onIfOverlayButtonT
import org.rsmod.content.skills.smithing.ArmorFortifying
import org.rsmod.content.skills.smithing.ShardMetal
import org.rsmod.content.skills.smithing.configs.PlateClientScripts
import org.rsmod.content.skills.smithing.configs.smithing_spotanims
import org.rsmod.content.skills.smithing.configs.smithing_synths
import org.rsmod.events.EventBus
import org.rsmod.game.entity.Player
import org.rsmod.game.enums.EnumTypeMapResolver
import org.rsmod.game.inv.isType
import org.rsmod.game.type.comp.ComponentType
import org.rsmod.game.type.comp.ComponentTypeList
import org.rsmod.game.type.interf.IfEvent
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Using a fortified plate on worn armor, the "+N" shown on it in the worn equipment tab, and the
 * chance for attacks to break plates off again.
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
) : PluginScript() {
    private lateinit var wornComponents: Map<Wearpos, ComponentType>

    override fun ScriptContext.startup() {
        wornComponents = loadWornComponents()
        for ((wearpos, component) in wornComponents) {
            onIfOverlayButtonT(components.inv_items, component) { useOnWorn(wearpos) }
        }
        onIfOpen(interfaces.wornitems) { player.openWornTab() }
        onWearposChange { player.showFortifications(wearpos) }
        onEvent<PlayerAttackedEvent> { player.rollShatter() }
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
            if (FortifiedArmor.fortifications(worn[wearpos.slot], wearpos).isNotEmpty()) {
                showFortifications(wearpos)
            }
        }
    }

    /** Shows the defence that the plates add up to, in another colour if any is enchanted. */
    private fun Player.showFortifications(wearpos: Wearpos) {
        val component = wornComponents[wearpos] ?: return
        if (!FortifiedArmor.isArmor(wearpos)) {
            return
        }
        val fortifications = FortifiedArmor.fortifications(worn[wearpos.slot], wearpos)
        val defence = fortifications.sumOf(Fortification::defence)
        val text = if (defence > 0) "+$defence" else ""
        val enchanted = fortifications.any(Fortification::isEnchanted)
        val colour = if (enchanted) ENCHANTED_COLOUR else NORMAL_COLOUR
        runClientScript(PlateClientScripts.WORN_TEXT, component.packed, colour, text)
    }

    private fun Player.rollShatter() {
        val shattered = ArmorFortifying.rollShatter(worn, random) ?: return
        worn[shattered.wearpos.slot] = shattered.armor
        showFortifications(shattered.wearpos)
        spotanim(smithing_spotanims.shatter, height = SHATTER_HEIGHT)
        soundSynth(smithing_synths.shatter)
        val armorName = objTypes[shattered.armor].name
        val left = "${shattered.remaining.size} of ${FortifiedArmor.MAX_FORTIFICATIONS}"
        mes("A plate on your $armorName shatters! It has $left plates left.")
    }

    private fun IfOverlayButtonT.useOnWorn(wearpos: Wearpos) {
        val selectedObj = this.selectedObj ?: return resendSlot(player.inv, 0)
        player.clearPendingAction(eventBus)
        player.resetFaceEntity()
        if (player.isAccessProtected) {
            resendSlot(player.inv, 0)
            return
        }
        protectedAccess.launch(player) { useOnWorn(selectedObj, selectedSlot, wearpos) }
    }

    private fun ProtectedAccess.useOnWorn(
        selectedObj: UnpackedObjType,
        selectedSlot: Int,
        wearpos: Wearpos,
    ) {
        if (!inv[selectedSlot].isType(selectedObj)) {
            resendSlot(inv, 0)
            return
        }

        val fortification = ShardMetal.fortificationOf(selectedObj)
        val armor = worn[wearpos.slot]
        if (fortification == null || armor == null) {
            mes(constants.dm_default)
            return
        }

        val armorType = objTypes[armor]
        val armorName = armorType.name
        val max = FortifiedArmor.MAX_FORTIFICATIONS
        when (val result = ArmorFortifying.fortify(armor, armorType, wearpos, fortification)) {
            is ArmorFortifying.Result.NotArmor -> mes("You can only fortify armor.")

            is ArmorFortifying.Result.Defender -> mes("You can't fortify a defender.")

            is ArmorFortifying.Result.Full ->
                mes("Your $armorName already has $max plates on it. It can't hold any more.")

            is ArmorFortifying.Result.Fortified -> {
                val plate = invDel(inv, selectedObj, count = 1, slot = selectedSlot)
                if (plate.failure) {
                    return
                }
                worn[wearpos.slot] = result.armor
                player.showFortifications(wearpos)
                val count = "${result.fortifications.size} of $max"
                val total = FortifiedArmor.describe(result.fortifications)
                mes("You fortify your $armorName. It now has $count plates: $total.")
            }
        }
    }

    private companion object {
        const val NORMAL_COLOUR = 0x00ff00
        const val ENCHANTED_COLOUR = 0x00ffff

        /** Roughly the height of the player's chest. */
        const val SHATTER_HEIGHT = 96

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
