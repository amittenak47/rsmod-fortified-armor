package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.PlateColours
import org.rsmod.api.type.updater.fortified.PlateMath
import org.rsmod.api.type.updater.fortified.PlateTextures
import org.rsmod.game.type.obj.FortifiedLook
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.FortifiedTextures.Fabric

/**
 * Draws the braided threads of metal fabric, like carbon fiber. Every texture has a single thread
 * from top to bottom, and everything next to it is see-through.
 *
 * The client moves these textures down all the time. A short part of the thread is bright and
 * wider, and that streak of light runs along it. Its colour changes a little from one end to the
 * other, like the foil on a holographic card. Every thread starts at another time, so only some of
 * them are lit.
 */
internal object ThreadTextures {
    /**
     * How much of a model one texture covers from top to bottom, and from one streak to another.
     */
    const val LENGTH: Int = 90

    /**
     * Where the middle of the thread is, and how wide it is without any light. Both are a part of
     * the texture, from its left side.
     */
    const val MIDDLE: Double = 1.0 / 6
    const val WIDTH: Double = 0.13

    private const val PIXELS = 128

    /** The light takes 2.56 seconds from the top of the texture to the bottom. */
    private const val SPEED = 1

    /** How many stitches of the braid there are in one texture. */
    private const val STITCHES = 14
    private const val STITCHES_ON_EDGE = 2

    /** How much wider a thread is where the light is. */
    private const val SWELL = 0.9

    /** How bright a thread is while there is no light on it. */
    private const val AT_REST = 0.6

    /** How many colours there are from the front of a streak of light to its end. */
    private const val HUES = 10

    /** A sprite can only have 255 colours, so there are not more steps than these. */
    private const val STEPS_OF_LIGHT = 10
    private const val STEPS_OF_BRAID = 4

    /** Colours that stand out on hide and cloth, from iron to runite. */
    private val metals =
        listOf(
            ClientColour.of(hue = 4, saturation = 1, lightness = 50),
            ClientColour.of(hue = 0, saturation = 0, lightness = 78),
            ClientColour.of(hue = 42, saturation = 3, lightness = 52),
            ClientColour.of(hue = 21, saturation = 3, lightness = 46),
            ClientColour.of(hue = 33, saturation = 4, lightness = 58),
        )

    /** The light in the threads, which is the same metal but glowing. */
    private val lights =
        listOf(
            ClientColour.of(hue = 5, saturation = 3, lightness = 96),
            ClientColour.of(hue = 0, saturation = 0, lightness = 124),
            ClientColour.of(hue = 42, saturation = 7, lightness = 92),
            ClientColour.of(hue = 21, saturation = 7, lightness = 84),
            ClientColour.of(hue = 32, saturation = 7, lightness = 96),
        )

    /** The light in enchanted fabric has the colour of the gem. */
    private val gemLights =
        PlateColours.gems.map { gem ->
            ClientColour.withLightness(gem, maxOf(ClientColour.lightness(gem), 84))
        }

    fun createAll(fabric: Fabric): List<PlateTextures.Texture> =
        (0 until FortifiedLook.METALS).flatMap { metal ->
            listOf(
                create(FortifiedTextures.thread(metal, fabric), metal, fabric, STITCHES, 0.5),
                create(FortifiedTextures.edge(metal, fabric), metal, fabric, STITCHES_ON_EDGE, 0.0),
            )
        }

    /** @param streak where the streak of light is, from `0` at the top to `1` at the bottom. */
    private fun create(
        id: Int,
        metal: Int,
        fabric: Fabric,
        stitches: Int,
        streak: Double,
    ): PlateTextures.Texture {
        val brightness =
            if (fabric == Fabric.Blighted) PlateColours.BLIGHTED_BRIGHTNESS * 1.3 else 1.0
        val light = if (fabric == Fabric.Enchanted) gemLights[metal] else lights[metal]
        return PlateTextures.Texture(
            id = id,
            width = PIXELS,
            pixels = draw(metals[metal], light, brightness, stitches, streak),
            colour = PlateTextures.averageColour(metals[metal], brightness),
            speed = SPEED,
        )
    }

    private fun draw(
        metal: Int,
        light: Int,
        brightness: Double,
        stitches: Int,
        streak: Double,
    ): IntArray {
        val lights = (0..HUES).map { PlateTextures.pixel(holographic(light, it), brightness * 1.3) }
        val white = PlateTextures.pixel(ClientColour.of(0, 0, 126), brightness)
        return IntArray(PIXELS * PIXELS) { pixel ->
            val x = (pixel % PIXELS + 0.5) / PIXELS
            val y = (pixel / PIXELS + 0.5) / PIXELS
            // From the middle of the streak to half a texture before and after it.
            val place = (y - streak + 1.5) % 1 - 0.5
            val pulse = pulse(place)
            val across = (x - MIDDLE) / (WIDTH / 2) / (1 + SWELL * pulse)
            if (abs(across) > 1) {
                PlateTextures.SEE_THROUGH
            } else {
                val braid = braid(across, y * stitches)
                val dull = PlateTextures.pixel(metal, AT_REST * brightness * braid)
                val hue = PlateMath.round((0.5 + place * 2.5) * HUES).coerceIn(0, HUES)
                val shine = steps(pulse * (1 - 0.3 * across * across), STEPS_OF_LIGHT)
                val core = steps(pulse * pulse * (1 - across * across) * 0.5, STEPS_OF_LIGHT)
                mix(mix(dull, lights[hue], shine), white, core) and COLOURS
            }
        }
    }

    /** Returns the light with another hue. Steel has no colour itself, but its light does. */
    private fun holographic(light: Int, step: Int): Int {
        val hue = ClientColour.hue(light) + 2 * step - HUES
        val saturation = ClientColour.saturation(light)
        val isGrey = saturation == 0
        return ClientColour.of(
            hue = Math.floorMod(if (isGrey) 6 * step else hue, 64),
            saturation = if (isGrey) 4 else saturation,
            lightness = ClientColour.lightness(light),
        )
    }

    /** How much light there is at this distance from the middle of a streak, from `0` to `1`. */
    private fun pulse(place: Double): Double =
        PlateMath.pow((1 + PlateMath.cos(360 * place)) / 2, 6.0)

    /** Two bundles of fiber that cross in the middle of the thread, with a fold at every stitch. */
    private fun braid(across: Double, along: Double): Double {
        val shifted = if (across < 0) along + across / 4 else along - across / 4 + 0.5
        val fold = ((shifted % 1 + 1) % 1 - 0.5) / 0.16
        return 1.1 - 0.34 * steps(PlateMath.pow(Math.E, -fold * fold), STEPS_OF_BRAID)
    }

    /** Leaves out small differences between colours. */
    private const val COLOURS = 0xF8F8F8

    private fun steps(value: Double, count: Int): Double =
        PlateMath.round(value * count).toDouble() / count

    private fun mix(first: Int, second: Int, share: Double): Int =
        listOf(16, 8, 0).fold(0) { colour, shift ->
            val from = first shr shift and 0xFF
            val to = second shr shift and 0xFF
            colour or (PlateMath.round(from + (to - from) * share) shl shift)
        }
}
