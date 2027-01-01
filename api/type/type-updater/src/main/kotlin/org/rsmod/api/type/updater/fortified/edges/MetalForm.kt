package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.game.type.obj.Wearpos

/**
 * How the metal of a piece stands out of it.
 *
 * @property heights how far it stands out on some sheets, if not by [height].
 * @property priorities what the metal on some sheets has to be drawn after.
 * @property hasLowEdges if its slopes are flatter at the top and next to the face. Otherwise one
 *   would see the back of a helmet through the face, as the client draws helmets over heads.
 */
internal class MetalForm(
    private val height: Double = EdgeSettings.HEIGHT,
    private val heights: Map<Int, Double> = emptyMap(),
    private val priorities: Map<Int, Int> = emptyMap(),
    val hasLowEdges: Boolean = false,
) {
    fun height(sheet: Int): Double = heights[sheet] ?: height

    fun priority(sheet: Int, own: Int): Int = maxOf(own, priorities[sheet] ?: own)

    companion object {
        /** Returns the form of everything that the rules for edges make. */
        fun of(wearpos: Wearpos, heights: Map<Int, Double>, priorities: Map<Int, Int>): MetalForm {
            val isHelmet = wearpos == Wearpos.Hat
            val height = EdgeSettings.HEIGHT - if (isHelmet) 0.2 else 0.0
            return MetalForm(height, heights, priorities, hasLowEdges = isHelmet)
        }
    }
}
