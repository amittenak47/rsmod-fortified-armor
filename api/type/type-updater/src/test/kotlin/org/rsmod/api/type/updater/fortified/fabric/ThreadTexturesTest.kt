package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.PlateTextures
import org.rsmod.game.type.obj.FortifiedLook
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.FortifiedTextures.Fabric

class ThreadTexturesTest {
    private val textures =
        Fabric.entries.flatMap { ThreadTextures.createAll(it) }.associateBy { it.id }

    private val threads = all(FortifiedTextures::thread)
    private val edges = all(FortifiedTextures::edge)

    @Test
    fun `every texture is a single thread with nothing around it`() {
        assertEquals(30, textures.size)
        assertEquals(textures.keys, (threads + edges).map { it.id }.toSet())
        for (texture in textures.values) {
            assertTrue(texture.hasHoles)
            val widths =
                texture.rows().map { row ->
                    val drawn = row.indices.filter { row[it] != PlateTextures.SEE_THROUGH }
                    // There is no gap in it, not even where blighted metal is almost black.
                    assertEquals((drawn.first()..drawn.last()).toList(), drawn)
                    val middle = (drawn.first() + drawn.last() + 1) / 2.0 / texture.width
                    assertEquals(ThreadTextures.MIDDLE, middle, 0.01)
                    drawn.size.toDouble() / texture.width
                }
            assertEquals(ThreadTextures.WIDTH, widths.min(), 0.02)
            // It is wider where the light is, and still leaves most of the armor free.
            assertTrue(widths.max() in 1.5 * ThreadTextures.WIDTH..2.1 * ThreadTextures.WIDTH)
        }
    }

    @Test
    fun `the client can store the colours and moves all of them`() {
        for (texture in textures.values) {
            assertTrue(texture.pixels.distinct().size <= 255) { "${texture.id}" }
            assertTrue(texture.speed > 0)
            // The client can not use any other size for textures that move.
            assertEquals(128, texture.width)
        }
    }

    @Test
    fun `there is one streak of light, which fades in and out`() {
        for (texture in textures.values) {
            val light = light(texture)
            // Goes once around the texture, because it is repeated.
            val changes = light.indices.count { (light[it] > 0.5) != (light[(it + 1) % 128] > 0.5) }
            assertEquals(2, changes) { "${texture.id}" }
            assertTrue(light.count { it > 0.5 } in 10..40) { "${texture.id}" }
            assertTrue(light.count { it < 0.1 } > 50) { "${texture.id}" }
        }
    }

    @Test
    fun `there is no seam where a texture is repeated`() {
        for (texture in textures.values) {
            val rows = texture.rows()
            fun change(from: Int, to: Int) =
                rows[from].zip(rows[to]) { a, b -> difference(a, b) }.sum()
            val inside = (0 until 127).maxOf { change(it, it + 1) }
            assertTrue(change(127, 0) <= inside) { "${texture.id}: ${change(127, 0)}, $inside" }
        }
        // Long threads start and end dark.
        for (texture in threads) {
            val light = light(texture)
            assertTrue((light.take(20) + light.takeLast(20)).all { it < 0.1 }) { "${texture.id}" }
        }
    }

    @Test
    fun `the light on edges comes half a texture later than the one in threads`() {
        for ((thread, edge) in threads.zip(edges)) {
            val (first, second) = listOf(thread, edge).map { light(it).brightest() }
            assertEquals(64, Math.floorMod(second - first, 128), "${edge.id}")
        }
    }

    @Test
    fun `threads next to each other are never lit at the same time`() {
        for (texture in threads) {
            val light = light(texture)
            for (number in -30..30) {
                val delay = MetalFabric.phase(number + 1) - MetalFabric.phase(number)
                val rows = Math.floorMod((delay * 128).toInt(), 128)
                for (row in 0 until 128) {
                    val both = minOf(light[row], light[(row + rows) % 128])
                    assertTrue(both < 0.2) { "${texture.id}, $number: $both" }
                }
            }
        }
        // It also works for threads to the left of the first one.
        assertTrue((-100..100).all { MetalFabric.phase(it) in 0.0..<1.0 })
    }

