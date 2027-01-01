package org.rsmod.api.type.updater.fortified

import java.io.ByteArrayOutputStream
import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE

/**
 * Writes the newest format that the client reads, which is the only one with a place for textures.
 */
public object WornModelEncoder {
    /** The last byte of a file in the newest format, after a byte with `-1`. */
    internal const val FORMAT = -3
    internal const val OLD_FORMAT = -2

    /** The client keeps the index of a frame in one byte, where the last number means none. */
    public const val MAX_FRAMES: Int = 255

    private const val PRIORITY_PER_FACE = 255
    private val SMALL = -64..63
    private val LARGE = -16_384..16_383

    public fun encode(model: WornModel): ByteArray =
        with(model) {
            require(frames.size <= MAX_FRAMES) { "Too many texture frames: ${frames.size}" }
            val x = coords(x)
            val y = coords(y)
            val z = coords(z)
            val flags = flags(x.hasMoved, y.hasMoved, z.hasMoved)
            val hasLabels = labels.any { it != 0 }
            val hasWeights = weights.isNotEmpty()
            val hasRenderTypes = renderTypes.any { it != 0 }
            val hasAlphas = alphas.any { it != 0 }
            val hasFaceLabels = faceLabels.any { it != 0 }
            val hasTextures = textures.any { it != NONE }
            val hasBiases = biases.any { it != 0 }
            val priority = priorities.distinct().singleOrNull() ?: PRIORITY_PER_FACE
            val (cornerTypes, corners) = corners(model)
            val labelBlock = bytes {
                if (hasLabels) labels.forEach(::byte)
                for (pairs in weights) {
                    byte(pairs.size / 2)
                    pairs.forEach(::byte)
                }
            }
            val frameBlock = bytes {
                for (face in 0 until faceCount) {
                    if (frames.isNotEmpty() && textures[face] != NONE) byte(textureFrames[face] + 1)
                }
            }

            bytes {
                frames.forEach { _ -> byte(0) }
                flags.forEach(::byte)
                if (hasRenderTypes) renderTypes.forEach(::byte)
                write(cornerTypes)
                if (priority == PRIORITY_PER_FACE) priorities.forEach(::byte)
                if (hasFaceLabels) faceLabels.forEach(::byte)
                write(labelBlock)
                if (hasAlphas) alphas.forEach(::byte)
                write(corners)
                if (hasTextures) textures.forEach { short(it + 1) }
                write(frameBlock)
                colours.forEach(::short)
                write(x.bytes)
                write(y.bytes)
                write(z.bytes)
                for (frame in frames) {
                    short(frame.origin)
                    short(frame.right)
                    short(frame.down)
                }
                byte(0)
                flag(hasBiases)
                if (hasBiases) biases.forEach(::byte)

                short(pointCount)
                short(faceCount)
                byte(frames.size)
                flag(hasRenderTypes)
                byte(priority)
                flag(hasAlphas)
                flag(hasFaceLabels)
                flag(hasTextures)
                flag(hasLabels)
                flag(hasWeights)
                short(x.bytes.size)
                short(y.bytes.size)
                short(z.bytes.size)
                short(corners.size)
                short(frameBlock.size)
                short(labelBlock.size)
                write(-1)
                write(FORMAT)
            }
        }

    private class Coords(val bytes: ByteArray, val hasMoved: BooleanArray)

    private fun coords(values: IntArray): Coords {
        val moves = IntArray(values.size) { values[it] - if (it == 0) 0 else values[it - 1] }
        return Coords(
            bytes = bytes { moves.filter { it != 0 }.forEach(::smart) },
            hasMoved = BooleanArray(moves.size) { moves[it] != 0 },
        )
    }

    private fun flags(x: BooleanArray, y: BooleanArray, z: BooleanArray): IntArray =
        IntArray(x.size) { (if (x[it]) 1 else 0) or (if (y[it]) 2 else 0) or (if (z[it]) 4 else 0) }

    /** See [WornModelDecoder] for the types. The first one always works, but it is the longest. */
    private fun corners(model: WornModel): Pair<ByteArray, ByteArray> {
        val types = Output()
        val corners = Output()
        var lastA = 0
        var lastB = 0
        var lastC = 0
        for (face in 0 until model.faceCount) {
            val a = model.a[face]
            val b = model.b[face]
            val c = model.c[face]
            when {
                face > 0 && a == lastA && b == lastC -> types.byte(2)
                face > 0 && a == lastC && b == lastB -> types.byte(3)
                face > 0 && a == lastB && b == lastA -> types.byte(4)
                else -> {
                    types.byte(1)
                    corners.smart(a - lastC)
                    corners.smart(b - a)
                    lastC = b
                }
            }
            corners.smart(c - lastC)
            lastA = a
            lastB = b
            lastC = c
        }
        return types.toByteArray() to corners.toByteArray()
    }

    private fun bytes(write: Output.() -> Unit): ByteArray = Output().apply(write).toByteArray()

    private class Output : ByteArrayOutputStream() {
        fun byte(value: Int) {
            require(value in 0..0xFF) { "Does not fit in a byte: $value" }
            write(value)
        }

        fun flag(value: Boolean) = byte(if (value) 1 else 0)

        fun short(value: Int) {
            require(value in 0..0xFFFF) { "Does not fit in two bytes: $value" }
            write(value shr 8)
            write(value)
        }

        fun smart(value: Int) {
            when (value) {
                in SMALL -> byte(value + WornModelDecoder.SMALL_OFFSET)
                in LARGE -> short(value + WornModelDecoder.LARGE_OFFSET)
                else -> throw IllegalArgumentException("Points are too far apart: $value")
            }
        }
    }
}
