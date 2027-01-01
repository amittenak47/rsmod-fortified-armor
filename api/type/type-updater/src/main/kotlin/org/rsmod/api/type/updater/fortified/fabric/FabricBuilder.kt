package org.rsmod.api.type.updater.fortified.fabric

import org.rsmod.api.type.updater.fortified.JointPlaces
import org.rsmod.api.type.updater.fortified.TextureFrame
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornModelDecoder
import org.rsmod.api.type.updater.fortified.point
import org.rsmod.game.type.obj.FortifiedTextures

/**
 * Puts the faces with threads together.
 *
 * @param armor the models that the faces are copied from.
 * @param taken all places that [armor] uses.
 * @param mostFrames the number of texture frames that there can be.
 */
internal class FabricBuilder(
    private val armor: List<WornModel>,
    private val taken: JointPlaces.Taken,
    private val labels: FrameLabels,
    private val mostFrames: Int,
) {
    private class Point(val place: Vec, val label: Int, val weights: List<Int>)

    private class Face(
        val source: ClothFace,
        val corners: List<Int>,
        val texture: Int,
        val frame: Int,
    )

    private val points = ArrayList<Point>()
    private val copied = HashMap<Pair<WornModel, Int>, Int>()
    private val faces = ArrayList<Face>()
    private val frames = ArrayList<TextureFrame>()

    /** How many more texture frames there can be. */
    val freeFrames: Int
        get() = maxOf(mostFrames - frames.size, 0)

    /** Adds a part of a thread with its own texture frame, or nothing if there is no good place. */
    fun addThread(line: ThreadLine, width: Double, phase: Double) {
        val source = line.crossings.map { it.face }
        val label = labels.of(source)
        val frame = ThreadFrame.on(line, width, phase) { taken.isFree(it, label) } ?: return
        addFrame(frame.points, label, weightsOf(source, label))
        source.distinct().forEach { addFace(it, FortifiedTextures.THREAD, frames.lastIndex) }
    }

    private fun addFrame(places: List<Vec>, label: Int, weights: List<Int>) {
        val (origin, right, down) =
            places.map { place ->
                taken.add(place, label)
                points += Point(place, label, weights)
                points.lastIndex
            }
        frames += TextureFrame(origin, right, down)
    }

    /**
     * Adds the threads on a [scale]: one down its middle first, then one along each edge, and then
     * all of them.
     *
     * @param number a scale and the one after it are not lit at the same time.
     */
    fun addScale(scale: Scale, layers: Int, number: Int) {
        if (layers == 1 || layers == 3 && scale.isLarge) {
            val top = Vec.middle(scale.top[0], scale.top[1])
            val crossings = scale.faces.map { Crossing(it, top, scale.tip) }
            addThread(ThreadLine.through(crossings), MIDDLE_WIDTH, MetalFabric.phase(number))
        }
        if (layers == 1) {
            return
        }
        for (side in 0..1) {
            val wide = scale.wide[side]
            val other = scale.wide[1 - side]
            addEdge(scale, scale.top[side], wide, other, number)
            addEdge(scale, wide, scale.tip, other, number + 1)
        }
    }

    /** Adds the same threads to a [scale] of a shield. */
    fun addScale(scale: ShieldScale, layers: Int, number: Int) {
        if (layers != 2) {
            val (top, bottom) = scale.ends
            val crossings = scale.faces.map { Crossing(it, top, bottom) }
            addThread(ThreadLine.through(crossings), MIDDLE_WIDTH, MetalFabric.phase(number))
        }
        if (layers > 1) {
            scale.edges.forEachIndexed { index, (face, other) ->
                addEdge(face, other, textureOf(number + index))
            }
        }
    }

    /** This is the same for every second edge only, because there are two textures. */
    private fun textureOf(number: Int): Int =
        if (number % 2 == 0) FortifiedTextures.EDGES else FortifiedTextures.THREAD

    /** Adds a thread next to the line from [top] to [bottom]. */
    private fun addEdge(scale: Scale, top: Vec, bottom: Vec, other: Vec, number: Int) {
        val isBelow = bottom == scale.tip
        if (!scale.isLarge) {
            val face = scale.faces.firstOrNull { top in it.corners && bottom in it.corners }
            val third = face?.corners?.firstOrNull { it != top && it != bottom } ?: return
            addEdge(face, third, textureOf(number))
            return
        }
        val whole = scale.faces.firstOrNull { it.corners.toSet() == setOf(top, bottom, other) }
        if (whole != null && !isBelow) {
            addEdge(whole, other, textureOf(number))
            return
        }
        val parts = scale.faces.filter { (scale.tip in it.corners) == isBelow }
        val label = labels.of(parts)
        val places =
            (0 until EDGES_PER_STREAK)
                .map { (it + number) % EDGES_PER_STREAK }
                .map { before -> longFrame(top, bottom, other, before) }
                .firstOrNull { places -> places.all { it.y <= 0 && taken.isFree(it, label) } }
                ?: return
        addFrame(places, label, weightsOf(parts, label))
        parts.forEach { addFace(it, FortifiedTextures.THREAD, frames.lastIndex) }
    }

    /**
     * A texture that is longer than the edge, so that the light is somewhere else most of the time.
     * The points are always exact, because the distance between two points of the scale is as well.
     */
    private fun longFrame(top: Vec, bottom: Vec, other: Vec, before: Int): List<Vec> {
        val edge = bottom - top
        val origin = top - edge * before.toDouble()
        return listOf(origin, origin + (other - top), origin + edge * EDGES_PER_STREAK.toDouble())
    }

    /**
     * Without a texture frame the texture starts at the first corner of a face, its right side is
     * at the second one, and it goes down to the third one. So the second one has to be [other].
     */
    private fun addEdge(face: ClothFace, other: Vec, texture: Int) {
        val second = face.corners.indexOf(other)
        val corners = listOf(second + 2, second, second + 1).map { copy(face, it % 3) }
        faces += Face(face, corners, texture, WornModel.NONE)
    }

    private fun addFace(face: ClothFace, texture: Int, frame: Int) {
        faces += Face(face, face.points.indices.map { copy(face, it) }, texture, frame)
    }

    private fun copy(face: ClothFace, corner: Int): Int {
        val point = face.points[corner]
        return copied.getOrPut(face.model to point) {
            val place = face.model.point(point)
            // The client only has one point at every place, and that follows the first joint there.
            val label = taken.jointAt(place) ?: face.model.labels[point]
            points += Point(place, label, face.model.weights.getOrElse(point) { emptyList() })
            points.lastIndex
        }
    }

    private fun weightsOf(faces: List<ClothFace>, label: Int): List<Int> {
        for (face in faces) {
            val corner = face.labels.indexOf(label)
            if (corner != -1) {
                return face.model.weights.getOrElse(face.points[corner]) { emptyList() }
            }
        }
        return emptyList()
    }

    fun build(): WornModel? {
        if (faces.isEmpty()) {
            return null
        }
        val hasWeights = armor.any { it.weights.isNotEmpty() }
        fun of(part: (WornModel) -> IntArray) =
            IntArray(faces.size) { face ->
                val source = faces[face].source
                part(source.model)[source.index]
            }
        return WornModel(
            x = IntArray(points.size) { points[it].place.x.toInt() },
            y = IntArray(points.size) { points[it].place.y.toInt() },
            z = IntArray(points.size) { points[it].place.z.toInt() },
            labels = IntArray(points.size) { points[it].label },
            weights = if (hasWeights) points.map { it.weights } else emptyList(),
            a = IntArray(faces.size) { faces[it].corners[0] },
            b = IntArray(faces.size) { faces[it].corners[1] },
            c = IntArray(faces.size) { faces[it].corners[2] },
            colours = IntArray(faces.size) { WornModelDecoder.WHITE },
            renderTypes = of { it.renderTypes },
            priorities = of { it.priorities },
            alphas = of { it.alphas },
            faceLabels = of { it.faceLabels },
            biases = of { it.biases }.map { (it + 1).coerceAtMost(MOST_BIAS) }.toIntArray(),
            textures = IntArray(faces.size) { faces[it].texture },
            textureFrames = IntArray(faces.size) { faces[it].frame },
            frames = frames,
        )
    }

    private companion object {
        const val MIDDLE_WIDTH = 1.0
        const val MOST_BIAS = 127

        /** How many times the edge of a scale fits into its texture. */
        const val EDGES_PER_STREAK = 3
    }
}
