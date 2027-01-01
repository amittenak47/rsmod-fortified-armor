package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.point

/**
 * Everything about the faces of a worn model that can be read from it directly, and the patches
 * that its designer made: areas of one colour that touch each other.
 *
 * All of this is decided on the model itself, so objs that only differ in their colours have the
 * same result.
 *
 * @property model all worn models of the armor as one, at the height where the client draws them.
 */
internal class ArmorFaces(val model: WornModel) {
    /** An area of one colour. */
    class Patch(val id: Int, val faces: IntArray, val area: Double, val colour: Int)

    val count: Int = model.faceCount

    val points: List<Vec> = List(model.pointCount, model::point)

    /** The points of each face. */
    val corners: List<IntArray> = List(count) { intArrayOf(model.a[it], model.b[it], model.c[it]) }

    /** All different places that there is a point at. */
    val places: List<Vec>

    /** The same as [corners], but with the numbers of [places]. */
    val placesOf: List<IntArray>

    val normals: List<Vec>
    val areas: DoubleArray
    val middles: List<Vec>

    /** The joint that most corners of a face have. */
    val joints: IntArray = IntArray(count) { corners[it].map(model.labels::get).mostCommon() }

    /**
     * Some models have faces with a texture and no colour. These have the number of the texture
     * here instead, which makes them a patch of their own.
     */
    val colours: IntArray =
        IntArray(count) {
            if (model.textures[it] == WornModel.NONE) model.colours[it] else model.textures[it]
        }

    val patches: List<Patch>

    private val patchesById: Map<Int, Patch>

    /** The [Patch.id] of each face. */
    val patchOf: IntArray

    /** Shows what is in front of what, from all around. */
    val sides: VisibleSides by lazy { VisibleSides(this) }

    init {
        val numbers = LinkedHashMap<Vec, Int>()
        val placeOf = IntArray(points.size) { numbers.getOrPut(points[it]) { numbers.size } }
        places = numbers.keys.toList()
        placesOf = corners.map { face -> IntArray(face.size) { placeOf[face[it]] } }

        val outward =
            corners.map { (a, b, c) -> (points[b] - points[a]) cross (points[c] - points[a]) }
        normals = outward.map(Vec::unit)
        areas = DoubleArray(count) { outward[it].length() / 2 }
        middles = corners.map { (a, b, c) -> (points[a] + points[b] + points[c]) / 3.0 }
        patchOf = findPatches()
        patches =
            (0 until count)
                .groupBy { patchOf[it] }
                .toSortedMap()
                .map { (id, faces) ->
                    val area = EdgeMath.sum(DoubleArray(faces.size) { areas[faces[it]] })
                    Patch(id, faces.toIntArray(), area, colours[id])
                }
        patchesById = patches.associateBy { it.id }
    }

    private fun findPatches(): IntArray {
        val byEdge = HashMap<Pair<Int, Int>, MutableList<Int>>()
        for ((face, corners) in placesOf.withIndex()) {
            for (i in corners.indices) {
                val a = corners[i]
                val b = corners[(i + 1) % corners.size]
                if (a != b) {
                    byEdge.getOrPut(minOf(a, b) to maxOf(a, b), ::ArrayList) += face
                }
            }
        }
        val groups = Groups(count)
        for (faces in byEdge.values) {
            for (first in faces) {
                for (second in faces) {
                    if (first < second && looksLike(first, second)) groups.join(first, second)
                }
            }
        }
        return IntArray(count, groups::of)
    }

    private fun looksLike(first: Int, second: Int): Boolean =
        colours[first] == colours[second] &&
            model.textures[first] == model.textures[second] &&
            model.alphas[first] == model.alphas[second]

    fun hue(face: Int): Int = ClientColour.hue(colours[face])

    fun saturation(face: Int): Int = ClientColour.saturation(colours[face])

    fun lightness(face: Int): Int = ClientColour.lightness(colours[face])

    fun isSkin(face: Int): Boolean = colours[face] == SKIN

    /** Returns the patch with this [id][Patch.id]. */
    fun patch(id: Int): Patch = patchesById.getValue(id)

    fun boxOf(patch: Patch): Box =
        Box.around(patch.faces.flatMap { face -> corners[face].map(points::get) })

    fun areaOf(members: List<Int>): Double =
        EdgeMath.sum(DoubleArray(members.size) { areas[members[it]] })

    companion object {
        val SKIN: Int = ClientColour.of(hue = 4, saturation = 3, lightness = 70)
    }
}

/** Joins things with numbers from zero. Every group is called like its lowest number. */
internal class Groups(count: Int) {
    private val parents = IntArray(count) { it }

    fun of(member: Int): Int {
        var current = member
        while (parents[current] != current) {
            parents[current] = parents[parents[current]]
            current = parents[current]
        }
        return current
    }

    fun join(first: Int, second: Int) {
        val a = of(first)
        val b = of(second)
        parents[maxOf(a, b)] = minOf(a, b)
    }
}
