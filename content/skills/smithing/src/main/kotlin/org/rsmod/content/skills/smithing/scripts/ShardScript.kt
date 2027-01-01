package org.rsmod.content.skills.smithing.scripts

import jakarta.inject.Inject
import org.rsmod.api.config.refs.content
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.player.stat.smithingLvl
import org.rsmod.api.script.onOpHeldU
import org.rsmod.api.script.onOpLocU
import org.rsmod.api.script.onPlayerQueueWithArgs
import org.rsmod.api.stats.xpmod.XpModifiers
import org.rsmod.content.skills.smithing.FabricMaterial
import org.rsmod.content.skills.smithing.MakeRecipe
import org.rsmod.content.skills.smithing.ShardMetal
import org.rsmod.content.skills.smithing.ShardRecipe
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.content.skills.smithing.configs.smithing_queues
import org.rsmod.content.skills.smithing.makeItem
import org.rsmod.game.loc.BoundLocInfo
import org.rsmod.objtx.TransactionResult
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Bars into shards or an unfinished plate, and those two together into a fortified or blighted
 * plate, all on an anvil. Also gems into the studs that a plate is enchanted with, with a chisel,
 * and shards that are sewn onto leather or mystic fabric, with a needle and thread.
 */
class ShardScript @Inject constructor(private val xpMods: XpModifiers) : PluginScript() {
    override fun ScriptContext.startup() {
        for (metal in ShardMetal.entries) {
            onOpLocU(content.anvil, metal.bar) { useBar(it.loc, metal) }
            onOpLocU(content.anvil, metal.unfinishedPlate) { usePlateOrShards(it.loc, metal) }
            onOpLocU(content.anvil, metal.shards) { usePlateOrShards(it.loc, metal) }
            onOpHeldU(metal.shards, metal.unfinishedPlate) {
                mes("You need an anvil to hammer the shards into the plate.")
            }
        }
        for (material in FabricMaterial.entries) {
            onOpHeldU(shard_objs.needle, material.obj) { sew(ShardMetal.entries, listOf(material)) }
            for (metal in ShardMetal.entries) {
                onOpHeldU(metal.shards, material.obj) { sew(listOf(metal), listOf(material)) }
            }
        }
        for (metal in ShardMetal.entries) {
            onOpHeldU(shard_objs.needle, metal.shards) {
                sew(listOf(metal), FabricMaterial.entries)
            }
        }
        for (recipe in MakeRecipe.studs) {
            onOpHeldU(objs.chisel, recipe.materials.single().obj) {
                openMakeMenu(MODE_CUT, listOf(recipe))
            }
        }
        onPlayerQueueWithArgs<MakeBatch>(smithing_queues.make_plate_item) { makeNext(it.args) }
    }

    private suspend fun ProtectedAccess.useBar(anvil: BoundLocInfo, metal: ShardMetal) {
        arriveDelay()
        faceLoc(anvil)
        if (!canSmith(metal)) {
            return
        }
        openMakeMenu(MODE_SMITH, MakeRecipe.fromBars)
    }

    private suspend fun ProtectedAccess.usePlateOrShards(anvil: BoundLocInfo, metal: ShardMetal) {
        arriveDelay()
        faceLoc(anvil)
        if (!canSmith(metal)) {
            return
        }
        val shards = invTotal(inv, metal.shards)
        if (metal.unfinishedPlate !in inv) {
            mes(
                "You need an unfinished ${metal.displayName} armor plate to hammer these shards into."
            )
            return
        }
        if (shards < ShardRecipe.SHARDS_PER_BLIGHTED_PLATE) {
            mes(
                "You need ${ShardRecipe.SHARDS_PER_PLATE} ${metal.displayName} shards to fill the " +
                    "plate, or ${ShardRecipe.SHARDS_PER_BLIGHTED_PLATE} to make a blighted one. " +
                    "You have $shards."
            )
            return
        }
        openMakeMenu(MODE_SMITH, MakeRecipe.fromPlates)
    }

    /** Returns `false` and says why if the player can't work this [metal] at an anvil. */
    private fun ProtectedAccess.canSmith(metal: ShardMetal): Boolean {
        if (shard_objs.hammers.none { it in inv }) {
            mes("You need a hammer to work the metal with.")
            return false
        }
        if (player.smithingLvl < metal.level) {
            mes("You need a Smithing level of ${metal.level} to work ${metal.displayName}.")
            return false
        }
        return true
    }

