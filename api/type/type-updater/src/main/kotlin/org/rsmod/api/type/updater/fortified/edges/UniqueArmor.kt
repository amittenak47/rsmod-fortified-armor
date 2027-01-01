package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornPiece
import org.rsmod.api.type.updater.fortified.point
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.ObjTypeBuilder
import org.rsmod.game.type.obj.UnpackedObjType

/**
 * Knows which armor has a look of its own. Its metal is cut out of its own edges, while plates are
 * put on top of plain armor.
 *
 * Plain armor is what a smith or a crafter makes out of any metal or hide, and everything that
 * mostly has the same worn model. (e.g., the platebodies of gods, which add an emblem to it) All
 * other melee and ranged armor is unique.
 *
 * @param armor all armor that can have plates.
 */
internal class UniqueArmor(armor: List<UnpackedObjType>) {
    private val plainModels: Set<Int> =
        armor.filter { PLAIN_NAME.matches(it.name) }.flatMapTo(HashSet()) { it.wornModels() }

    private val hints: Map<Int, EdgeHint> =
        armor
            .flatMap { type ->
                listOf(
                    type.manwear to EdgeHint.of(type.name),
                    type.womanwear to EdgeHint.ofWoman(type.name),
                )
            }
            .mapNotNull { (model, hint) ->
                if (model == NO_MODEL || hint == null) null else model to hint
            }
            .toMap()

    /** @param models the worn models of the armor by their id. */
    fun isUnique(style: ArmorStyle, models: Map<Int, WornModel>): Boolean {
        if (style == ArmorStyle.Magic) return false
        val plain =
            models.entries.sumOf { (id, model) -> if (id in plainModels) area(model) else 0.0 }
        return plain < models.values.sumOf(::area) / 2
    }

    fun hint(models: Collection<Int>): EdgeHint? = hints[models.first()]

    private fun area(model: WornModel): Double =
        (0 until model.faceCount)
            .filter { model.alphas[it] < WornPiece.FIRST_HIDDEN_ALPHA }
            .sumOf { face ->
                val (a, b, c) = listOf(model.a, model.b, model.c).map { model.point(it[face]) }
                ((b - a) cross (c - a)).length() / 2
            }

    private fun UnpackedObjType.wornModels(): List<Int> =
        listOf(manwear, manwear2, manwear3, womanwear, womanwear2, womanwear3).filter {
            it != NO_MODEL
        }

    private companion object {
        const val NO_MODEL = ObjTypeBuilder.DEFAULT_MANWEAR

        const val METALS = "Bronze|Iron|Steel|Black|White|Mithril|Adamant|Rune|Gilded"
        const val METAL_ARMOR =
            "full helm|med helm|heraldic helm|helm|platebody|chainbody|platelegs|plateskirt|" +
                "kiteshield|sq shield|shield|gloves|gauntlets|boots"

        const val HIDES = "(Green|Blue|Red|Black|Gilded) d'hide|Leather|Hardleather|Studded"
        const val HIDE_ARMOR = "body|chaps|cowl|vambraces|gloves|boots|shield"

        /** Trimmed, gilded and heraldic armor has something in brackets at the end. */
        val PLAIN_NAME =
            Regex(
                "(($METALS) ($METAL_ARMOR)|($HIDES) ($HIDE_ARMOR)|Gilded coif|Spiky vambraces)" +
                    "( \\(\\w+\\))?"
            )
    }
}
