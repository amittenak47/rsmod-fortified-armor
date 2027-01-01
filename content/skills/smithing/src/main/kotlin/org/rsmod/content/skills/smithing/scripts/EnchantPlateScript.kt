package org.rsmod.content.skills.smithing.scripts

import jakarta.inject.Inject
import org.rsmod.api.combat.commons.magic.MagicSpell
import org.rsmod.api.combat.manager.MagicRuneManager
import org.rsmod.api.combat.manager.MagicRuneManager.Companion.isFailure
import org.rsmod.api.config.constants
import org.rsmod.api.config.refs.components
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.output.UpdateInventory.resendSlot
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.protect.ProtectedAccessLauncher
import org.rsmod.api.player.protect.clearPendingAction
import org.rsmod.api.player.ui.IfOverlayButtonT
import org.rsmod.api.script.onIfOverlayButtonT
import org.rsmod.api.spells.MagicSpellRegistry
import org.rsmod.content.skills.smithing.PlateEnchanting
import org.rsmod.content.skills.smithing.Reinforcement
import org.rsmod.content.skills.smithing.ShardRecipe
import org.rsmod.content.skills.smithing.StudGem
import org.rsmod.content.skills.smithing.enchantPlate
import org.rsmod.events.EventBus
import org.rsmod.game.inv.isType
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Casting one of the `Lvl-1` to `Lvl-5 Enchant` spells on a plate or metal fabric in the inventory.
 */
class EnchantPlateScript
@Inject
constructor(
    private val eventBus: EventBus,
    private val spells: MagicSpellRegistry,
    private val runes: MagicRuneManager,
    private val protectedAccess: ProtectedAccessLauncher,
) : PluginScript() {
    private lateinit var enchantSpells: Map<StudGem, MagicSpell>

    override fun ScriptContext.startup() {
        enchantSpells =
            StudGem.entries.associateWith { gem ->
                checkNotNull(spells.getObjSpell(gem.enchantSpell)) { "Spell not found for: $gem" }
            }
        for ((gem, spell) in enchantSpells) {
            onIfOverlayButtonT(spell.component, components.inv_items) { castOnHeld(gem) }
        }
    }

    private fun IfOverlayButtonT.castOnHeld(gem: StudGem) {
        val targetObj = this.targetObj ?: return resendSlot(player.inv, 0)
        if (player.isDelayed) {
            return resendSlot(player.inv, 0)
        }
        player.clearPendingAction(eventBus)
        player.resetFaceEntity()
        if (player.isAccessProtected) {
            resendSlot(player.inv, 0)
            return
        }
        protectedAccess.launch(player) { castOnHeld(gem, targetObj, targetSlot) }
    }

    private fun ProtectedAccess.castOnHeld(gem: StudGem, target: UnpackedObjType, slot: Int) {
        if (!inv[slot].isType(target)) {
            resendSlot(inv, 0)
            return
        }
        when (val result = PlateEnchanting.check(gem, target, invTotal(inv, gem.studs))) {
            is PlateEnchanting.Result.NotFortifiedPlate -> mes(constants.dm_default)

            is PlateEnchanting.Result.Blighted ->
                mes(
                    if (result.plate.material == null) {
                        "You can't enchant a blighted plate."
                    } else {
                        "You can't enchant blighted fabric."
                    }
                )

            is PlateEnchanting.Result.WrongSpell -> {
                val metal = result.plate.metal
                val spell = enchantSpells.getValue(metal.gem)
                val target =
                    if (result.plate.material == null) {
                        "a ${metal.displayName} plate"
                    } else {
                        "${metal.displayName} fabric"
                    }
                mes("You need to cast ${spell.name} on $target.")
            }

            is PlateEnchanting.Result.NotEnoughStuds ->
                mes(
                    "You need ${ShardRecipe.STUDS_PER_ENCHANT} ${gem.displayName} studs to " +
                        "enchant this ${result.plate.noun}. You have ${result.held}."
                )

            is PlateEnchanting.Result.Allowed -> enchant(result.plate, slot)
        }
    }

    private fun ProtectedAccess.enchant(plate: Reinforcement, slot: Int) {
        val gem = plate.metal.gem
        val spell = enchantSpells.getValue(gem)
        // This also checks the Magic level, and tells the player what is missing.
        val cast = runes.attemptCast(player, PlateEnchanting.withPlateCost(spell))
        if (cast.isFailure()) {
            return
        }
        val enchanted = player.enchantPlate(plate, slot)
        check(enchanted.success) { "Plate and studs were checked before: $enchanted" }
        anim(gem.enchantAnim)
        spotanim(gem.enchantSpotanim, height = ENCHANT_HEIGHT)
        soundSynth(gem.enchantSound)
        statAdvance(stats.magic, spell.castXp)
        mes("You set the studs in the ${plate.noun} and enchant it.")
    }

    private companion object {
        private const val ENCHANT_HEIGHT = 92
    }
}