    /**
     * Shows the metal fabric that can be made of any of the [metals] and [materials]. One of the
     * two is always a single one, so there are never more than ten options.
     */
    private suspend fun ProtectedAccess.sew(
        metals: List<ShardMetal>,
        materials: List<FabricMaterial>,
    ) {
        val missing = missingForSewing(metals, materials)
        if (missing != null) {
            mes(missing)
            return
        }
        val recipes =
            metals.flatMap { metal -> materials.flatMap { MakeRecipe.fabricsOf(metal, it) } }
        openMakeMenu(MODE_MAKE, recipes)
    }

    /** Returns what to tell the player if not even one piece of blighted fabric can be made. */
    private fun ProtectedAccess.missingForSewing(
        metals: List<ShardMetal>,
        materials: List<FabricMaterial>,
    ): String? {
        if (shard_objs.needle !in inv) {
            return "You need a needle to sew the shards on."
        }
        if (invTotal(inv, shard_objs.thread) < ShardRecipe.THREAD_PER_FABRIC) {
            return "You need thread to sew the shards on."
        }
        val material = materials.singleOrNull()
        if (materials.none { invTotal(inv, it.obj) >= it.count }) {
            return if (material == null) {
                "You need ${ShardRecipe.LEATHER_PER_FABRIC} dragon leather of one colour, or " +
                    "${ShardRecipe.MYSTIC_PER_FABRIC} mystic fabric, to sew the shards onto."
            } else {
                "You need ${material.count} ${material.displayName} to sew the shards onto. " +
                    "You have ${invTotal(inv, material.obj)}."
            }
        }
        val shards = metals.maxOf { invTotal(inv, it.shards) }
        if (shards < ShardRecipe.SHARDS_PER_BLIGHTED_FABRIC) {
            val metal = metals.singleOrNull()
            val kind = if (metal == null) "shards of one metal" else "${metal.displayName} shards"
            return "You need ${ShardRecipe.SHARDS_PER_FABRIC} $kind to make metal fabric, or " +
                "${ShardRecipe.SHARDS_PER_BLIGHTED_FABRIC} for blighted fabric. You have $shards."
        }
        return null
    }

    /** Lets the player pick from the [recipes] that they have materials for, and how many. */
    private suspend fun ProtectedAccess.openMakeMenu(mode: Int, recipes: List<MakeRecipe>) {
        val available = recipes.filter { maxCount(it) > 0 }
        if (available.isEmpty()) {
            return
        }
        val picked =
            skillMulti(
                title = "What would you like to make?",
                mode = mode,
                objs = available.map(MakeRecipe::output),
                maxCount = available.maxOf { maxCount(it) },
            )
        val recipe = available.first { it.output == picked.obj }
        queueNext(MakeBatch(recipe, picked.count))
    }

    private fun ProtectedAccess.maxCount(recipe: MakeRecipe): Int =
        if (player.smithingLvl < recipe.level) 0 else recipe.maxCount { invTotal(inv, it) }

    // Weak queues are cleared when the player walks away or does something else.
    private fun ProtectedAccess.queueNext(batch: MakeBatch) {
        anim(batch.recipe.anim)
        weakQueue(smithing_queues.make_plate_item, batch.recipe.cycles, batch)
    }

    private fun ProtectedAccess.makeNext(batch: MakeBatch) {
        val recipe = batch.recipe
        if (maxCount(recipe) == 0) {
            return
        }
        val result = player.makeItem(recipe)
        if (result.err == TransactionResult.NotEnoughSpace) {
            mes("You don't have enough inventory space.")
        }
        if (!result.success) {
            return
        }
        spam(recipe.message)
        if (recipe.xp > 0) {
            statAdvance(stats.smithing, recipe.xp * xpMods.get(player, stats.smithing))
        }
        if (batch.remaining > 1 && maxCount(recipe) > 0) {
            queueNext(batch.copy(remaining = batch.remaining - 1))
        }
    }

    private data class MakeBatch(val recipe: MakeRecipe, val remaining: Int)

    /** The keys of these options in `enum_1809`. */
    private companion object {
        private const val MODE_CUT = 12
        private const val MODE_MAKE = 22
        private const val MODE_SMITH = 25
    }
}
