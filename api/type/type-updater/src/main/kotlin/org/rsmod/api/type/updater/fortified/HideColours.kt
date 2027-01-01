package org.rsmod.api.type.updater.fortified

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The colours for the hide on a piece of ranged armor, made from the colours of the piece. */
internal object HideColours {
    private const val LEATHER_LIGHTNESS = 30

    /** For armor that has no colour of its own, only textures. */
    private val LEATHER = ClientColour.of(hue = 5, saturation = 2, LEATHER_LIGHTNESS)

    /** How much of the armor has the same hue and saturation, and how bright that is. */
    private class Area(var size: Double = 0.0, var light: Double = 0.0)

    /**
     * Returns the hue and saturation that cover the largest part of the armor, with their average
     * lightness.
     *
     * @param shown what the colours in the models look like in the game.
     */
    fun main(models: List<WornModel>, shown: (Int) -> Int): Int {
        val areas = HashMap<Int, Area>()
        for (model in models) {
            for (face in 0 until model.faceCount) {
                val isHidden = model.alphas[face] >= WornPiece.FIRST_HIDDEN_ALPHA
                if (isHidden || model.textures[face] != WornModel.NONE) {
                    continue
                }
                val colour = shown(model.colours[face])
                if (colour in ClientColour.OF_PLAYER) {
                    continue
                }
                val size = model.size(face)
                val area = areas.getOrPut(ClientColour.withoutLightness(colour), ::Area)
                area.size += size
                area.light += size * ClientColour.lightness(colour)
            }
        }
        // The lowest one counts if two cover the same area.
        val (colour, area) =
            areas.entries.minWithOrNull(compareBy({ -it.value.size }, { it.key })) ?: return LEATHER
        val lightness =
            if (area.size > 0) PlateMath.round(area.light / area.size) else LEATHER_LIGHTNESS
        return ClientColour.withLightness(colour, lightness)
    }

    /** Returns all colours that belong to the [main] colour of the armor. */
    fun of(main: Int): Map<Paint.Hide, Int> {
        val hue = ClientColour.hue(main)
        val saturation = ClientColour.saturation(main)
        val lightness = ClientColour.lightness(main)

        // Hide is darker than the armor. Only on black armor it is brighter, or it would not show.
        val flap = if (lightness < 12) lightness + 10 else max(half(lightness), 9)
        val flapSaturation = if (saturation > 4) saturation - 2 else saturation

        // Lines stand out, so they are bright on dark armor and dark on bright armor.
        val line = if (lightness <= 52) lightness + 38 else PlateMath.round(lightness * 0.45)
        val lineSaturation = PlateMath.round(saturation * 0.3)
        val lineRim = PlateMath.round(line * 0.42)
        return mapOf(
            Paint.Hide.Body to ClientColour.of(hue, saturation, min(lightness + 2, 120)),
            Paint.Hide.Flap to ClientColour.of(hue, flapSaturation, flap),
            Paint.Hide.FlapRim to ClientColour.of(hue, half(flapSaturation), half(flap)),
            Paint.Hide.Line to ClientColour.of(hue, lineSaturation, line),
            Paint.Hide.LineRim to ClientColour.of(hue, lineSaturation, lineRim),
        )
    }

    private fun half(value: Int): Int = PlateMath.round(value * 0.5)

    private fun WornModel.size(face: Int): Double {
        val first = point(a[face])
        val normal = (point(b[face]) - first) cross (point(c[face]) - first)
        return sqrt(normal dot normal)
    }
}
