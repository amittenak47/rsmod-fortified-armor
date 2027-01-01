package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE

/**
 * Splits the faces of armor along the line where its metal ends. An edge is always split for all
 * faces that share it, so there are never any gaps.
 */
internal class MetalCutter
private constructor(private val surface: ArmorSurface, private val field: MetalField) {
    private val armor = surface.faces
    private val points = ArrayList(armor.points)
    private val places = points.mapTo(ArrayList(), ::Place)
    private val labels = armor.model.labels.toCollection(ArrayList())

    /** A part of a face. */
    private class Part(val corners: IntArray, val face: Int)

    private var parts =
        (0 until armor.count).filter { armor.areas[it] > 0 }.map { Part(armor.corners[it], it) }

    /** Points that were added on an edge between two others. */
    private val added = HashMap<Triple<Int, Int, Place>, Int>()

    private fun canBeMetal(part: Part): Boolean = surface.sheetOf[part.face] != NONE

    private fun cut(): CutArmor {
        splitCrossedEdges()
        splitCurves()
        return CutArmor(points, labels, cutAlongLine())
    }

    /** Splits edges until the line crosses each of them at most once. */
    private fun splitCrossedEdges() {
        repeat(CROSSING_ROUNDS) {
            val splits = HashMap<PlacePair, List<Vec>>()
            for (part in parts.filter(::canBeMetal)) {
                for (i in 0..2) {
                    val a = part.corners[i]
                    val b = part.corners[(i + 1) % 3]
                    val edge = edgeBetween(places[a], places[b])
                    if (edge in splits || places[a] == places[b]) continue
                    val along = points[b] - points[a]
                    val crossings = crossings(part.face, a, b)
                    if (crossings.size > 1 && along.length() > 3) {
                        val middle = along * (crossings[0] + crossings[1]) / 2.0
                        splits[edge] = listOf(points[a] + middle)
                    }
                }
            }
            if (splits.isEmpty()) return
            parts = divide(splits)
        }
    }

    /** Large faces that the line crosses in a curve get one more point. */
    private fun splitCurves() {
        repeat(CURVE_ROUNDS) {
            val splits = HashMap<PlacePair, List<Vec>>()
            for (part in parts.filter(::canBeMetal)) {
                val ends =
                    (0..2).mapNotNull { i ->
                        val a = part.corners[i]
                        val b = part.corners[(i + 1) % 3]
                        val crossing = crossings(part.face, a, b).singleOrNull()
                        crossing?.let { points[a] + (points[b] - points[a]) * it }
                    }
                if (ends.size != 2 || (ends[0] - ends[1]).length() <= 5) continue
                val middle = (ends[0] + ends[1]) / 2.0
                if (abs(field.at(part.face, listOf(middle)).single()) <= 1.1) continue
                val (a, b) = longestEdge(part)
                splits.getOrPut(edgeBetween(places[a], places[b])) {
                    listOf((points[a] + points[b]) / 2.0)
                }
            }
            if (splits.isEmpty()) return
            parts = divide(splits)
        }
    }

    private fun longestEdge(part: Part): Pair<Int, Int> =
        (0..2)
            .map { part.corners[it] to part.corners[(it + 1) % 3] }
            .maxBy { (a, b) -> squaredDistance(points[a], points[b]) }

    /** Places are on the line for one sheet only, as the next one can have other metal. */
    private data class SheetPlace(val sheet: Int, val place: Place)

    /** Puts a point on every crossing, and then divides the faces into metal and armor. */
    private fun cutAlongLine(): List<CutArmor.Face> {
        val splits = HashMap<PlacePair, MutableList<Vec>>()
        val onLine = HashSet<SheetPlace>()
        for (part in parts.filter(::canBeMetal)) {
            val sheet = surface.sheetOf[part.face]
            for (i in 0..2) {
                val a = part.corners[i]
                val b = part.corners[(i + 1) % 3]
                val crossings = crossings(part.face, a, b)
                if (crossings.size % 2 == 0) continue
                val crossing = crossings[crossings.size / 2]
                val along = points[b] - points[a]
                // Very close to a corner, the corner itself is taken.
                if (crossing * along.length() < CLOSEST) {
                    onLine += SheetPlace(sheet, places[a])
                } else if ((1 - crossing) * along.length() < CLOSEST) {
                    onLine += SheetPlace(sheet, places[b])
                } else {
                    val point = points[a] + along * crossing
                    onLine += SheetPlace(sheet, Place(point))
                    val edge = splits.getOrPut(edgeBetween(places[a], places[b]), ::ArrayList)
                    if (edge.none { Place(it) == Place(point) }) edge += point
                }
            }
        }
        val values = HashMap<SheetPlace, Double>()
        return parts.flatMap { part ->
            val outline = outline(part, splits)
            if (canBeMetal(part)) {
                separate(part.face, outline, onLine, values)
            } else {
                faces(outline, part.face, isMetal = false)
            }
        }
    }

    /** Divides an outline in two where the line goes through it. */
    private fun separate(
        face: Int,
        outline: List<Int>,
        onLine: Set<SheetPlace>,
        values: MutableMap<SheetPlace, Double>,
    ): List<CutArmor.Face> {
        val corners = outline.map { SheetPlace(surface.sheetOf[face], places[it]) }
        val missing = outline.indices.filter { corners[it] !in values }
        val found = field.at(face, missing.map { points[outline[it]] })
        missing.forEachIndexed { index, corner -> values[corners[corner]] = found[index] }

        // Below zero for metal, above it for armor, and zero on the line between them.
        val signs = corners.map { if (it in onLine) 0 else if (values.getValue(it) < 0) -1 else 1 }
        if (-1 !in signs || 1 !in signs) {
            val isMetal = -1 in signs || 1 !in signs && isMetal(face, outline)
            return faces(outline, face, isMetal)
        }
        val ends = signs.indices.filter { signs[it] == 0 }
        for (first in ends) {
            for (second in ends.filter { it > first }) {
                val sides =
                    listOf((first..second).toList(), (second until outline.size) + (0..first))
                val isDivided =
                    sides.all { side ->
                        side.size > 2 && !(side.any { signs[it] < 0 } && side.any { signs[it] > 0 })
                    }
                if (isDivided) {
                    return sides.flatMap { side ->
                        divide(side.map(outline::get), face, side.any { signs[it] < 0 })
                    }
                }
            }
        }
        return Triangles.divide(points, outline, armor.normals[face]).map {
            CutArmor.Face(it, face, isMetal(face, it.toList()))
        }
    }

    /** Returns an outline as faces that are all metal, or all armor. */
    private fun faces(outline: List<Int>, face: Int, isMetal: Boolean): List<CutArmor.Face> =
        if (outline.size == 3) {
            listOf(CutArmor.Face(outline.toIntArray(), face, isMetal))
        } else {
            divide(outline, face, isMetal)
        }

    private fun divide(outline: List<Int>, face: Int, isMetal: Boolean): List<CutArmor.Face> =
        Triangles.divide(points, outline, armor.normals[face]).map {
            CutArmor.Face(it, face, isMetal)
        }

    /** Returns if there is metal in the middle of an outline. */
    private fun isMetal(face: Int, outline: List<Int>): Boolean {
        val middle = outline.map(points::get).sum() / outline.size.toDouble()
        return field.at(face, listOf(middle)).single() < 0
    }

    private fun divide(splits: Map<PlacePair, List<Vec>>): List<Part> =
        parts.flatMap { part ->
            val outline = outline(part, splits)
            if (outline.size == 3) {
                listOf(part)
            } else {
                Triangles.divide(points, outline, armor.normals[part.face]).map {
                    Part(it, part.face)
                }
            }
        }

    /** Returns the corners of a part together with the new points on its edges. */
    private fun outline(part: Part, splits: Map<PlacePair, List<Vec>>): List<Int> =
        (0..2).flatMap { i ->
            val a = part.corners[i]
            val b = part.corners[(i + 1) % 3]
            val between = splits[edgeBetween(places[a], places[b])].orEmpty()
            val sorted = between.sortedBy { squaredDistance(it, points[a]) }
            listOf(a) + sorted.map { pointBetween(a, b, it) }
        }

    private fun pointBetween(a: Int, b: Int, point: Vec): Int =
        added.getOrPut(Triple(minOf(a, b), maxOf(a, b), Place(point))) {
            val isCloserToA = squaredDistance(point, points[a]) <= squaredDistance(point, points[b])
            points += point
            places += Place(point)
            labels += if (isCloserToA) labels[a] else labels[b]
            points.lastIndex
        }

    /** Returns where the line crosses an edge, from `0.0` at [a] to `1.0` at [b]. */
    private fun crossings(face: Int, a: Int, b: Int): List<Double> {
        val along = points[b] - points[a]
        val steps = ((along.length() / LONGEST_STEP).toInt() + 1).coerceAtLeast(2)
        val shares = List(steps + 1) { if (it == steps) 1.0 else it * (1.0 / steps) }
        val values = field.at(face, shares.map { points[a] + along * it })
        return (0 until steps).mapNotNull { i ->
            if ((values[i] < 0) == (values[i + 1] < 0)) return@mapNotNull null
            val size = (abs(values[i]) + abs(values[i + 1])).coerceAtLeast(TINY)
            shares[i] + (shares[i + 1] - shares[i]) * abs(values[i]) / size
        }
    }

    private fun squaredDistance(a: Vec, b: Vec): Double = (a - b).let { it dot it }

    companion object {
        private const val CROSSING_ROUNDS = 5
        private const val CURVE_ROUNDS = 2
        private const val LONGEST_STEP = 1.2

        /** New points are never closer to a corner than this. */
        private const val CLOSEST = 0.55

        fun cut(surface: ArmorSurface, field: MetalField): CutArmor =
            MetalCutter(surface, field).cut()
    }
}
