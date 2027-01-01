package org.rsmod.content.skills.smithing.scripts

import jakarta.inject.Inject
import org.rsmod.api.config.refs.objs
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.protect.ProtectedAccess
import org.rsmod.api.script.onOpHeldU
import org.rsmod.content.skills.smithing.MysticPiece
import org.rsmod.content.skills.smithing.cutMysticPiece
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/** Cutting up a piece of the mystic set with shears, for the fabric that it is made of. */
class MysticFabricScript @Inject constructor(private val objTypes: ObjTypeList) : PluginScript() {
    override fun ScriptContext.startup() {
        for (piece in MysticPiece.entries) {
            for (obj in piece.objs) {
                onOpHeldU(objs.shears, obj) { cutUp(piece, it.secondSlot) }
            }
        }
    }

    /** The player is always asked first, because there is no way to get the piece back. */
    private suspend fun ProtectedAccess.cutUp(piece: MysticPiece, slot: Int) {
        val obj = inv[slot] ?: return
        val type = objTypes[obj]
        val plates = FortifiedArmor.fortifications(obj, Wearpos[type.wearpos1])
        val lost =
            if (plates.isEmpty()) ""
            else " You lose the ${FortifiedArmor.pluralName(plates)} on it."
        val confirmed =
            confirmDestroy(
                obj,
                header = "Are you sure you want to cut up this item?",
                text = "You get ${piece.fabric} mystic fabric.$lost This can't be undone.",
            )
        // The dialogue stays open while other things happen, so the piece could be gone by now.
        if (!confirmed || inv[slot] != obj || objs.shears !in inv) {
            return
        }
        val result = player.cutMysticPiece(piece, obj, slot)
        if (!result.success) {
            mes("You don't have enough inventory space.")
            return
        }
        val name = FortifiedObjs.name(obj, type)
        mes("You cut up your $name and get ${piece.fabric} mystic fabric.")
    }
}
