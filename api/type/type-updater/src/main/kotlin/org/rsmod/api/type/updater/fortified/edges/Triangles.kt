package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec

/** Divides flat outlines into triangles. */
internal object Triangles {
    private const val MARGIN = 1e-6

    /**
     * Cuts off the corner that makes the best triangle until nothing is left. Points in the middle
     * of a side are allowed.
     *
     * @param outline the numbers of [points] around the outline.
     * @param normal the direction that the outline faces.
     */
    fun divide(points: List<Vec>, outline: List<Int>, normal: Vec): List<IntArray> {
        val left = ArrayList(outline)
        val triangles = ArrayList<IntArray>()
        while (left.size > 2) {
            var best = -1
            var bestQuality = 0.0
            for (i in left.indices) {
                val quality = quality(points, left, i, normal)
                if (quality != null && (best == -1 || quality > bestQuality)) {
                    best = i
                    bestQuality = quality
                }
            }
            if (best == -1) break
            triangles += corner(left, best)
            left.removeAt(best)
        }
        return triangles
    }

    private fun corner(outline: List<Int>, index: Int): IntArray {
        val size = outline.size
        val before = outline[(index + size - 1) % size]
        return intArrayOf(before, outline[index], outline[(index + 1) % size])
    }

    /** Returns how even the sides of a corner are, or `null` if it can not be cut off. */
    private fun quality(points: List<Vec>, outline: List<Int>, index: Int, normal: Vec): Double? {
        val corner = corner(outline, index)
        val (a, b, c) = corner.map(points::get)
        val first = b - a
        val second = c - b
        val third = a - c
        val area = ((first cross second) dot normal) / 2
        if (area < MARGIN) return null
        val isFree = outline.all { it in corner || !isInside(points[it], listOf(a, b, c), normal) }
        if (!isFree) return null
        return area / maxOf(first dot first, second dot second, third dot third)
    }

    /**
     * Returns if a place on the same plane is inside of these [corners], or on one of their sides.
     */
    fun isInside(point: Vec, corners: List<Vec>, normal: Vec): Boolean =
        corners.indices.all { i ->
            val from = corners[i]
            val to = corners[(i + 1) % corners.size]
            (((to - from) cross (point - from)) dot normal) >= -MARGIN
        }
}
