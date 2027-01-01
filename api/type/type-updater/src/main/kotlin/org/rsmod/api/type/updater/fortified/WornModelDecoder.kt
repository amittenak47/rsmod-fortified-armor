package org.rsmod.api.type.updater.fortified

import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE

/**
 * Reads the two formats that all worn models of armor are in. The client tells its formats apart by
 * the last two bytes of a file, and knows two older ones that no armor uses anymore.
 *
 * Triangles for textures that no face uses are left out. Some armor still has those, and a player
 * can only have 255 of them in total, over everything that is worn.
 */
public object WornModelDecoder {
    private const val PRIORITY_PER_FACE = 255
    private const val OLD_FLAT = 1
    private const val OLD_TEXTURED = 2

    public fun decode(data: ByteArray): WornModel {
        require(data.size > 2 && data[data.size - 2].toInt() == -1) { "Unknown format." }
        return when (val format = data.last().toInt()) {
            WornModelEncoder.FORMAT -> decodeNew(data)
            WornModelEncoder.OLD_FORMAT -> decodeOld(data)
            else -> throw IllegalArgumentException("Unknown format: $format")
        }
    }

    private fun decodeNew(data: ByteArray): WornModel {
        val header = ModelBytes(data, data.size - 26)
        val points = header.short()
        val faces = header.short()
        val frameCount = header.byte()
        val hasRenderTypes = header.byte() == 1
        val priority = header.byte()
        val hasAlphas = header.byte() == 1
        val hasFaceLabels = header.byte() == 1
        val hasTextures = header.byte() == 1
        val hasLabels = header.byte() == 1
        val hasWeights = header.byte() == 1
        val lengths = List(6) { header.short() }

        // The order of these is the order in the file.
        val blocks = Blocks(data)
        val frameTypes = blocks.next(frameCount)
        val pointFlags = blocks.next(points)
        val renderTypes = blocks.nextIf(hasRenderTypes, faces)
        val cornerTypes = blocks.next(faces)
        val priorities = blocks.nextIf(priority == PRIORITY_PER_FACE, faces)
        val faceLabels = blocks.nextIf(hasFaceLabels, faces)
        val labels = blocks.next(lengths[5])
        val alphas = blocks.nextIf(hasAlphas, faces)
        val corners = blocks.next(lengths[3])
        val textures = blocks.nextIf(hasTextures, 2 * faces)
        val textureFrames = blocks.next(lengths[4])
        val colours = blocks.next(2 * faces)
        val coords = List(3) { blocks.next(lengths[it]) }
        val types = List(frameCount) { frameTypes.byte() }
        val frames = blocks.next(types.count { it == 0 } * FRAME_BYTES)
        // Textures that are wrapped around a cylinder, a cube or a ball. The client skips them.
        blocks.next(types.count { it in 1..3 } * 17 + types.count { it == 2 } * 2)
        val end = blocks.next(0)
        if (end.byte() != 0) {
            end.skip(10)
        }

        val faceTextures = IntArray(faces) { if (textures == null) NONE else textures.short() - 1 }
        val faceFrames =
            IntArray(faces) {
                val isTextured = frameCount > 0 && faceTextures[it] != NONE
                if (isTextured) textureFrames.byte() - 1 else NONE
            }
        return build(
            points = points(points, pointFlags, coords),
            labels = labels(points, labels.takeIf { hasLabels }),
            weights = weights(points, labels.takeIf { hasWeights }),
            corners = corners(faces, cornerTypes, corners),
            colours = IntArray(faces) { colours.short() },
            renderTypes = IntArray(faces) { renderTypes?.byte() ?: 0 },
            priorities = IntArray(faces) { priorities?.byte() ?: priority },
            alphas = IntArray(faces) { alphas?.byte() ?: 0 },
            faceLabels = IntArray(faces) { faceLabels?.byte() ?: 0 },
            biases = biases(faces, end),
            textures = faceTextures,
            textureFrames = faceFrames,
            frames = types.map { if (it == 0) frames.frame() else null },
        )
    }

    private fun decodeOld(data: ByteArray): WornModel {
        val header = ModelBytes(data, data.size - 23)
        val points = header.short()
        val faces = header.short()
        val frameCount = header.byte()
        val hasRenderTypes = header.byte() == 1
        val priority = header.byte()
        val hasAlphas = header.byte() == 1
        val hasFaceLabels = header.byte() == 1
        val hasLabels = header.byte() == 1
        val hasWeights = header.byte() == 1
        val lengths = List(5) { header.short() }

        val blocks = Blocks(data)
        val pointFlags = blocks.next(points)
        val cornerTypes = blocks.next(faces)
        val priorities = blocks.nextIf(priority == PRIORITY_PER_FACE, faces)
        val faceLabels = blocks.nextIf(hasFaceLabels, faces)
        val renderTypeBytes = blocks.nextIf(hasRenderTypes, faces)
        val labels = blocks.next(lengths[4])
        val alphas = blocks.nextIf(hasAlphas, faces)
        val cornerBytes = blocks.next(lengths[3])
        val colourBytes = blocks.next(2 * faces)
        val frameBytes = blocks.next(frameCount * FRAME_BYTES)
        val coords = List(3) { blocks.next(lengths[it]) }
        val end = blocks.next(0)

        // This format has no place for textures: the colour is the texture if a bit is set.
        val renderTypes = IntArray(faces) { renderTypeBytes?.byte() ?: 0 }
        val colours = IntArray(faces) { colourBytes.short() }
        val isTextured = BooleanArray(faces) { renderTypes[it] and OLD_TEXTURED != 0 }
        val corners = corners(faces, cornerTypes, cornerBytes)
        val frames = List(frameCount) { frameBytes.frame() }
        return build(
            points = points(points, pointFlags, coords),
            labels = labels(points, labels.takeIf { hasLabels }),
            weights = weights(points, labels.takeIf { hasWeights }),
            corners = corners,
            colours = IntArray(faces) { if (isTextured[it]) WHITE else colours[it] },
            renderTypes = IntArray(faces) { renderTypes[it] and OLD_FLAT },
            priorities = IntArray(faces) { priorities?.byte() ?: priority },
            alphas = IntArray(faces) { alphas?.byte() ?: 0 },
            faceLabels = IntArray(faces) { faceLabels?.byte() ?: 0 },
            biases = biases(faces, end),
            textures = IntArray(faces) { if (isTextured[it]) colours[it] else NONE },
            textureFrames =
                IntArray(faces) {
                    val frame = renderTypes[it] shr 2
                    val ownCorners = TextureFrame(corners[0][it], corners[1][it], corners[2][it])
                    if (!isTextured[it] || frames[frame] == ownCorners) NONE else frame
                },
            frames = frames,
        )
    }

