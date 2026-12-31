package org.rsmod.content.skills.smithing.scripts

import org.rsmod.api.config.refs.content
import org.rsmod.api.config.refs.objs
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onOpHeld1
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpLocU
import org.rsmod.api.script.onPlayerQueueWithArgs
import org.rsmod.content.skills.smithing.MakeRecipe
import org.rsmod.content.skills.smithing.ShardMetal
import org.rsmod.content.skills.smithing.ShardRecipe
import org.rsmod.content.skills.smithing.configs.smithing_queues
import org.rsmod.content.skills.smithing.convertItems
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.game.type.obj.ObjType
import org.rsmod.objtx.TransactionResult
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Bars into shards (furnace), shards into an armor plate, that into a fortified plate (anvil), and
 * gems into the studs that are needed to enchant it (chisel).
 */
class ShardScript : PluginScript() {
    override fun ScriptContext.startup() {
        for (recipe in MakeRecipe.shards) {
            onOpLocU(content.furnace, recipe.input) {
                useOnLoc(it.loc, MODE_SMELT, MakeRecipe.shards)
            }
        }
        for (recipe in MakeRecipe.fortifiedPlates) {
            onOpLocU(content.anvil, recipe.input) {
                useOnLoc(it.loc, MODE_SMITH, MakeRecipe.fortifiedPlates)
            }
        }
        for (recipe in MakeRecipe.studs) {
            onOpHeldU(objs.chisel, recipe.input) { openMakeMenu(MODE_CUT, listOf(recipe)) }
        }
        for (metal in ShardMetal.entries) {
            onOpHeld1(metal.shards) { combineShards(metal) }
        }
        onPlayerQueueWithArgs<MakeBatch>(smithing_queues.make_plate_item) { makeNext(it.args) }
    }

    private suspend fun ProtectedAccess.useOnLoc(
        loc: BoundLocInfo,
        mode: Int,
        recipes: List<MakeRecipe>,
    ) {
        arriveDelay()
        faceLoc(loc)
        openMakeMenu(mode, recipes)
    }

    /** Lets the player pick from the [recipes] that they have materials for, and how many. */
    private suspend fun ProtectedAccess.openMakeMenu(mode: Int, recipes: List<MakeRecipe>) {
        val available = recipes.filter { it.input in inv }
        if (available.isEmpty()) {
            return
        }
        val picked =
            skillMulti(
                title = "What would you like to make?",
                mode = mode,
                objs = available.map(MakeRecipe::output),
                maxCount = available.maxOf { invTotal(inv, it.input) },
            )
        val recipe = available.first { it.output == picked.obj }
        queueNext(MakeBatch(recipe, picked.count))
    }

    // Weak queues are cleared when the player walks away or does something else.
    private fun ProtectedAccess.queueNext(batch: MakeBatch) {
        anim(batch.recipe.anim)
        weakQueue(smithing_queues.make_plate_item, batch.recipe.cycles, batch)
    }

    private fun ProtectedAccess.makeNext(batch: MakeBatch) {
        val recipe = batch.recipe
        if (!convert(recipe.input, 1, recipe.output, recipe.outputCount)) {
            return
        }
        spam(recipe.message)
        if (batch.remaining > 1 && recipe.input in inv) {
            queueNext(batch.copy(remaining = batch.remaining - 1))
        }
    }

    private fun ProtectedAccess.combineShards(metal: ShardMetal) {
        val required = ShardRecipe.SHARDS_PER_PLATE
        val count = invTotal(inv, metal.shards)
        if (count < required) {
            mes(
                "You need $required ${metal.displayName} shards to make an armor plate. You have $count."
            )
            return
        }
        if (convert(metal.shards, required, metal.armorPlate, 1)) {
            mes("You combine $required shards into an armor plate.")
        }
    }

    private fun ProtectedAccess.convert(
        input: ObjType,
        inputCount: Int,
        output: ObjType,
        outputCount: Int,
    ): Boolean {
        val result = player.convertItems(input, inputCount, output, outputCount)
        if (result.err == TransactionResult.NotEnoughSpace) {
            mes("You don't have enough inventory space.")
        }
        return result.success
    }

    private data class MakeBatch(val recipe: MakeRecipe, val remaining: Int)

    /** The keys of these options in `enum_1809`. */
    private companion object {
        private const val MODE_CUT = 12
        private const val MODE_SMELT = 13
        private const val MODE_SMITH = 25
    }
}
