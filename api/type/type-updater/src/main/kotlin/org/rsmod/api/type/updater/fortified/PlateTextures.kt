package org.rsmod.api.type.updater.fortified

import io.netty.buffer.Unpooled
import kotlin.math.roundToInt
import org.openrs2.buffer.use
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.type.updater.fortified.fabric.ThreadTextures
import org.rsmod.game.type.obj.FortifiedLook
import org.rsmod.game.type.obj.FortifiedTextures

/**
 * Draws the textures of [FortifiedTextures] and writes them to the cache of the client, where every
 * texture is a small file that points to a sprite with the pixels.
 *
 * A plain metal has to look like a face that just has the colour of that metal, but the client does
 * not light them in the same way. With `light` from 0 to 1, and `gamma` for its brightness setting:
 * - For colours it makes the colour darker first, and applies the setting to the result: `(colour *
 *   light) ^ gamma`.
 * - For textures it applies the setting when it loads them, and makes them darker after that:
 *   `texture ^ gamma * light`.
 *
 * These are the same if `texture = colour * light / light ^ (1 / gamma)`. A texture can only have
 * one brightness, so that is used with the default setting and the light that most of a player is
 * in. Everything else comes out close to it: the sides in the dark are a little darker.
 */
public object PlateTextures {
    /** The sprite of the first texture. The game itself does not use any after 6,413. */
    public const val FIRST_SPRITE: Int = 6_500

    /** The default brightness setting of the client. */
    internal const val GAMMA = 0.8

    /** The client lights faces from 0 to 128. */
    internal const val FULL_LIGHT = 128.0

    /** The light that plates on a player are in on average. */
    internal const val COMMON_LIGHT = 84.0

    /** The client does not draw black pixels. */
    internal const val SEE_THROUGH = 0

    /** The direction that a texture moves in, like the one of a fire cape. */
    private const val DOWN = 1

    private const val PLAIN_WIDTH = 64

    /** @property speed how many pixels it moves down in every 20 milliseconds. */
    internal class Texture(
        val id: Int,
        val width: Int,
        val pixels: IntArray,
        val colour: Int,
        val speed: Int = 0,
    ) {
        val hasHoles: Boolean = SEE_THROUGH in pixels

        val sprite: Int
            get() = FIRST_SPRITE + id - FortifiedTextures.ids.first
    }

    public fun encodeAll(js5Cache: Cache) {
        for (texture in createAll()) {
            Unpooled.wrappedBuffer(encodeSprite(texture.width, texture.pixels)).use { sprite ->
                js5Cache.write(Js5Archives.SPRITES, texture.sprite, file = 0, sprite)
            }
            Unpooled.wrappedBuffer(encodeTexture(texture)).use { data ->
                js5Cache.write(Js5Archives.TEXTURES, group = 0, file = texture.id, data)
            }
        }
    }

    internal fun createAll(): List<Texture> {
        val metals = 0 until FortifiedLook.METALS
        val worn =
            listOf(false, true).flatMap { isBlighted ->
                val brightness = if (isBlighted) PlateColours.BLIGHTED_BRIGHTNESS else 1.0
                metals.flatMap { metal ->
                    val colour = PlateColours.metal[metal]
                    val studs = PlateColours.studs[metal]
                    listOf(
                        plain(FortifiedTextures.metal(metal, isBlighted), colour, brightness),
                        plain(FortifiedTextures.metalStuds(metal, isBlighted), studs, brightness),
                    )
                }
            }
        val gems = metals.map { plain(FortifiedTextures.gemStuds(it), PlateColours.gems[it]) }
        val fabrics = FortifiedTextures.Fabric.entries.flatMap { ThreadTextures.createAll(it) }
        return (worn + gems + fabrics).sortedBy { it.id }
    }

    private fun plain(id: Int, colour: Int, brightness: Double = 1.0): Texture {
        val pixel = pixel(colour, brightness)
        return Texture(
            id = id,
            width = PLAIN_WIDTH,
            pixels = IntArray(PLAIN_WIDTH * PLAIN_WIDTH) { pixel },
            colour = averageColour(colour, brightness),
        )
    }

    /** What the client uses in places where it does not draw the texture itself. */
    internal fun averageColour(colour: Int, brightness: Double): Int {
        val lightness = (ClientColour.lightness(colour) * brightness).roundToInt()
        return ClientColour.withLightness(colour, lightness.coerceIn(ClientColour.LIGHTNESS))
    }

    /** See [PlateTextures] for what this does. */
    internal fun pixel(colour: Int, brightness: Double): Int {
        val light = COMMON_LIGHT / FULL_LIGHT
        // The client rounds the lightness of colours down, which is half a step on average.
        val lightness = ClientColour.lightness(colour) * brightness * light - 0.5
        val darkest = ClientColour.LIGHTNESS.first.toDouble()
        val rgb = ClientColour.rgb(colour, lightness.coerceAtLeast(darkest))
        val scale = 1 / StrictMath.pow(light, 1 / GAMMA)
        // Black would be see-through.
        val (red, green, blue) = rgb.map { (it * scale * 256).roundToInt().coerceIn(1, 255) }
        return (red shl 16) or (green shl 8) or blue
    }

    /** One image that uses a list of colours, where the first colour is always see-through. */
    internal fun encodeSprite(width: Int, pixels: IntArray): ByteArray {
        val colours = pixels.distinct() - SEE_THROUGH
        require(colours.size < 256) { "Too many colours: ${colours.size}" }
        val numbers = (listOf(SEE_THROUGH) + colours).withIndex().associate { it.value to it.index }
        val buf = Unpooled.buffer()
        buf.writeByte(0)
        pixels.forEach { buf.writeByte(numbers.getValue(it)) }
        colours.forEach(buf::writeMedium)
        buf.writeShort(width)
        buf.writeShort(width)
        buf.writeByte(colours.size)
        // The place of the image in the sprite, and then its size.
        buf.writeShort(0)
        buf.writeShort(0)
        buf.writeShort(width)
        buf.writeShort(width)
        buf.writeShort(1)
        return buf.use { ByteArray(it.readableBytes()).also(it::readBytes) }
    }

    internal fun encodeTexture(texture: Texture): ByteArray {
        val buf = Unpooled.buffer()
        buf.writeShort(texture.sprite)
        buf.writeShort(texture.colour)
        buf.writeByte(if (texture.hasHoles) 0 else 1)
        buf.writeByte(if (texture.speed > 0) DOWN else 0)
        buf.writeByte(texture.speed)
        return buf.use { ByteArray(it.readableBytes()).also(it::readBytes) }
    }
}
