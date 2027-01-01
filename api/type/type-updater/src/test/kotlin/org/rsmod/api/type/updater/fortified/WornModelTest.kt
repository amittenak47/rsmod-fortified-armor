package org.rsmod.api.type.updater.fortified

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE

class WornModelTest {
    @Test
    fun `every part of a model is the same after it is written and read`() {
        for (seed in 0 until 200) {
            val model = randomModel(Numbers(seed))
            assertEquals(model, WornModelDecoder.decode(WornModelEncoder.encode(model)))
        }
    }

    @Test
    fun `parts that are the same for the whole model are not written`() {
        val numbers = Numbers(1)
        val detailed = randomModel(numbers, points = 20, faces = 30, frames = 0)
        val simple =
            detailed.change(
                labels = IntArray(20),
                weights = emptyList(),
                renderTypes = IntArray(30),
                priorities = IntArray(30) { 10 },
                alphas = IntArray(30),
                faceLabels = IntArray(30),
                biases = IntArray(30),
                textures = IntArray(30) { NONE },
            )
        val data = WornModelEncoder.encode(simple)
        assertEquals(simple, WornModelDecoder.decode(data))
        val saved = WornModelEncoder.encode(detailed).size - data.size
        // Two bytes for a texture and one for each of the other five, and at least the labels.
        assertEquals(true, saved >= 30 * 7 + 20) { "Saved only $saved bytes." }
    }

    @Test
    fun `faces that share corners are stored in the short forms`() {
        val fan = listOf(listOf(0, 1, 2), listOf(0, 2, 3), listOf(3, 2, 4), listOf(2, 3, 5))
        val model = model(points = 6, faces = fan)
        val data = WornModelEncoder.encode(model)
        assertEquals(listOf<Byte>(1, 2, 3, 4), data.slice(6 until 10))
        assertEquals(model, WornModelDecoder.decode(data))
    }

    @Test
    fun `triangles for textures that no face uses are left out`() {
        val frames = listOf(TextureFrame(0, 1, 2), TextureFrame(3, 4, 5), TextureFrame(1, 2, 3))
        val model =
            model(points = 6, faces = List(3) { listOf(0, 1, 2) })
                .change(
                    textures = intArrayOf(5, NONE, 6),
                    textureFrames = intArrayOf(2, NONE, NONE),
                    frames = frames,
                )
        val read = WornModelDecoder.decode(WornModelEncoder.encode(model))
        assertEquals(listOf(frames[2]), read.frames)
        assertArrayEquals(intArrayOf(0, NONE, NONE), read.textureFrames)
        assertArrayEquals(intArrayOf(5, NONE, 6), read.textures)
    }

    @Test
    fun `the older format stores textures in place of colours`() {
        // Two faces on four points: the first has a texture on a triangle, the second is flat.
        val data =
            bytes(0, 1, 2, 3) + // Which of the coordinates of a point change.
                bytes(1, 2) + // The types of the faces.
                bytes(2, 1) + // The first texture, and a flat face.
                bytes(7, 7, 8, 9) + // The labels of the points.
                bytes(64, 65, 65, 65) + // The corners of the faces.
                bytes(0, 50, 2, 44) + // The colours, where the first one is a texture.
                bytes(0, 1, 0, 2, 0, 3) + // The triangle.
                bytes(74, 54) + // Left and right.
                bytes(69, 66) + // Up and down.
                bytes(0) + // No biases.
                bytes(0, 4, 0, 2, 1, 1, 10, 0, 0, 1, 0) +
                bytes(0, 2, 0, 2, 0, 0, 0, 4, 0, 4) +
                bytes(255, 254)
        val model = WornModelDecoder.decode(data)
        assertArrayEquals(intArrayOf(0, 10, 10, 0), model.x)
        assertArrayEquals(intArrayOf(0, 0, 5, 7), model.y)
        assertArrayEquals(intArrayOf(7, 7, 8, 9), model.labels)
        assertArrayEquals(intArrayOf(0, 0), model.a)
        assertArrayEquals(intArrayOf(1, 2), model.b)
        assertArrayEquals(intArrayOf(2, 3), model.c)
        assertArrayEquals(intArrayOf(127, 556), model.colours)
        assertArrayEquals(intArrayOf(0, 1), model.renderTypes)
        assertArrayEquals(intArrayOf(10, 10), model.priorities)
        assertArrayEquals(intArrayOf(50, NONE), model.textures)
        assertArrayEquals(intArrayOf(0, NONE), model.textureFrames)
        assertEquals(listOf(TextureFrame(1, 2, 3)), model.frames)
        assertEquals(model, WornModelDecoder.decode(WornModelEncoder.encode(model)))
    }

    @Test
    fun `merged models keep their own points and textures`() {
        val numbers = Numbers(2)
        val first = randomModel(numbers, points = 10, faces = 8, frames = 2)
        val second = randomModel(numbers, points = 7, faces = 5, frames = 3)
        val merged = WornModel.merge(listOf(first, second))
        assertEquals(17, merged.pointCount)
        assertEquals(13, merged.faceCount)
        assertEquals(5, merged.frames.size)
        assertEquals(second.movedBy(0).x[second.a[3]], merged.x[merged.a[8 + 3]])
        for (face in 0 until second.faceCount) {
            val frame = second.textureFrames[face]
            val mergedFrame = merged.textureFrames[8 + face]
            assertEquals(frame == NONE, mergedFrame == NONE)
            if (frame != NONE) {
                val origin = second.frames[frame].origin
                assertEquals(second.y[origin], merged.y[merged.frames[mergedFrame].origin])
            }
        }
        assertEquals(merged, WornModelDecoder.decode(WornModelEncoder.encode(merged)))
    }

