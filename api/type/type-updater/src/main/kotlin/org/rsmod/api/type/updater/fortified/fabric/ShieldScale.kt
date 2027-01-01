package org.rsmod.api.type.updater.fortified.fabric

import org.rsmod.api.type.updater.fortified.Vec

/**
 * A scale on a dragonhide shield. Those are small diamonds of two faces, or of four faces around a
 * point. They are all in one colour, and they only touch each other at a corner.
 */
internal class ShieldScale private constructor(val faces: List<ClothFace>) {
    /** Every outer edge, as the face that it belongs to and the corner opposite of the edge. */
    val edges: List<Pair<ClothFace, Vec>> = run {
        fun ends(edge: Pair<ClothFace, Vec>) = (edge.first.corners - edge.second).toSet()
        val all = faces.flatMap { face -> face.corners.map { face to it } }
        val counts = all.groupingBy(::ends).eachCount()
        all.filter { counts.getValue(ends(it)) == 1 }
    }

    /** The two points that are the farthest away from each other. */
    val ends: Pair<Vec, Vec> = run {
        val points = faces.flatMap { it.corners }.distinct()
        points
            .flatMap { first -> points.map { first to it } }
            .filter { (first, second) -> first.y <= second.y }
            .maxBy { (first, second) -> (second - first) dot (second - first) }
    }

    companion object {
        private const val SMALLEST_COUNT = 10
        private val SIZES = setOf(2, 4)

        /** Returns the scales in the one colour that has the most of them. */
        fun findAll(faces: List<ClothFace>): List<ShieldScale> =
            faces
                .groupBy { ClothColours.code(it.model, it.index) }
                .values
                .map { colour -> ClothFace.connected(colour).filter { it.size in SIZES } }
                .maxByOrNull { it.size }
                ?.takeIf { it.size >= SMALLEST_COUNT }
                .orEmpty()
                .map(::ShieldScale)
    }
}
