package org.rsmod.api.type.updater.fortified

import org.rsmod.game.type.obj.FortifiedLook

/**
 * The colours of plates on worn armor, from iron to runite. They are the same as the ones of the
 * plates in the inventory, and a test in the smithing module checks that.
 */
public object PlateColours {
    public val metal: List<Int> = listOf(40, 74, 43_304, 21_669, 36_141)

    /** The colours of the studs on normal plates. */
    public val studs: List<Int> = listOf(53, 99, 43_317, 21_681, 36_156)

    /** The colours of sapphires, emeralds, rubies, diamonds and dragonstones. */
    public val gems: List<Int> = listOf(42_964, 21_460, 954, 127, 50_752)

    /** Blighted plates look the same as normal ones, but much darker. */
    public const val BLIGHTED_BRIGHTNESS: Double = 0.34

    init {
        check(listOf(metal, studs, gems).all { it.size == FortifiedLook.METALS })
    }
}

/** A colour in the format of the client: 6 bits hue, 3 bits saturation and 7 bits lightness. */
internal object ClientColour {
    /** The client never makes a face darker or brighter than this. */
    val LIGHTNESS = 2..126

    /** The client replaces these with the hair, skin and clothes colours of the player. */
    val OF_PLAYER = setOf(6_798, 8_741, 25_238, 4_626, 4_550, 55_232, 9_104, 65_535)

    fun of(hue: Int, saturation: Int, lightness: Int): Int =
        (hue shl 10) or (saturation shl 7) or lightness

    fun hue(hsl: Int): Int = hsl shr 10 and 0x3F

    fun saturation(hsl: Int): Int = hsl shr 7 and 0x7

    fun lightness(hsl: Int): Int = hsl and 0x7F

    fun withLightness(hsl: Int, lightness: Int): Int = (hsl and 0x7F.inv()) or lightness

    /** Returns the same number for all shades of a colour. All greys count as the same one. */
    fun withoutLightness(hsl: Int): Int = if (saturation(hsl) == 0) 0 else withLightness(hsl, 0)

    /**
     * Returns the red, green and blue that the client shows for the hue and saturation of [hsl]
     * with any [lightness], from `0.0` to `1.0`. This is before it applies the brightness setting.
     */
    fun rgb(hsl: Int, lightness: Double): List<Double> {
        val hue = hue(hsl) / 64.0 + 0.0078125
        val saturation = saturation(hsl) / 8.0 + 0.0625
        val light = lightness / 128
        val high =
            if (light < 0.5) {
                light * (1 + saturation)
            } else {
                light + saturation - light * saturation
            }
        val low = 2 * light - high
        return listOf(hue + 1.0 / 3, hue, hue - 1.0 / 3).map { part(low, high, it) }
    }

    private fun part(low: Double, high: Double, hue: Double): Double {
        val place = (hue + 1) % 1
        return when {
            6 * place < 1 -> low + (high - low) * 6 * place
            2 * place < 1 -> high
            3 * place < 2 -> low + (high - low) * (2.0 / 3 - place) * 6
            else -> low
        }
    }
}
