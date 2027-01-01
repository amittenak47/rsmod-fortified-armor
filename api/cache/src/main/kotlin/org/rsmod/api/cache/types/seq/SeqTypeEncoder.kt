package org.rsmod.api.cache.types.seq

import io.netty.buffer.ByteBuf
import io.netty.buffer.PooledByteBufAllocator
import org.openrs2.buffer.writeString
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.Js5Configs
import org.rsmod.api.cache.util.encodeConfig
import org.rsmod.api.cache.util.readOrNull
import org.rsmod.game.type.seq.SeqTypeBuilder
import org.rsmod.game.type.seq.UnpackedSeqType

/**
 * Note on the names in [UnpackedSeqType]: the client reads the numbers that are called `frameGroup`
 * there as the file, and the ones that are called `frameIndex` as the group of [Js5Archives.ANIMS].
 * The same goes for `iframeGroup` and `iframeIndex`, the frames for heads in the chatbox.
 */
public object SeqTypeEncoder {
    /** [SeqTypeDecoder] puts this behind the last entry of `walkMerge`. */
    private const val WALK_MERGE_END = 9_999_999

    public fun encodeAll(cache: Cache, types: Iterable<UnpackedSeqType>): List<UnpackedSeqType> {
        val buffer = PooledByteBufAllocator.DEFAULT.buffer()
        val archive = Js5Archives.CONFIG
        val config = Js5Configs.SEQ
        val packed = mutableListOf<UnpackedSeqType>()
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

    public fun encodeJs5(type: UnpackedSeqType, data: ByteBuf): Unit =
        with(type) {
            data.writeByte(1)
            data.writeShort(delay.size)
            data.writeShorts(delay)
            data.writeShorts(frameGroup)
            data.writeShorts(frameIndex)

            if (loops != SeqTypeBuilder.DEFAULT_LOOPS) {
                data.writeByte(2)
                data.writeShort(loops)
            }

            if (walkMerge.isNotEmpty()) {
                val joints = walkMerge.filter { it != WALK_MERGE_END }
                data.writeByte(3)
                data.writeByte(joints.size)
                joints.forEach { data.writeByte(it) }
            }

            if (stretches) {
                data.writeByte(4)
            }

            if (priority != SeqTypeBuilder.DEFAULT_PRIORITY) {
                data.writeByte(5)
                data.writeByte(priority)
            }

            if (replaceHeldLeft != SeqTypeBuilder.DEFAULT_REPLACE_HELD_LEFT) {
                data.writeByte(6)
                data.writeShort(replaceHeldLeft)
            }

            if (replaceHeldRight != SeqTypeBuilder.DEFAULT_REPLACE_HELD_RIGHT) {
                data.writeByte(7)
                data.writeShort(replaceHeldRight)
            }

            if (maxLoops != SeqTypeBuilder.DEFAULT_MAX_LOOPS) {
                data.writeByte(8)
                data.writeByte(maxLoops)
            }

            preanimMove?.let {
                data.writeByte(9)
                data.writeByte(it.id)
            }

            postanimMove?.let {
                data.writeByte(10)
                data.writeByte(it.id)
            }

            if (duplicateBehaviour != SeqTypeBuilder.DEFAULT_DUPLICATE_BEHAVIOUR) {
                data.writeByte(11)
                data.writeByte(duplicateBehaviour)
            }

            if (iframeGroup.isNotEmpty()) {
                data.writeByte(12)
                data.writeByte(iframeGroup.size)
                data.writeShorts(iframeGroup)
                data.writeShorts(iframeIndex)
            }

            if (keyframeSet != SeqTypeBuilder.DEFAULT_KEYFRAME_SET) {
                data.writeByte(13)
                data.writeInt(keyframeSet)
            }

            mayaAnimationSounds?.let { sounds ->
                data.writeByte(14)
                data.writeShort(sounds.size)
                for ((index, sound) in sounds.toSortedMap()) {
                    data.writeShort(index)
                    data.writeShort(sound.type)
                    data.writeByte(sound.weight)
                    data.writeByte(sound.loops)
                    data.writeByte(sound.range)
                    data.writeByte(sound.size)
                }
            }

            if (keyframeRangeStart != 0 || keyframeRangeEnd != 0) {
                data.writeByte(15)
                data.writeShort(keyframeRangeStart)
                data.writeShort(keyframeRangeEnd)
            }

            if (keyframeWalkMerge.isNotEmpty()) {
                val joints = keyframeWalkMerge.indices.filter { keyframeWalkMerge[it] }
                data.writeByte(17)
                data.writeByte(joints.size)
                joints.forEach { data.writeByte(it) }
            }

            debugName?.let {
                data.writeByte(18)
                data.writeString(it)
            }

            if (crossWorldSound) {
                data.writeByte(19)
            }
        }

    private fun ByteBuf.writeShorts(values: ShortArray) {
        values.forEach { writeShort(it.toInt()) }
    }
}
