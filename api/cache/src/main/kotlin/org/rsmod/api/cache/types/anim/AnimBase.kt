package org.rsmod.api.cache.types.anim

import io.netty.buffer.ByteBuf

/**
 * The joints that the frames of an animation move, in the format of archive
 * [org.rsmod.api.cache.Js5Archives.BASES].
 *
 * @property extra the part for skeletal animations, which is kept as it is.
 */
public data class AnimBase(val joints: List<Joint>, val extra: List<Byte> = emptyList()) {
    /**
     * @property type what a frame does with this joint, e.g. [PIVOT] or [TURN].
     * @property labels the vertices that belong to it, by the label (`vertexSkin`) in the model.
     */
    public data class Joint(val type: Int, val labels: List<Int>)

    public companion object {
        /** Sets the point that the next turns and scales are done around. */
        public const val PIVOT: Int = 0
        public const val MOVE: Int = 1

        /** The client has [TURN_STEPS] steps for a full circle. It turns around z, x and then y. */
        public const val TURN: Int = 2
        public const val SCALE: Int = 3
        public const val ALPHA: Int = 5

        public const val TURN_STEPS: Int = 256

        public fun decode(data: ByteBuf): AnimBase {
            val types = List(data.readUnsignedByte().toInt()) { data.readUnsignedByte().toInt() }
            val counts = types.map { data.readUnsignedByte().toInt() }
            val joints =
                types.zip(counts) { type, count ->
                    Joint(type, List(count) { data.readUnsignedByte().toInt() })
                }
            return AnimBase(joints, extra = List(data.readableBytes()) { data.readByte() })
        }

        public fun encode(base: AnimBase, data: ByteBuf) {
            data.writeUnsignedByte(base.joints.size)
            base.joints.forEach { data.writeUnsignedByte(it.type) }
            base.joints.forEach { data.writeUnsignedByte(it.labels.size) }
            base.joints.flatMap(Joint::labels).forEach { data.writeUnsignedByte(it) }
            base.extra.forEach { data.writeByte(it.toInt()) }
        }

        private fun ByteBuf.writeUnsignedByte(value: Int) {
            require(value in 0..255) { "Value does not fit into a byte: $value" }
            writeByte(value)
        }
    }
}
