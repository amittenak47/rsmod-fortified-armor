package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.sqrt
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornPiece

/**
 * Shows which face can be seen at every pixel, from one side. The client does not check the depth:
 * it paints one face over the other, in an order that depends on their priorities.
 */
internal object ClientPicture {
    private const val WIDTH = 190
    private const val HEIGHT = 170

    /** Pixels for each unit. */
    private const val SCALE = 1.5

    private val FIRST_GROUPS = 0..9
    private val LAST_GROUPS = 10..11

    /** Returned for pixels without a face. */
    const val NONE: Int = -1

    /** The parts of a model that matter for this. */
    class Model(
        val points: List<Vec>,
        val corners: List<IntArray>,
        val priorities: IntArray,
        val alphas: IntArray,
    )

    /** @param middle the height in the middle of the picture. */
    fun draw(model: Model, turn: EdgeMath.Turn, middle: Double): IntArray {
        val points = model.points
        val across = DoubleArray(points.size) { points[it].x * turn.cos + points[it].z * turn.sin }
        val depth = DoubleArray(points.size) { -points[it].x * turn.sin + points[it].z * turn.cos }
        val pixels = IntArray(WIDTH * HEIGHT) { NONE }
        for (face in order(model, depth)) {
            if (model.alphas[face] >= WornPiece.FIRST_HIDDEN_ALPHA) continue
            val corners = model.corners[face]
            val triangle =
                Triangle2D(
                    x = DoubleArray(3) { across[corners[it]] * SCALE + WIDTH / 2.0 },
                    y = DoubleArray(3) { (points[corners[it]].y - middle) * SCALE + HEIGHT / 2.0 },
                )
            if (triangle.isVisible) {
                triangle.forEachPixel(WIDTH, HEIGHT) { pixel, _, _ -> pixels[pixel] = face }
            }
        }
        return pixels
    }

    /** The last two groups are painted between the others, when they are behind those. */
    private fun order(model: Model, depth: DoubleArray): List<Int> {
        val radius = sqrt(model.points.maxOf { it dot it }).toInt() + 1
        val depths =
            IntArray(model.corners.size) {
                val (a, b, c) = model.corners[it]
                ((depth[a] + depth[b] + depth[c]) / 3).toInt() + radius
            }
        val groups =
            (FIRST_GROUPS + LAST_GROUPS).map { group ->
                depths.indices
                    .filter { model.priorities[it] == group }
                    .sortedByDescending { depths[it] }
            }
        fun average(vararg numbers: Int): Int {
            val faces = numbers.flatMap { groups[it] }
            return if (faces.isEmpty()) 0 else Math.floorDiv(faces.sumOf { depths[it] }, faces.size)
        }

        val last = ArrayDeque(LAST_GROUPS.flatMap { groups[it] })
        val order = ArrayList<Int>(depths.size)
        for (group in FIRST_GROUPS) {
            val limit =
                when (group) {
                    0 -> average(1, 2)
                    3 -> average(3, 4)
                    5 -> average(6, 8)
                    else -> Int.MAX_VALUE
                }
            while (last.isNotEmpty() && depths[last.first()] > limit) order += last.removeFirst()
            order += groups[group]
        }
        return order + last
    }
}
