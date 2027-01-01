package org.rsmod.api.cache.types

import io.netty.buffer.ByteBuf
import io.netty.buffer.Unpooled
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.anim.AnimBase
import org.rsmod.api.cache.types.anim.AnimFrame
import org.rsmod.api.cache.types.seq.SeqTypeDecoder
import org.rsmod.api.cache.types.seq.SeqTypeEncoder
import org.rsmod.api.cache.types.spot.SpotanimTypeDecoder
import org.rsmod.api.cache.types.spot.SpotanimTypeEncoder
import org.rsmod.api.cache.util.encodeConfig
import org.rsmod.game.type.spot.SpotanimTypeBuilder

/** Writes all real animations of the game again, and checks that they still mean the same. */
class RealAnimationsTest {
    @Test
    fun `all bases stay the same`() {
        openCache().use { cache ->
            val groups = cache.list(Js5Archives.BASES).asSequence().map { it.id }.toList()
            assertTrue(groups.size > 2000) { "Bases: ${groups.size}" }
            for (group in groups) {
                val data = cache.read(Js5Archives.BASES, group, file = 0)
                val base = AnimBase.decode(data.duplicate())
                assertEquals(data, encode { AnimBase.encode(base, it) }) { "Base: $group" }
                data.release()
            }
        }
    }

    @Test
    fun `all frames stay the same`() {
        openCache().use { cache ->
            var count = 0
            for (group in cache.list(Js5Archives.ANIMS).asSequence().map { it.id }) {
                if (group == TOO_MANY_JOINTS) {
                    continue
                }
                for (file in cache.list(Js5Archives.ANIMS, group).asSequence().map { it.id }) {
                    val data = cache.read(Js5Archives.ANIMS, group, file)
                    val frame = AnimFrame.decode(data.duplicate())
                    val encoded = encode { AnimFrame.encode(frame, it) }
                    assertEquals(data, encoded) { "Frame: $group, $file" }
                    data.release()
                    count++
                }
            }
            assertTrue(count > 100_000) { "Frames: $count" }
        }
    }

    @Test
    fun `all seqs mean the same`() {
        openCache().use { cache ->
            val types = SeqTypeDecoder.decodeAll(cache)
            assertTrue(types.size > 12_000) { "Seqs: ${types.size}" }
            for (type in types.values) {
                val data = encode { it.encodeConfig { SeqTypeEncoder.encodeJs5(type, this) } }
                val builder = SeqTypeDecoder.decode(data).apply { internal = type.internalName }
                val decoded = builder.build(type.id)
                assertEquals(type, decoded)
                assertEquals(type.debugName, decoded.debugName)
            }
        }
    }

    @Test
    fun `all spotanims mean the same`() {
        openCache().use { cache ->
            val types = SpotanimTypeDecoder.decodeAll(cache)
            assertTrue(types.size > 3000) { "Spotanims: ${types.size}" }
            for (type in types.values) {
                val data = encode { SpotanimTypeEncoder.encodeJs5(type, it) }
                val builder = SpotanimTypeBuilder(type.internalName)
                while (data.isReadable) {
                    val code = data.readUnsignedByte().toInt()
                    SpotanimTypeDecoder.decode(builder, data, code)
                }
                assertEquals(type, builder.build(type.id))
            }
        }
    }

    private fun openCache(): Cache = Cache.open(Path.of(".data", "cache", "vanilla"))

    private fun encode(encode: (ByteBuf) -> Unit): ByteBuf = Unpooled.buffer().also(encode)

    private companion object {
        /**
         * The frames of this group have 256 joints, but the number is only one byte. So it says
         * `0`, and the client can not read them either.
         */
        const val TOO_MANY_JOINTS = 12_286
    }
}