    @Test
    fun `light around something never runs over two threads next to each other`() {
        for (count in 3..30) {
            val phases = (0 until count).map { MetalFabric.phaseAround(it, count) }
            assertTrue(phases.all { it in 0.0..<1.0 }) { "$count: $phases" }
            for ((number, phase) in phases.withIndex()) {
                val next = phases[(number + 1) % count]
                val between = (next - phase + 1) % 1
                assertTrue(between in 0.24..0.76) { "$count: $phases" }
            }
            assertEquals(phases, (0 until count).map { MetalFabric.phaseAround(it - count, count) })
        }
    }

    @Test
    fun `the light of enchanted fabric has the colour of its gem`() {
        for (metal in 0 until FortifiedLook.METALS) {
            val normal = textures.getValue(FortifiedTextures.thread(metal, Fabric.Normal))
            val enchanted = textures.getValue(FortifiedTextures.thread(metal, Fabric.Enchanted))
            val light = light(normal)
            val lit = light.brightest()
            val dark = light.indices.first { it > 10 && light[it] < 0.01 }
            // Without light it is the same metal.
            assertArrayEquals(normal.rows()[dark], enchanted.rows()[dark])
            assertFalse(normal.rows()[lit].contentEquals(enchanted.rows()[lit])) { "$metal" }
        }
        // All gems can be told apart.
        val lit =
            (0 until FortifiedLook.METALS).map { metal ->
                val texture = textures.getValue(FortifiedTextures.thread(metal, Fabric.Enchanted))
                colour(texture.rows()[texture.width / 2])
            }
        for ((index, colour) in lit.withIndex()) {
            for (other in lit.drop(index + 1)) {
                val difference = colour.zip(other) { a, b -> abs(a - b) }.sum()
                assertTrue(difference > 60) { "$colour, $other" }
            }
        }
    }

    @Test
    fun `blighted fabric is much darker, with and without light`() {
        for (metal in 0 until FortifiedLook.METALS) {
            for (kind in listOf(FortifiedTextures::thread, FortifiedTextures::edge)) {
                val normal = textures.getValue(kind(metal, Fabric.Normal)).rows().map(::brightness)
                val blighted =
                    textures.getValue(kind(metal, Fabric.Blighted)).rows().map(::brightness)
                // Normal light is often as bright as a colour can be, so it can not lose as much.
                for (row in normal.indices) {
                    val share = blighted[row] / normal[row]
                    assertTrue(share in 0.3..0.65) { "$metal, $row: $share" }
                }
            }
        }
    }

    @Test
    fun `textures are the same every time`() {
        for (fabric in Fabric.entries) {
            for (texture in ThreadTextures.createAll(fabric)) {
                assertArrayEquals(textures.getValue(texture.id).pixels, texture.pixels)
            }
        }
    }

    private fun all(id: (Int, Fabric) -> Int): List<PlateTextures.Texture> =
        Fabric.entries.flatMap { fabric ->
            (0 until FortifiedLook.METALS).map { textures.getValue(id(it, fabric)) }
        }

    private fun PlateTextures.Texture.rows(): List<IntArray> =
        pixels.toList().chunked(width).map(List<Int>::toIntArray)

    /**
     * How much light there is in every row, from `0` to `1`. The folds of the braid do not count.
     */
    private fun light(texture: PlateTextures.Texture): List<Double> {
        val widths = texture.rows().map { row -> row.count { it != PlateTextures.SEE_THROUGH } }
        val (narrow, wide) = widths.min() to widths.max()
        return widths.map { (it - narrow).toDouble() / (wide - narrow) }
    }

    /** The middle of the rows with the most light. */
    private fun List<Double>.brightest(): Int {
        // Starts where it is dark, as the streak on an edge goes over the end of the texture.
        val start = indices.first { this[it] == 0.0 }
        val lit = indices.filter { this[(start + it) % size] == 1.0 }
        return (start + (lit.first() + lit.last() + 1) / 2) % size
    }

    private fun colour(row: IntArray): List<Double> {
        val drawn = row.filter { it != PlateTextures.SEE_THROUGH }
        return listOf(16, 8, 0).map { shift -> drawn.map { it shr shift and 0xFF }.average() }
    }

    private fun brightness(row: IntArray): Double = colour(row).sum()

    private fun difference(first: Int, second: Int): Int =
        listOf(16, 8, 0).sumOf { abs((first shr it and 0xFF) - (second shr it and 0xFF)) }
}