    @Test
    fun `models can be moved and get other priorities`() {
        val model = randomModel(Numbers(3), points = 9, faces = 6, frames = 1)
        val moved = model.movedBy(6)
        assertNotEquals(model, moved)
        assertEquals(model.y.map { it + 6 }, moved.y.toList())
        assertEquals(model, moved.movedBy(-6))
        val lowered = model.withPriorities { it.coerceAtMost(3) }
        assertEquals(model.priorities.map { minOf(it, 3) }, lowered.priorities.toList())
    }

    @Test
    fun `numbers that do not fit in the format are refused`() {
        val far = model(points = 3, faces = listOf(listOf(0, 1, 2)), x = intArrayOf(0, 20_000, 0))
        assertThrows<IllegalArgumentException> { WornModelEncoder.encode(far) }
        val frames = List(256) { TextureFrame(0, 1, 2) }
        val model = model(points = 3, faces = listOf(listOf(0, 1, 2)))
        assertThrows<IllegalArgumentException> {
            WornModelEncoder.encode(model.change(frames = frames))
        }
        assertThrows<IllegalArgumentException> { WornModelDecoder.decode(bytes(1, 2, 3, 4)) }
    }

    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { values[it].toByte() }

    private fun randomModel(
        numbers: Numbers,
        points: Int = numbers.nextInt(3, 400),
        faces: Int = numbers.nextInt(1, 300),
        frames: Int = numbers.nextInt(0, minOf(faces, 9)),
    ): WornModel {
        fun points(from: Int, until: Int) = IntArray(points) { numbers.nextInt(from, until) }
        fun faces(from: Int, until: Int) = IntArray(faces) { numbers.nextInt(from, until) }
        fun point() = numbers.nextInt(points)
        // Every frame is used, as the others would be left out.
        val textures = IntArray(faces) { if (it < frames) it else numbers.nextInt(-1, 100) }
        val textureFrames =
            IntArray(faces) {
                when {
                    it < frames -> it
                    textures[it] == NONE || frames == 0 -> NONE
                    else -> numbers.nextInt(-1, frames)
                }
            }
        val hasWeights = numbers.nextBoolean()
        return WornModel(
            x = points(-200, 200),
            y = points(-60, 60),
            z = points(-8_000, 8_000),
            labels = points(0, 256),
            weights =
                if (hasWeights) {
                    List(points) { List(2 * numbers.nextInt(4)) { numbers.nextInt(256) } }
                } else {
                    emptyList()
                },
            a = faces(0, points),
            b = faces(0, points),
            c = faces(0, points),
            colours = faces(0, 65_536),
            renderTypes = faces(0, 2),
            priorities = faces(0, 12),
            alphas = faces(0, 256),
            faceLabels = faces(0, 256),
            biases = faces(0, 256),
            textures = textures,
            textureFrames = textureFrames,
            frames = List(frames) { TextureFrame(point(), point(), point()) },
        )
    }

    private fun model(
        points: Int,
        faces: List<List<Int>>,
        x: IntArray = IntArray(points) { it },
    ): WornModel =
        WornModel(
            x = x,
            y = IntArray(points),
            z = IntArray(points),
            labels = IntArray(points),
            weights = emptyList(),
            a = IntArray(faces.size) { faces[it][0] },
            b = IntArray(faces.size) { faces[it][1] },
            c = IntArray(faces.size) { faces[it][2] },
            colours = IntArray(faces.size) { 33 },
            renderTypes = IntArray(faces.size),
            priorities = IntArray(faces.size),
            alphas = IntArray(faces.size),
            faceLabels = IntArray(faces.size),
            biases = IntArray(faces.size),
            textures = IntArray(faces.size) { NONE },
            textureFrames = IntArray(faces.size) { NONE },
            frames = emptyList(),
        )

    private fun WornModel.change(
        labels: IntArray = this.labels,
        weights: List<List<Int>> = this.weights,
        renderTypes: IntArray = this.renderTypes,
        priorities: IntArray = this.priorities,
        alphas: IntArray = this.alphas,
        faceLabels: IntArray = this.faceLabels,
        biases: IntArray = this.biases,
        textures: IntArray = this.textures,
        textureFrames: IntArray = this.textureFrames,
        frames: List<TextureFrame> = this.frames,
    ): WornModel =
        WornModel(
            x = x,
            y = y,
            z = z,
            labels = labels,
            weights = weights,
            a = a,
            b = b,
            c = c,
            colours = colours,
            renderTypes = renderTypes,
            priorities = priorities,
            alphas = alphas,
            faceLabels = faceLabels,
            biases = biases,
            textures = textures,
            textureFrames = textureFrames,
            frames = frames,
        )

    /** Numbers that look random, and are the same every time. */
    private class Numbers(seed: Int) {
        private var state = seed.toLong()

        fun nextInt(until: Int): Int = nextInt(0, until)

        fun nextInt(from: Int, until: Int): Int {
            state = state * 6_364_136_223_846_793_005 + 1_442_695_040_888_963_407
            return from + ((state ushr 33) % (until - from)).toInt()
        }

        fun nextBoolean(): Boolean = nextInt(2) == 1
    }
}
