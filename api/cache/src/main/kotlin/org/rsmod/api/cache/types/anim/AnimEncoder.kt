package org.rsmod.api.cache.types.anim

import io.netty.buffer.ByteBuf
import io.netty.buffer.PooledByteBufAllocator
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.util.readOrNull

public object AnimEncoder {
    public fun encodeBase(cache: Cache, id: Int, base: AnimBase) {
        cache.writeIfChanged(Js5Archives.BASES, id, file = 0) { AnimBase.encode(base, it) }
    }

    /** Writes all frames of a [group]. */
    public fun encodeFrames(cache: Cache, group: Int, frames: List<AnimFrame>) {
        for ((file, frame) in frames.withIndex()) {
            cache.writeIfChanged(Js5Archives.ANIMS, group, file) { AnimFrame.encode(frame, it) }
        }
    }

    private fun Cache.writeIfChanged(
        archive: Int,
        group: Int,
        file: Int,
        encode: (ByteBuf) -> Unit,
    ) {
        val newBuf = PooledByteBufAllocator.DEFAULT.buffer()
        val oldBuf = readOrNull(archive, group, file)
        encode(newBuf)
        if (newBuf != oldBuf) {
            write(archive, group, file, newBuf)
        }
        oldBuf?.release()
        newBuf.release()
    }
}
