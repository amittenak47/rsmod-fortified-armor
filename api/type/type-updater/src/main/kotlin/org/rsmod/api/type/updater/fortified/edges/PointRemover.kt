package org.rsmod.api.type.updater.fortified.edges

import java.util.TreeSet
import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec

/**
 * Takes out points that the cut added and that nobody would miss, by moving each onto one of its
 * neighbours. The points of the armor itself always stay.
 *
 * @param bend how far the line between metal and armor can move.
 * @param tilt how much of its direction a face has to keep. (`1.0` for all of it)
 */
internal class PointRemover
private constructor(
    private val surface: ArmorSurface,
    private val cut: CutArmor,
    private val bend: Double,
    private val tilt: Double,
) {
    /** Faces that look the same. The line between two groups has to stay. */
    private data class Group(
        val sheet: Int,
        val isMetal: Boolean,
        val colour: Int,
        val priority: Int,
    )

    private val groups =
        cut.faces.map { (_, face, isMetal) ->
            Group(
                sheet = surface.sheetOf[face],
                isMetal = isMetal,
                colour = surface.faces.colours[face],
                priority = surface.faces.model.priorities[face],
            )
        }

    /** The corners of each face, or `null` once it is gone. */
    private val corners = cut.faces.map { it.corners }.toMutableList<IntArray?>()

    private val points = HashMap<Place, Vec>()

    /** The faces around each place. */
    private val facesAt = LinkedHashMap<Place, TreeSet<Int>>()

    init {
        cut.places.forEachIndexed { point, place -> points.putIfAbsent(place, cut.points[point]) }
        cut.faces.forEachIndexed { face, (corners) ->
            for (corner in corners) facesAt.getOrPut(cut.places[corner], ::TreeSet) += face
        }
    }

    private fun removeAll(): CutArmor {
        val own = cut.places.take(surface.faces.points.size).toHashSet()
        val added = facesAt.keys.filter { it !in own }
        for (round in 1..ROUNDS) {
            val removed = added.count { remove(it) }
            if (removed < WORTH_ANOTHER_ROUND) break
        }
        val faces =
            cut.faces.mapIndexedNotNull { index, (_, face, isMetal) ->
                corners[index]?.let { CutArmor.Face(it, face, isMetal) }
            }
        return CutArmor(cut.points, cut.labels, faces)
    }

    private fun placesOf(face: Int): List<Place> = checkNotNull(corners[face]).map(cut.places::get)

    private fun remove(place: Place): Boolean {
        val around = facesAt[place]?.toList().orEmpty()
        if (around.isEmpty()) return false
        val neighbours = LinkedHashMap<Place, MutableList<Int>>()
        for (face in around) {
            for (other in placesOf(face)) {
                if (other != place) neighbours.getOrPut(other, ::ArrayList) += face
            }
        }
        // Where two groups of faces meet, the point can only move along the line between them.
        val line =
            neighbours.filterValues { it.size != 2 || groups[it[0]] != groups[it[1]] }.keys.toList()
        if (neighbours.values.any { it.size > 2 } || (line.isNotEmpty() && line.size != 2)) {
            return false
        }
        var target: Place? = null
        var lowestCost = 0.0
        for (neighbour in line.ifEmpty { neighbours.keys }) {
            val cost = cost(place, neighbour, around, neighbours, line) ?: continue
            if (target == null || cost < lowestCost) {
                target = neighbour
                lowestCost = cost
            }
        }
        if (target == null) return false
        move(place, target, around, neighbours.getValue(target))
        return true
    }

    /** Returns how much worse the model looks after this, or `null` if it can not be done. */
    private fun cost(
        place: Place,
        target: Place,
        around: List<Int>,
        neighbours: Map<Place, List<Int>>,
        line: List<Place>,
    ): Double? {
        val from = points.getValue(place)
        val to = points.getValue(target)
        val shift = if (line.isEmpty()) 0.0 else shift(from, to, line.single { it != target })
        if (shift == null || shift > bend) return null

        // Both can only have the neighbours of their common faces, or the surface would fold.
        val shared = neighbours.getValue(target)
        val nextToTarget = facesAt.getValue(target).flatMapTo(HashSet(), ::placesOf)
        if (neighbours.keys.count { it != target && it in nextToTarget } != shared.size) return null

        var lowestQuality = 1.0
        for (face in around) {
            if (face in shared) continue
            val moved = placesOf(face).map { points.getValue(if (it == place) target else it) }
            val (a, b, c) = moved
            val normal = (b - a) cross (c - a)
            val length = normal.length()
            if (length < 0.5) return null
            val kept = (normal dot surface.faces.normals[cut.faces[face].source]) / length
            if (kept < tilt || abs((from - to) dot normal) / length > 0.5) return null
            val longest =
                moved.indices.maxOf { i -> (moved[i] - moved[(i + 2) % 3]).let { it dot it } }
            lowestQuality = minOf(lowestQuality, length / longest)
        }
        return if (lowestQuality > 0.06) shift - 0.3 * lowestQuality else null
    }

    /** Returns how far a point is from the line between its two neighbours on a rim. */
    private fun shift(point: Vec, target: Vec, otherEnd: Place): Double? {
        val end = points.getValue(otherEnd)
        val along = target - end
        val size = along dot along
        if (size < TINY) return null
        val share = (((point - end) dot along) / size).coerceIn(0.0, 1.0)
        return (point - end - along * share).length()
    }

    /** @param gone the faces between both places, which have no size left after this. */
    private fun move(place: Place, target: Place, around: List<Int>, gone: List<Int>) {
        // A face keeps the point of the face next to it, as each of them can have another joint.
        val replacements = HashMap<Int, Int>()
        var last = 0
        for (face in gone) {
            val points = checkNotNull(corners[face])
            last = points.first { cut.places[it] == target }
            replacements[points.first { cut.places[it] == place }] = last
        }
        for (face in around) {
            val points = checkNotNull(corners[face])
            if (face in gone) {
                for (other in placesOf(face)) {
                    if (other != place) facesAt.getValue(other) -= face
                }
                corners[face] = null
            } else {
                corners[face] =
                    IntArray(3) {
                        val point = points[it]
                        if (cut.places[point] == place) replacements[point] ?: last else point
                    }
                facesAt.getValue(target) += face
            }
        }
        facesAt -= place
    }

    companion object {
        private const val ROUNDS = 4
        private const val WORTH_ANOTHER_ROUND = 3

        fun remove(surface: ArmorSurface, cut: CutArmor, bend: Double, tilt: Double): CutArmor =
            PointRemover(surface, cut, bend, tilt).removeAll()
    }
}
