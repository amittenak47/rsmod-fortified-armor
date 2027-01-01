package org.rsmod.api.type.updater.fortified

import io.netty.buffer.ByteBuf
import io.netty.buffer.Unpooled
import org.openrs2.buffer.crc32
import org.openrs2.buffer.use
import org.openrs2.cache.Js5Compression
import org.openrs2.cache.Js5Index
import org.openrs2.cache.Store
import org.rsmod.api.cache.Js5Archives

/**
 * Adds thousands of models to the cache at once. This does the same as `Cache.write`, which takes
 * several times as long because it compresses them one after another.
 */
internal object PlateModelWriter {
    /** The [store] must not be open as a `Cache` at the same time, as that has its own index. */
    fun write(store: Store, models: Map<Int, ByteArray>) {
        if (models.isEmpty()) {
            return
        }
        val index =
            store.read(Store.ARCHIVESET, Js5Archives.MODELS).use { buf ->
                Js5Compression.uncompress(buf).use(Js5Index::read)
            }
        check(!index.hasDigests && !index.hasUncompressedChecksums) {
            "The index of the models has another format than expected."
        }

        val taken = models.filter { (id, data) -> id in index && !store.contains(id, data) }
        check(taken.isEmpty()) {
            "Ids for the models of plates are already used by other models: ${taken.keys}"
        }

        val packed = models.entries.toList().inParallel { (id, data) -> id to compress(data) }
        for ((id, buf) in packed) {
            val group = index.createOrGet(id)
            group.createOrGet(0)
            group.uncompressedLength = models.getValue(id).size
            group.length = buf.readableBytes()
            group.checksum = buf.crc32()
            group.version++
            buf.use {
                buf.writeShort(group.version)
                store.write(Js5Archives.MODELS, id, buf)
            }
        }
        index.version++
        Unpooled.buffer().use { buf ->
            index.write(buf)
            Js5Compression.compressBest(buf).use {
                store.write(Store.ARCHIVESET, Js5Archives.MODELS, it)
            }
        }
    }

    private fun compress(data: ByteArray): ByteBuf =
        Unpooled.wrappedBuffer(data).use { Js5Compression.compressBest(it) }

    private fun Store.contains(id: Int, data: ByteArray): Boolean =
        read(Js5Archives.MODELS, id).use { buf ->
            Js5Compression.uncompress(buf).use { decoded ->
                Unpooled.wrappedBuffer(data).use { decoded == it }
            }
        }
}
