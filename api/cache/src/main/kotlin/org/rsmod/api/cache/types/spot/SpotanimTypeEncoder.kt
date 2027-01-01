package org.rsmod.api.cache.types.spot

import io.netty.buffer.ByteBuf
import io.netty.buffer.PooledByteBufAllocator
import org.openrs2.buffer.writeString
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.Js5Configs
import org.rsmod.api.cache.util.encodeConfig
import org.rsmod.api.cache.util.readOrNull
import org.rsmod.game.type.spot.SpotanimTypeBuilder
import org.rsmod.game.type.spot.UnpackedSpotanimType

public object SpotanimTypeEncoder {
    public fun encodeAll(
        cache: Cache,
        types: Iterable<UnpackedSpotanimType>,
    ): List<UnpackedSpotanimType> {
        val buffer = PooledByteBufAllocator.DEFAULT.buffer()
        val archive = Js5Archives.CONFIG
        val config = Js5Configs.SPOTANIM
        val packed = mutableListOf<UnpackedSpotanimType>()
        for (type in types) {
            val oldBuf = cache.readOrNull(archive, config, type.id)
            val newBuf = buffer.clear().encodeConfig { encodeJs5(type, this) }
            if (newBuf != oldBuf) {
                cache.write(archive, config, type.id, newBuf)
                packed += type
            }
            oldBuf?.release()
        }
        buffer.release()
        return packed
    }

    public fun encodeJs5(type: UnpackedSpotanimType, data: ByteBuf): Unit =
        with(type) {
            data.writeByte(1)
            data.writeShort(model)

            if (anim != SpotanimTypeBuilder.DEFAULT_ANIM) {
                data.writeByte(2)
                data.writeShort(anim)
            }

            if (resizeH != SpotanimTypeBuilder.DEFAULT_RESIZE_H) {
                data.writeByte(4)
                data.writeShort(resizeH)
            }

            if (resizeV != SpotanimTypeBuilder.DEFAULT_RESIZE_V) {
                data.writeByte(5)
                data.writeShort(resizeV)
            }

            if (rotation != 0) {
                data.writeByte(6)
                data.writeShort(rotation)
            }

            if (ambient != 0) {
                data.writeByte(7)
                data.writeByte(ambient)
            }

            if (contrast != 0) {
                data.writeByte(8)
                data.writeByte(contrast)
            }

            debugName?.let {
                data.writeByte(9)
                data.writeString(it)
            }

            data.writeReplacements(code = 40, recolS, recolD)
            data.writeReplacements(code = 41, retexS, retexD)
        }

    private fun ByteBuf.writeReplacements(code: Int, from: ShortArray, to: ShortArray) {
        require(from.size == to.size) {
            "Replacements must come in pairs: ${from.size}, ${to.size}"
        }
        if (from.isEmpty()) {
            return
        }
        writeByte(code)
        writeByte(from.size)
        for (i in from.indices) {
            writeShort(from[i].toInt())
            writeShort(to[i].toInt())
        }
    }
}
