package org.rsmod.api.type.updater.fortified

import kotlin.math.abs

/**
 * The client gives worn armor other colours by replacing the ones in its models, and it does that
 * with everything that is worn in that slot. So the colours of plates are replaced as well. This
 * finds the colours that have to be in the model for the right ones to come out.
 *
 * @param models the worn models of the armor. An obj replaces the same colours for men and women,
 *   so plates have the same ones as well, and the models for a man decide.
 */
internal class ArmorColours(
    models: List<WornModel>,
    private val replaced: List<Int>,
    private val replacements: List<Int>,
) {
    /** What the hide on the armor should look like in the game. */
    val hide: Map<Paint.Hide, Int> by lazy { HideColours.of(HideColours.main(models, ::shown)) }

    /** Returns what a colour in a model looks like in the game. The order matters here. */
    fun shown(colour: Int): Int =
        replaced.indices.fold(colour) { current, i ->
            if (current == replaced[i]) replacements[i] else current
        }

    /** Returns the colour that has to be in the model. */
    fun inModel(paint: Paint): Int =
        when (paint) {
            is Paint.Colour -> inModel(paint.hsl)
            is Paint.Hide -> inModel(hide.getValue(paint))
            // The client only looks at the texture, and uses this one for its own textured faces.
            Paint.Metal,
            Paint.Studs -> WornModelDecoder.WHITE
        }

    /** If the colour can not be used then this takes the closest one that can be. */
    private fun inModel(colour: Int): Int {
        val lightness = ClientColour.lightness(colour)
        val candidates =
            ClientColour.LIGHTNESS.sortedBy { abs(it - lightness) }
                .map { ClientColour.withLightness(colour, it) }
        return candidates.first { shown(it) == it && it !in ClientColour.OF_PLAYER }
    }
}
