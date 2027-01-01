package org.rsmod.api.type.updater.fortified

import io.netty.buffer.Unpooled
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.openrs2.cache.Cache
import org.openrs2.cache.DiskStore
import org.openrs2.cache.Store
import org.rsmod.api.cache.Js5Archives
import org.rsmod.game.type.obj.FortifiedLook
import org.rsmod.game.type.obj.FortifiedTextures

class PlateTexturesTest {
    private val textures = PlateTextures.createAll().associateBy { it.id }

    @Test
    fun `there is a texture for every look`() {
        assertEquals(FortifiedTextures.ids.toList(), textures.keys.toList())
        for (texture in textures.values) {
            // The client can not use any other size.
            assertTrue(texture.width == 64 || texture.width == 128)
            assertEquals(texture.width * texture.width, texture.pixels.size)
            assertTrue(texture.pixels.all { it in 0..0xFFFFFF })
            val lightness = ClientColour.lightness(texture.colour)
            assertTrue(lightness in ClientColour.LIGHTNESS)
        }
    }

    @Test
    fun `plates are solid and do not move, and only threads have something see-through`() {
        val threads = (FortifiedTextures.EDGES..FortifiedTextures.ids.last).toSet()
        for (texture in textures.values) {
            val isThread = texture.id in threads
            assertEquals(isThread, PlateTextures.SEE_THROUGH in texture.pixels) { "${texture.id}" }
            assertEquals(isThread, texture.hasHoles) { "${texture.id}" }
            assertEquals(isThread, texture.speed > 0) { "${texture.id}" }
            assertEquals(!isThread, texture.pixels.distinct().size == 1) { "${texture.id}" }
        }
    }

    /**
     * Compares both ways that the client colours a face, see [PlateTextures]. This is how it looks
     * in the rasterizer, where every texture is used through a list of 128 levels of light.
     */
    @Test
    fun `plain metal looks the same as a face with the colour of that metal`() {
        for (metal in 0 until FortifiedLook.METALS) {
            val colour = PlateColours.metal[metal]
            val pixel = textures.getValue(FortifiedTextures.metal(metal, false)).pixels.first()
            for (light in 48..120) {
                val lightness = (ClientColour.lightness(colour) * light shr 7).coerceIn(2, 126)
                val plain =
                    ClientColour.rgb(colour, lightness.toDouble()).map { it.pow(GAMMA) * 256 }
                val textured =
                    listOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF).map {
                        floor((it / 256.0).pow(GAMMA) * 256) * light / 128
                    }
                for ((expected, actual) in plain.zip(textured)) {
                    val difference = abs(expected - actual)
                    assertTrue(difference <= 3 + expected * 0.11) {
                        "$metal in light $light: $expected, $actual"
                    }
                }
            }
        }
    }

    @Test
    fun `blighted metal is much darker and its studs have no colour of a gem`() {
        for (metal in 0 until FortifiedLook.METALS) {
            val pairs =
                listOf(
                    FortifiedTextures.metal(metal, false) to FortifiedTextures.metal(metal, true),
                    FortifiedTextures.metalStuds(metal, false) to
                        FortifiedTextures.metalStuds(metal, true),
                )
            for ((normal, blighted) in pairs) {
                val share = brightness(blighted) / brightness(normal)
                assertTrue(share in 0.25..0.42) { "$normal, $blighted: $share" }
            }
        }
    }

    @Test
    fun `studs of every gem can be told apart`() {
        val colours =
            (0 until FortifiedLook.METALS).map {
                textures.getValue(FortifiedTextures.gemStuds(it)).pixels.first()
            }
        for ((index, colour) in colours.withIndex()) {
            for (other in colours.drop(index + 1)) {
                val difference =
                    listOf(16, 8, 0).sumOf {
                        abs((colour shr it and 0xFF) - (other shr it and 0xFF))
                    }
                assertTrue(difference > 120) { "$colour, $other" }
            }
        }
    }

    @Test
    fun `sprites have the format of the client`() {
        val pixels = intArrayOf(0x010203, 0x0A0B0C, 0x0A0B0C, 0x010203)
        val expected =
            listOf(0, 1, 2, 2, 1, 1, 2, 3, 10, 11, 12) +
                listOf(0, 2, 0, 2, 2, 0, 0, 0, 0, 0, 2, 0, 2, 0, 1)
        assertEquals(expected, PlateTextures.encodeSprite(2, pixels).map(Byte::toInt))
        // See-through pixels are always the first colour, which is not in the list.
        val holes = PlateTextures.encodeSprite(2, intArrayOf(0x010203, 0, 0, 0x010203))
        assertEquals(listOf(0, 1, 0, 0, 1, 1, 2, 3), holes.take(8).map(Byte::toInt))
        val many = IntArray(64 * 64) { it % 256 + 1 }
        assertThrows<IllegalArgumentException> { PlateTextures.encodeSprite(64, many) }
    }

    @Test
    fun `textures have the format of the client`() {
        fun encode(pixel: Int, speed: Int): List<Byte> {
            val id = FortifiedTextures.ids.first + 2
            val texture = PlateTextures.Texture(id, 1, intArrayOf(pixel), 36_141, speed)
            return PlateTextures.encodeTexture(texture).toList()
        }
        // The sprite, the colour, if it is solid, the direction that it moves in and how fast.
        assertEquals(listOf<Byte>(25, 102, -115, 45, 1, 0, 0), encode(pixel = 5, speed = 0))
        assertEquals(listOf<Byte>(25, 102, -115, 45, 0, 1, 3), encode(pixel = 0, speed = 3))
    }

    @Test
    fun `textures point to their own sprites in the cache`(@TempDir directory: Path) {
        DiskStore.create(directory).use { it.create(Store.ARCHIVESET) }
        Cache.open(directory).use { cache ->
            val other = Unpooled.wrappedBuffer(byteArrayOf(1, 2, 3))
            cache.write(Js5Archives.TEXTURES, group = 0, file = 129, other)
            PlateTextures.encodeAll(cache)
        }
        Cache.open(directory).use { cache ->
            val files = cache.list(Js5Archives.TEXTURES, 0).asSequence().map { it.id }.toList()
            assertEquals(listOf(129) + FortifiedTextures.ids, files)
            for (texture in textures.values) {
                val file = cache.read(Js5Archives.TEXTURES, group = 0, file = texture.id)
                val sprite = file.readUnsignedShort()
                assertEquals(texture.colour, file.readUnsignedShort())
                assertEquals(!texture.hasHoles, file.readBoolean())
                assertEquals(texture.speed > 0, file.readBoolean())
                assertEquals(texture.speed, file.readByte().toInt())
                file.release()
                val image = cache.read(Js5Archives.SPRITES, sprite, file = 0)
                assertEquals(0, image.readByte())
                val places = IntArray(texture.pixels.size) { image.readUnsignedByte().toInt() }
                val colours = listOf(0) + List(places.max()) { image.readUnsignedMedium() }
                image.release()
                val read = IntArray(places.size) { colours[places[it]] }
                assertArrayEquals(texture.pixels, read)
            }
        }
    }

    private fun brightness(id: Int): Double =
        textures
            .getValue(id)
            .pixels
            .map { (it shr 16) + (it shr 8 and 0xFF) + (it and 0xFF) }
            .average()

    private companion object {
        const val GAMMA = PlateTextures.GAMMA
    }
}
