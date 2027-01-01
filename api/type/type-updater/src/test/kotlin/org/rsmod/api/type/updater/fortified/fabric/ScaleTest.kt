package org.rsmod.api.type.updater.fortified.fabric

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.armor
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.at

class ScaleTest {
    @Test
    fun `a scale has two points at the top, two in the middle and a tip`() {
        val scales = find(armor { row(4) })
        assertEquals(4, scales.size)
        for ((index, scale) in scales.withIndex()) {
            val x = 12 * index
            assertEquals(listOf(at(x - 3, -150, -10), at(x + 3, -150, -10)), scale.top)
            assertEquals(listOf(at(x - 5, -144, -10), at(x + 5, -144, -10)), scale.wide)
            assertEquals(at(x, -138, -10), scale.tip)
            assertEquals(3, scale.faces.size)
        }
    }

    @Test
    fun `scales that touch each other at a corner are not taken for one`() {
        val model = armor {
            row(4)
            for (x in 0 until 4) {
                // Next to the widest part of the first ones, and below their tip.
                scale(12 * x + 10, -150)
                scale(12 * x + 3, -138)
            }
        }
        val scales = find(model)
        assertEquals(12, scales.size)
        assertTrue(scales.any { it.tip in scales.flatMap(Scale::top) })
        assertEquals(12, scales.map { it.tip }.toSet().size)
    }

    @Test
    fun `scales with a tip in another colour are found as well`() {
        val model = armor { row(4, tipColour = OTHER) }
        val scales = find(model)
        assertEquals(4, scales.size)
        for (scale in scales) {
            val colours = scale.faces.map { model.colours[it.index] }
            assertEquals(listOf(TestArmor.CLOTH, TestArmor.CLOTH, OTHER), colours)
            assertEquals(-138.0, scale.tip.y)
        }
        // Without the tips there is nothing that looks like a scale.
        val tops = model.clothFaces().filter { model.colours[it.index] != OTHER }
        assertEquals(emptyList<Scale>(), Scale.findAll(tops))
    }

    @Test
    fun `a few faces that look like scales are not enough`() {
        assertEquals(emptyList<Scale>(), find(armor { row(Scale.SMALLEST_COUNT - 1) }))
        assertEquals(Scale.SMALLEST_COUNT, find(armor { row(Scale.SMALLEST_COUNT) }).size)
    }

    @Test
    fun `only the colour with the most scales counts`() {
        val model = armor {
            row(5)
            for (x in 0 until 4) {
                scale(12 * x, -120, colour = OTHER)
            }
        }
        assertEquals(List(5) { -150.0 }, find(model).map { it.top[0].y })
    }

    @Test
    fun `other shapes are not scales`() {
        val model = armor {
            for (x in listOf(0, 30, 60, 90)) {
                // A square, and three faces where the lowest point is not a tip.
                panel(listOf(x, x + 8), listOf(-150, -140))
                val (left, right) = at(x, -120, -10) to at(x + 8, -120, -10)
                val (lowLeft, lowRight) = at(x, -110, -10) to at(x + 8, -110, -10)
                face(listOf(left, right, lowLeft))
                face(listOf(right, lowRight, lowLeft))
                face(listOf(right, at(x + 14, -109, -10), lowRight))
            }
        }
        assertEquals(emptyList<Scale>(), find(model))
    }

    @Test
    fun `scales know if they are large and on which side they are`() {
        val front = find(armor { row(4, height = 20) })
        assertTrue(front.all { it.isLarge && it.isInFront })
        val back = find(armor { row(4, outward = TestArmor.BACK) })
        assertEquals(4, back.size)
        assertFalse(back.any { it.isLarge || it.isInFront })
    }

    private fun find(model: WornModel): List<Scale> = Scale.findAll(model.clothFaces())

    /** Scales next to each other that do not touch. */
    private fun TestArmor.row(
        count: Int,
        height: Int = 12,
        outward: Vec = TestArmor.FRONT,
        tipColour: Int = TestArmor.CLOTH,
    ) {
        for (x in 0 until count) {
            scale(12 * x, -150, height, outward, tipColour = tipColour)
        }
    }

    private companion object {
        val OTHER = ClientColour.of(hue = 7, saturation = 4, lightness = 40)
    }
}
