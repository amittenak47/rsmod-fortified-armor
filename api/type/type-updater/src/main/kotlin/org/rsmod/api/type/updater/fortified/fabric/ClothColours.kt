package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import kotlin.math.min
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornPiece
import org.rsmod.api.type.updater.fortified.point

/** Finds out which faces of armor are the hide or the cloth itself, and not a trim or a buckle. */
internal object ClothColours {
    /** Anything smaller than this part of the armor is a detail. */
    private const val SMALLEST_SHARE = 0.06

    /** The scales on the front of blessed dragonhide are only this much of it. */
    private const val SMALLEST_SCALES = 0.04

    /** Almost white parts are trims, like the collar of a mystic robe. */
    private const val FIRST_BRIGHT = 90

    /** Some robes are white, and then that is the cloth. */
    private const val MOST_BRIGHT = 0.5

    /** Cloth is not as colourful as this. Red and gold trims are, and so are some whole robes. */
    private const val FIRST_VIVID = 110

    /** If this much of the armor is plain cloth, then everything that is colourful is a trim. */
    private const val PLAIN_SHARE = 0.25

    /** The closest that the hue of a trim can be to the one of a colourful robe. */
    private const val OTHER_HUE = 6
    private const val STRONG_SATURATION = 5

    private class Part(val code: Int, val shown: Int, val share: Double) {
        val isTextured = code < 0
        val hue = ClientColour.hue(shown)
        val saturation = ClientColour.saturation(shown)
        val isVivid = !isTextured && saturation * ClientColour.lightness(shown) >= FIRST_VIVID
        val isSkin = !isTextured && hue == 4 && saturation == 3
        val isBright = !isTextured && ClientColour.lightness(shown) >= FIRST_BRIGHT
    }

    /** A number for the colour of a [face] in the model, or for its texture. */
    fun code(model: WornModel, face: Int): Int {
        val texture = model.textures[face]
        return if (texture == WornModel.NONE) model.colours[face] else -1 - texture
    }

    /**
     * Returns the [code] of everything that threads go on.
     *
     * @param shown what the colours in the models look like in the game.
     * @param hasTrims if threads stay away from parts in another strong colour as well, like the
     *   red cuffs and the red collar of a dark mystic robe, or the gold on Masori armor.
     */
    fun of(models: List<WornModel>, hasTrims: Boolean, shown: (Int) -> Int): Set<Int> {
        val areas = LinkedHashMap<Int, Double>()
        for (model in models) {
            for (face in 0 until model.faceCount) {
                if (model.alphas[face] < WornPiece.FIRST_HIDDEN_ALPHA) {
                    areas.merge(code(model, face), model.area(face), Double::plus)
                }
            }
        }
        val total = areas.values.sum()
        val parts =
            areas
                .map { (code, area) -> Part(code, if (code < 0) 0 else shown(code), area / total) }
                .filter { it.isTextured || it.shown !in ClientColour.OF_PLAYER }
        val large = parts.filter { it.share > if (hasTrims) SMALLEST_SHARE else SMALLEST_SCALES }
        val isWhite = large.filter { it.isBright }.sumOf { it.share } > MOST_BRIGHT
        val cloth = large.filter { !it.isSkin && (isWhite || !it.isBright) }
        val chosen = if (hasTrims) withoutTrims(cloth) else cloth
        // Some armor is completely white, and some only has small parts.
        return chosen.ifEmpty { large.ifEmpty { parts } }.mapTo(LinkedHashSet()) { it.code }
    }

    private fun withoutTrims(cloth: List<Part>): List<Part> {
        val (vivid, plain) = cloth.partition { it.isVivid }
        if (plain.sumOf { it.share } >= PLAIN_SHARE * cloth.sumOf { it.share }) {
            return plain
        }
        val main = vivid.maxBy { it.share }
        return cloth.filter { part ->
            val distance = abs(part.hue - main.hue).let { min(it, 64 - it) }
            !(distance > OTHER_HUE && part.saturation >= STRONG_SATURATION)
        }
    }

    private fun WornModel.area(face: Int): Double {
        val first = point(a[face])
        val normal = (point(b[face]) - first) cross (point(c[face]) - first)
        return kotlin.math.sqrt(normal dot normal) / 2
    }
}
