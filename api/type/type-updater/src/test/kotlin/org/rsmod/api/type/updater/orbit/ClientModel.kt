package org.rsmod.api.type.updater.orbit

import io.netty.buffer.ByteBuf
import io.netty.buffer.Unpooled
import kotlin.math.cos
import kotlin.math.sin
import org.openrs2.buffer.readShortSmart
import org.rsmod.api.cache.types.anim.AnimBase
import org.rsmod.api.cache.types.anim.AnimFrame

/**
 * Reads a model file and moves it, with the same whole numbers and the same order of steps as the
 * client.
 */
internal class ClientModel(
    val points: List<IntArray>,
    val labels: List<Int>,
    val faces: List<IntArray>,
    val colours: List<Int>,
    val priority: Int,
) {
    fun animate(base: AnimBase, frame: AnimFrame): ClientModel {
        val moved = points.map(IntArray::copyOf)
        var pivot = IntArray(3)
        var last = -1
        for ((slot, change) in frame.changes.withIndex()) {
            if (change == AnimFrame.Change()) {
                continue
            }
            val joint = base.joints[slot]
            val pivotSlot = (slot - 1 downTo last + 1).firstOrNull { base.joints[it].type == 0 }
            if (pivotSlot != null) {
                pivot = average(moved, base.joints[pivotSlot].labels)
            }
            last = slot
            val by = intArrayOf(change.x ?: 0, change.y ?: 0, change.z ?: 0)
            for (point in moved.filterIndexed { index, _ -> labels[index] in joint.labels }) {
                when (joint.type) {
                    AnimBase.MOVE -> by.forEachIndexed { axis, value -> point[axis] += value }
                    AnimBase.TURN -> turn(point, pivot, by)
                    else -> error("Unexpected joint: $joint")
                }
            }
        }
        return ClientModel(moved, labels, faces, colours, priority)
    }

    private fun average(points: List<IntArray>, labels: List<Int>): IntArray {
        val labelled = points.filterIndexed { index, _ -> this.labels[index] in labels }
        return IntArray(3) { axis -> labelled.sumOf { it[axis] } / labelled.size.coerceAtLeast(1) }
    }

    private fun turn(point: IntArray, pivot: IntArray, by: IntArray) {
        var x = point[0] - pivot[0]
        var y = point[1] - pivot[1]
        var z = point[2] - pivot[2]
        val (turnX, turnY, turnZ) = by.map { (it and 255) * 8 }
        if (turnZ != 0) {
            val old = x
            x = (y * sine(turnZ) + old * cosine(turnZ)) shr 16
            y = (y * cosine(turnZ) - old * sine(turnZ)) shr 16
        }
        if (turnX != 0) {
            val old = y
            y = (old * cosine(turnX) - z * sine(turnX)) shr 16
            z = (old * sine(turnX) + z * cosine(turnX)) shr 16
        }
        if (turnY != 0) {
            val old = x
            x = (z * sine(turnY) + old * cosine(turnY)) shr 16
            z = (z * cosine(turnY) - old * sine(turnY)) shr 16
        }
        point[0] = x + pivot[0]
        point[1] = y + pivot[1]
        point[2] = z + pivot[2]
    }

    private fun sine(angle: Int): Int = (65_536 * sin(angle * 0.0030679615)).toInt()

    private fun cosine(angle: Int): Int = (65_536 * cos(angle * 0.0030679615)).toInt()

    companion object {
        /** Only reads what the models of the plates use, and fails on everything else. */
        fun decode(data: ByteBuf): ClientModel {
            val footer = data.slice(data.readableBytes() - 26, 26)
            val pointCount = footer.readUnsignedShort()
            val faceCount = footer.readUnsignedShort()
            val settings = List(8) { footer.readUnsignedByte().toInt() }
            val priority = settings[2]
            check(settings == listOf(0, 1, priority, 0, 0, 0, 1, 0)) { "Settings: $settings" }
            val sizes = List(6) { footer.readUnsignedShort() }
            check(footer.readUnsignedShort() == 0xFFFD)

            val flags = data.readSlice(pointCount)
            val renderTypes = List(faceCount) { data.readUnsignedByte().toInt() }
            check(renderTypes.all { it == 1 })
            val cornerTypes = List(faceCount) { data.readUnsignedByte().toInt() }
            check(cornerTypes.all { it == 1 })
            val labels = List(pointCount) { data.readUnsignedByte().toInt() }
            check(sizes[5] == pointCount)
            val corners = data.readSlice(sizes[3])
            val colours = List(faceCount) { data.readUnsignedShort() }
            val coordinates = sizes.take(3).map(data::readSlice)
            check(data.readShort().toInt() == 0)
            check(data.readableBytes() == 26)

            val point = IntArray(3)
            val points =
                List(pointCount) {
                    val changed = flags.readUnsignedByte().toInt()
                    for (axis in 0..2) {
                        if (changed and (1 shl axis) != 0) {
                            point[axis] += coordinates[axis].readShortSmart()
                        }
                    }
                    point.copyOf()
                }
            var corner = 0
            val faces =
                List(faceCount) {
                    IntArray(3) {
                        corner += corners.readShortSmart()
                        corner
                    }
                }
            check((coordinates + corners).none(ByteBuf::isReadable))
            check(faces.all { face -> face.all(points.indices::contains) })
            return ClientModel(points, labels, faces, colours, priority)
        }

        fun decode(data: ByteArray): ClientModel = decode(Unpooled.wrappedBuffer(data))
    }
}