    /** The place of each point is stored as the difference to the one before it. */
    private fun points(count: Int, flags: ModelBytes, coords: List<ModelBytes>): List<IntArray> {
        val points = List(coords.size) { IntArray(count) }
        val last = IntArray(coords.size)
        for (point in 0 until count) {
            val flag = flags.byte()
            for (axis in coords.indices) {
                if (flag shr axis and 1 != 0) {
                    last[axis] += coords[axis].smart()
                }
                points[axis][point] = last[axis]
            }
        }
        return points
    }

    private fun labels(points: Int, bytes: ModelBytes?): IntArray =
        IntArray(points) { bytes?.byte() ?: 0 }

    /** These are stored right after the labels, so those have to be read from [bytes] first. */
    private fun weights(points: Int, bytes: ModelBytes?): List<List<Int>> =
        if (bytes == null) emptyList() else List(points) { List(2 * bytes.byte()) { bytes.byte() } }

    /** Faces that share corners with the one before them only store the corner that is new. */
    private fun corners(count: Int, types: ModelBytes, bytes: ModelBytes): List<IntArray> {
        val corners = List(3) { IntArray(count) }
        var a = 0
        var b = 0
        var c = 0
        for (face in 0 until count) {
            when (val type = types.byte()) {
                1 -> {
                    a = bytes.smart() + c
                    b = bytes.smart() + a
                    c = b
                }
                2 -> b = c
                3 -> a = c
                4 -> a = b.also { b = a }
                else -> throw IllegalArgumentException("Unknown type of face: $type")
            }
            c += bytes.smart()
            corners[0][face] = a
            corners[1][face] = b
            corners[2][face] = c
        }
        return corners
    }

    private fun biases(faces: Int, bytes: ModelBytes): IntArray {
        val hasBiases = bytes.byte() == 1
        return IntArray(faces) { if (hasBiases) bytes.byte() else 0 }
    }

    private fun build(
        points: List<IntArray>,
        labels: IntArray,
        weights: List<List<Int>>,
        corners: List<IntArray>,
        colours: IntArray,
        renderTypes: IntArray,
        priorities: IntArray,
        alphas: IntArray,
        faceLabels: IntArray,
        biases: IntArray,
        textures: IntArray,
        textureFrames: IntArray,
        frames: List<TextureFrame?>,
    ): WornModel {
        val used = textureFrames.filter { it != NONE }.distinct().sorted()
        val usedFrames = used.map { requireNotNull(frames[it]) { "Unknown type of texture." } }
        return WornModel(
            x = points[0],
            y = points[1],
            z = points[2],
            labels = labels,
            weights = weights,
            a = corners[0],
            b = corners[1],
            c = corners[2],
            colours = colours,
            renderTypes = renderTypes,
            priorities = priorities,
            alphas = alphas,
            faceLabels = faceLabels,
            biases = biases,
            textures = textures,
            textureFrames = IntArray(textureFrames.size) { used.indexOf(textureFrames[it]) },
            frames = usedFrames,
        )
    }

    /** The colour that the client gives to faces that have a texture in the old format. */
    internal const val WHITE = 127

    private const val FRAME_BYTES = 6

    private class Blocks(private val data: ByteArray) {
        private var position = 0

        fun next(length: Int): ModelBytes = ModelBytes(data, position).also { position += length }

        fun nextIf(exists: Boolean, length: Int): ModelBytes? = if (exists) next(length) else null
    }

    private class ModelBytes(private val data: ByteArray, private var position: Int) {
        fun byte(): Int = data[position++].toInt() and 0xFF

        fun short(): Int = (byte() shl 8) or byte()

        /** One byte for small numbers, and otherwise two. */
        fun smart(): Int =
            if (data[position] >= 0) byte() - SMALL_OFFSET else short() - LARGE_OFFSET

        fun frame(): TextureFrame = TextureFrame(short(), short(), short())

        fun skip(bytes: Int) {
            position += bytes
        }
    }

    internal const val SMALL_OFFSET = 64
    internal const val LARGE_OFFSET = 49_152
}
