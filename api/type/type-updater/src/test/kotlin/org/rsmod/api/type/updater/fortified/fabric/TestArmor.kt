package org.rsmod.api.type.updater.fortified.fabric

import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE

/** Builds small pieces of armor. Faces that meet share their points, like in the real models. */
internal class TestArmor {
    private class Face(val corners: List<Int>, val colour: Int, val texture: Int, val alpha: Int)

    private val points = ArrayList<Pair<Vec, Int>>()
    private val faces = ArrayList<Face>()

    fun point(place: Vec, joint: Int): Int {
        val point = place to joint
        if (point !in points) {
            points += point
        }
        return points.indexOf(point)
    }

    /** Adds a face that can be seen from the side that [outward] points to. */
    fun face(
        corners: List<Vec>,
        outward: Vec = FRONT,
        colour: Int = CLOTH,
        texture: Int = NONE,
        alpha: Int = 0,
        joint: (Vec) -> Int = { CHEST },
    ) {
        val (a, b, c) = corners
        val isInward = ((b - a) cross (c - a)) dot outward < 0
        val turned = if (isInward) listOf(a, c, b) else corners
        faces += Face(turned.map { point(it, joint(it)) }, colour, texture, alpha)
    }

    /** Adds rows of squares, where every one is made of two faces. */
    fun panel(
        across: List<Int>,
        down: List<Int>,
        outward: Vec = FRONT,
        colour: Int = CLOTH,
        alpha: Int = 0,
        joint: (Vec) -> Int = { CHEST },
        place: (across: Int, down: Int) -> Vec = { x, y -> at(x, y, -10) },
    ) {
        for ((top, bottom) in down.zipWithNext()) {
            for ((left, right) in across.zipWithNext()) {
                val first = listOf(place(left, top), place(right, top), place(left, bottom))
                val second = listOf(place(right, top), place(right, bottom), place(left, bottom))
                face(first, outward, colour, alpha = alpha, joint = joint)
                face(second, outward, colour, alpha = alpha, joint = joint)
            }
        }
    }

    /**
     * Adds a scale of three faces, where [x] and [y] are the middle of its upper edge.
     *
     * @param tipColour the colour of the lowest face.
     */
    fun scale(
        x: Int,
        y: Int,
        height: Int = 12,
        outward: Vec = FRONT,
        colour: Int = CLOTH,
        tipColour: Int = colour,
    ) {
        val z = if (outward.z < 0) -10 else 10
        val (left, right) = at(x - 3, y, z) to at(x + 3, y, z)
        val (wideLeft, wideRight) = at(x - 5, y + height / 2, z) to at(x + 5, y + height / 2, z)
        face(listOf(left, right, wideLeft), outward, colour)
        face(listOf(right, wideRight, wideLeft), outward, colour)
        face(listOf(wideLeft, wideRight, at(x, y + height, z)), outward, tipColour)
    }

    /**
     * Adds a diamond like the ones on dragonhide shields, with its middle at [x] and [y].
     *
     * @param faces either two, or four around a point in the middle.
     */
    fun diamond(x: Int, y: Int, faces: Int, colour: Int = CLOTH) {
        val (top, bottom) = at(x, y - 8, -10) to at(x, y + 8, -10)
        val (left, right) = at(x - 5, y, -10) to at(x + 5, y, -10)
        if (faces == 2) {
            face(listOf(top, right, left), colour = colour)
            face(listOf(bottom, right, left), colour = colour)
            return
        }
        val middle = at(x, y, -12)
        for ((first, second) in listOf(top, right, bottom, left, top).zipWithNext()) {
            face(listOf(first, second, middle), colour = colour)
        }
    }

    fun build(): WornModel =
        WornModel(
            x = IntArray(points.size) { points[it].first.x.toInt() },
            y = IntArray(points.size) { points[it].first.y.toInt() },
            z = IntArray(points.size) { points[it].first.z.toInt() },
            labels = IntArray(points.size) { points[it].second },
            weights = emptyList(),
            a = IntArray(faces.size) { faces[it].corners[0] },
            b = IntArray(faces.size) { faces[it].corners[1] },
            c = IntArray(faces.size) { faces[it].corners[2] },
            colours = IntArray(faces.size) { faces[it].colour },
            renderTypes = IntArray(faces.size),
            priorities = IntArray(faces.size) { 4 },
            alphas = IntArray(faces.size) { faces[it].alpha },
            faceLabels = IntArray(faces.size),
            biases = IntArray(faces.size),
            textures = IntArray(faces.size) { faces[it].texture },
            textureFrames = IntArray(faces.size) { NONE },
            frames = emptyList(),
        )

    companion object {
        val FRONT = Vec(0.0, 0.0, -1.0)
        val BACK = Vec(0.0, 0.0, 1.0)

        /** The joint in the middle of the body. */
        const val CHEST = 59

        /** A dark blue that is not colourful enough to be a trim. */
        val CLOTH = ClientColour.of(hue = 40, saturation = 2, lightness = 30)

        fun armor(build: TestArmor.() -> Unit): WornModel = TestArmor().apply(build).build()

        fun at(x: Int, y: Int, z: Int): Vec = Vec(x.toDouble(), y.toDouble(), z.toDouble())
    }
}

internal fun WornModel.clothFaces(): List<ClothFace> =
    (0 until faceCount).map { ClothFace(this, it) }

/**
 * A thread in the same place where the client draws it, which depends on the three points of its
 * texture frame.
 */
internal class DrawnThread(private val start: Vec, val down: Vec) {
    /** Returns the middle of the thread at this height. */
    fun at(height: Double): Vec = start + down * share(height)

    /** Returns the part of the texture at this height, which decides when the light is there. */
    fun light(height: Double): Double = (share(height) % 1 + 1) % 1

    private fun share(height: Double): Double = (height - start.y) / down.y

    companion object {
        /** Returns all threads that have a texture frame, in the same order as those. */
        fun of(model: WornModel): List<DrawnThread> =
            model.frames.map { frame ->
                val origin = Vec.of(model, frame.origin)
                val right = Vec.of(model, frame.right)
                val start = origin + (right - origin) * ThreadTextures.MIDDLE
                DrawnThread(start, Vec.of(model, frame.down) - origin)
            }

        /** Returns how much later one light comes than the other one, from `0` to `0.5`. */
        fun delay(first: Double, second: Double): Double {
            val delay = ((first - second) % 1 + 1) % 1
            return minOf(delay, 1 - delay)
        }
    }
}
