package org.rsmod.api.cache.types.anim

import io.netty.buffer.ByteBuf
import org.openrs2.buffer.readShortSmart
import org.openrs2.buffer.writeShortSmart

/**
 * One frame of an animation, in the format of archive [org.rsmod.api.cache.Js5Archives.ANIMS].
 *
 * The client does not draw an animation if there are any bytes left over in a frame, or if the
 * files of a group are not numbered from `0` without gaps.
 *
 * @property base the id of the [AnimBase].
 * @property changes what happens to each joint of the base, in the same order. Joints at the end
 *   can be left out.
 */
public data class AnimFrame(val base: Int, val changes: List<Change>) {
    /** The joint stays as it is in every direction that is `null`. */
    public data class Change(val x: Int? = null, val y: Int? = null, val z: Int? = null) {
        internal val flags: Int
            get() =
                (if (x != null) FLAG_X else 0) or
                    (if (y != null) FLAG_Y else 0) or
                    (if (z != null) FLAG_Z else 0)
    }

    public companion object {
        private const val FLAG_X = 0x1
        private const val FLAG_Y = 0x2
        private const val FLAG_Z = 0x4

        public fun decode(data: ByteBuf): AnimFrame {
            val base = data.readUnsignedShort()
            val flags = List(data.readUnsignedByte().toInt()) { data.readUnsignedByte().toInt() }
            val changes =
                flags.map {
                    require(it and (FLAG_X or FLAG_Y or FLAG_Z) == it) { "Unknown flags: $it" }
                    Change(
                        x = if (it and FLAG_X != 0) data.readShortSmart() else null,
                        y = if (it and FLAG_Y != 0) data.readShortSmart() else null,
                        z = if (it and FLAG_Z != 0) data.readShortSmart() else null,
                    )
                }
            return AnimFrame(base, changes)
        }

        public fun encode(frame: AnimFrame, data: ByteBuf) {
            require(frame.changes.size <= 255) { "Too many joints: ${frame.changes.size}" }
            data.writeShort(frame.base)
            data.writeByte(frame.changes.size)
            frame.changes.forEach { data.writeByte(it.flags) }
            for (change in frame.changes) {
                listOfNotNull(change.x, change.y, change.z).forEach { data.writeShortSmart(it) }
            }
        }
    }
}
