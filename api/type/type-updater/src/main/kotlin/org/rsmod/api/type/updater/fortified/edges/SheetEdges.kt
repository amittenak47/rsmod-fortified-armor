package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.api.type.updater.fortified.edges.ArmorSurface.Kind

/**
 * A part of the line where a sheet ends.
 *
 * @property face the face of the sheet.
 * @property from a number in [ArmorFaces.places], like [to].
 * @property outward the direction along the face that leads out of the sheet.
 */
internal class SheetEdge(
    val face: Int,
    val from: Int,
    val to: Int,
    val outward: Vec,
    val border: Border,
) {
    /** What is on the other side of an edge. */
    enum class Border {
        /** Nothing, the armor ends here. */
        Open,

        /** A trim, a spike or anything else that can not become metal. */
        Trim,

        /** Another colour on the same flat surface. */
        Paint,

        /** Almost the same colour on the same flat surface. */
        Flat,

        /** Another sheet at an angle. */
        Step;

        /** Only the colour changes here, so it is no real edge. */
        val isOnlyColour: Boolean
            get() = this == Paint || this == Flat
    }
}

/** Finds all edges where sheets end. */
internal object SheetEdges {
    private const val LONG_ENOUGH = 14.0

    /**
     * The line around a stud, a spike or an emblem in the middle of a sheet is not an edge of the
     * sheet, so that is left out.
     */
    fun find(surface: ArmorSurface): List<SheetEdge> {
        val edges = all(surface)
        val lines = connected(edges, surface)
        val sizes = lines.map { line -> size(line, surface) }
        val largest = HashMap<Int, Double>()
        for ((line, size) in lines.zip(sizes)) {
            largest.merge(surface.sheetOf[line.first().face], size, ::maxOf)
        }
        return lines.zip(sizes).flatMap { (line, size) ->
            val sheet = surface.sheetOf[line.first().face]
            val isLong = size >= minOf(LONG_ENOUGH, 0.99 * largest.getValue(sheet))
            if (isLong || line.any { it.border == SheetEdge.Border.Open }) line else emptyList()
        }
    }

    private fun all(surface: ArmorSurface): List<SheetEdge> = buildList {
        val faces = surface.faces
        for (face in 0 until faces.count) {
            if (!surface.isPlain(face)) continue
            val corners = faces.placesOf[face]
            for ((i, other) in surface.neighbours[face].withIndex()) {
                if (other != NONE && surface.sheetOf[other] == surface.sheetOf[face]) continue
                val from = faces.places[corners[i]]
                val along = faces.places[corners[(i + 1) % 3]] - from
                if (along.length() == 0.0) continue
                val direction = along / along.length()
                val inward = from - faces.places[corners[(i + 2) % 3]]
                val outward = inward - direction * (inward dot direction)
                add(
                    SheetEdge(
                        face = face,
                        from = corners[i],
                        to = corners[(i + 1) % 3],
                        outward = outward / maxOf(outward.length(), TINY),
                        border = border(surface, face, other),
                    )
                )
            }
        }
    }

    private fun border(surface: ArmorSurface, face: Int, other: Int): SheetEdge.Border {
        if (other == NONE) return SheetEdge.Border.Open
        if (surface.kinds[other] != Kind.Plain) return SheetEdge.Border.Trim
        val faces = surface.faces
        if ((faces.normals[face] dot faces.normals[other]) <= 0.85) return SheetEdge.Border.Step
        val isPainted =
            abs(faces.lightness(face) - faces.lightness(other)) >= 20 ||
                abs(faces.saturation(face) - faces.saturation(other)) >= 2
        return if (isPainted) SheetEdge.Border.Paint else SheetEdge.Border.Flat
    }

    /** Returns the edges of each sheet that touch each other, in the order of the edges. */
    private fun connected(edges: List<SheetEdge>, surface: ArmorSurface): List<List<SheetEdge>> {
        val numbers = HashMap<Pair<Int, Int>, Int>()
        fun number(edge: SheetEdge, place: Int): Int =
            numbers.getOrPut(surface.sheetOf[edge.face] to place) { numbers.size }
        val groups = Groups(2 * edges.size)
        for (edge in edges) groups.join(number(edge, edge.from), number(edge, edge.to))
        return edges.groupBy { groups.of(number(it, it.from)) }.values.toList()
    }

    /** Returns the longest side of the box around a line. */
    private fun size(line: List<SheetEdge>, surface: ArmorSurface): Double {
        val places = line.flatMap { listOf(it.from, it.to) }.map(surface.faces.places::get)
        return listOf<(Vec) -> Double>(Vec::x, Vec::y, Vec::z).maxOf { axis ->
            places.maxOf(axis) - places.minOf(axis)
        }
    }
}
