package org.rsmod.api.type.updater.fortified

import org.rsmod.game.type.obj.UnpackedObjType

/** Finds out which armor is made of scales, even if its models do not show any. */
internal object Dragonhide {
    private val names = listOf("d'hide", "snakeskin", "spiky vambraces")

    /** The names of blessed dragonhide do not always say so. (e.g., `Saradomin chaps`) */
    private val blessed =
        listOf("ancient", "armadyl", "bandos", "guthix", "saradomin", "zamorak").flatMap { god ->
            listOf("$god bracers", "$god chaps", "$god coif")
        }

    fun isMadeOf(type: UnpackedObjType): Boolean {
        val name = type.name.lowercase()
        return name in blessed || names.any { it in name }
    }
}
