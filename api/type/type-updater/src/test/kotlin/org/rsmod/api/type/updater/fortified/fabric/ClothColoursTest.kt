package org.rsmod.api.type.updater.fortified.fabric

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.armor

class ClothColoursTest {
    @Test
    fun `the red trim of a dark robe is not cloth`() {
        val robe = mapOf(BLACK to 42, RED to 33, DARK_GREY to 21, SKIN to 4)
        assertEquals(setOf(BLACK, DARK_GREY), cloth(robe, hasTrims = true))
        // There is nothing like that on dragonhide, where all large parts are hide.
        assertEquals(setOf(BLACK, DARK_GREY, RED), cloth(robe, hasTrims = false))
    }

    @Test
    fun `a white robe is cloth, and a white collar is not`() {
        assertEquals(setOf(WHITE), cloth(mapOf(WHITE to 66, RED to 20, PLAIN_BLUE to 4)))
        assertEquals(setOf(PLAIN_BLUE), cloth(mapOf(PLAIN_BLUE to 70, WHITE to 30)))
        assertEquals(setOf(WHITE), cloth(mapOf(WHITE to 100)))
    }

    @Test
    fun `everything colourful is a trim as soon as a quarter of the cloth is plain`() {
        assertEquals(setOf(PLAIN_BLUE), cloth(mapOf(GOLD to 75, PLAIN_BLUE to 25)))
        assertEquals(setOf(GOLD, PLAIN_BLUE), cloth(mapOf(GOLD to 80, PLAIN_BLUE to 20)))
        // Skin and white parts are no cloth, so they do not count here.
        val robe = mapOf(GOLD to 30, PLAIN_BLUE to 12, WHITE to 40, SKIN to 18)
        assertEquals(setOf(PLAIN_BLUE), cloth(robe))
    }

    @Test
    fun `colourful robes only lose the trims in another strong colour`() {
        val darkRed = ClientColour.of(hue = 62, saturation = 6, lightness = 25)
        val paleGreen = ClientColour.of(hue = 20, saturation = 4, lightness = 40)
        val robe = mapOf(RED to 50, darkRed to 15, GOLD to 20, paleGreen to 15)
        // Hues go around in a circle, so 62 is close to the 0 of red.
        assertEquals(setOf(RED, darkRed, paleGreen), cloth(robe))
    }

    @Test
    fun `colours are judged by what they look like in the game`() {
        val robe = mapOf(PLAIN_BLUE to 60, DARK_GREY to 40)
        val models = listOf(model(robe))
        val dyed = ClothColours.of(models, hasTrims = true) { if (it == DARK_GREY) RED else it }
        assertEquals(setOf(PLAIN_BLUE), dyed)
        // The result still has the colours that are in the model.
        val black = ClothColours.of(models, hasTrims = true) { if (it == DARK_GREY) BLACK else it }
        assertEquals(setOf(PLAIN_BLUE, DARK_GREY), black)
    }

    @Test
    fun `small parts are details, but the scales of blessed dragonhide are small too`() {
        val armor = mapOf(PLAIN_BLUE to 92, BLACK to 5, DARK_GREY to 3)
        assertEquals(setOf(PLAIN_BLUE), cloth(armor, hasTrims = true))
        assertEquals(setOf(PLAIN_BLUE, BLACK), cloth(armor, hasTrims = false))
        // Everything counts if there is nothing but small parts.
        val patches = (0 until 25).associate { ClientColour.of(40, 2, 10 + it) to 4 }
        assertEquals(patches.keys, cloth(patches, hasTrims = true))
    }

    @Test
    fun `hidden faces and the colours of the player do not count`() {
        val model = armor {
            patch(0, 10, PLAIN_BLUE)
            // The client replaces this one with the colour that the player chose.
            patch(1, 20, ClientColour.OF_PLAYER.first())
            patch(2, 90, BLACK, alpha = 254)
        }
        assertEquals(setOf(PLAIN_BLUE), ClothColours.of(listOf(model), true) { it })
    }

    @Test
    fun `textures have a code of their own and are never trims`() {
        val model = armor {
            patch(0, 60, PLAIN_BLUE)
            patch(1, 40, RED, texture = 31)
        }
        assertEquals(listOf(PLAIN_BLUE, -32), (0..1).map { ClothColours.code(model, it) })
        // The colour below a texture is never drawn.
        assertEquals(setOf(PLAIN_BLUE, -32), ClothColours.of(listOf(model), true) { it })
    }

    private fun cloth(armor: Map<Int, Int>, hasTrims: Boolean = true): Set<Int> =
        ClothColours.of(listOf(model(armor)), hasTrims) { it }

    /** A face for every colour, with these areas. */
    private fun model(armor: Map<Int, Int>) = armor {
        armor.entries.forEachIndexed { index, (colour, area) -> patch(index, area, colour) }
    }

    private fun TestArmor.patch(
        index: Int,
        area: Int,
        colour: Int,
        texture: Int = -1,
        alpha: Int = 0,
    ) {
        val top = Vec(20.0 * index, -150.0, -10.0)
        val corners = listOf(top, top + Vec(10.0, 0.0, 0.0), top + Vec(0.0, 1.0 * area, 0.0))
        face(corners, colour = colour, texture = texture, alpha = alpha)
    }

    private companion object {
        val BLACK = ClientColour.of(hue = 0, saturation = 0, lightness = 4)
        val DARK_GREY = ClientColour.of(hue = 0, saturation = 1, lightness = 20)
        val PLAIN_BLUE = ClientColour.of(hue = 40, saturation = 3, lightness = 30)
        val WHITE = ClientColour.of(hue = 0, saturation = 0, lightness = 120)
        val RED = ClientColour.of(hue = 0, saturation = 7, lightness = 28)
        val GOLD = ClientColour.of(hue = 7, saturation = 7, lightness = 74)
        val SKIN = ClientColour.of(hue = 4, saturation = 3, lightness = 70)
    }
}
