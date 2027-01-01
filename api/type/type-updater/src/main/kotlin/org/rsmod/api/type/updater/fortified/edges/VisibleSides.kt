package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornPiece

/**
 * Pictures of the armor from eight sides that only have the depth of what is in front. They tell if
 * a place on the armor can be seen, or is behind some other part of it.
 */
internal class VisibleSides(faces: ArmorFaces) {
    private val sides = List(SIDES) { Side(faces, EdgeMath.Turn(it * 360.0 / SIDES)) }

    /**
     * Returns how much of each of the [points] can be seen, added up over all sides.
     *
     * @param normals the directions that the armor faces there.
     * @param slack points that are behind something by less than this still count.
     */
    fun seen(points: List<Vec>, normals: List<Vec>, slack: Double = 1.2): DoubleArray =
        DoubleArray(points.size) { i ->
            sides.fold(0.0) { sum, side -> sum + side.seen(points[i], normals[i], slack) }
        }

    private class Side(faces: ArmorFaces, private val turn: EdgeMath.Turn) {
        private val left: Double
        private val top: Double
        private val width: Int
        private val height: Int
        private val depths: DoubleArray

        init {
            val across = DoubleArray(faces.points.size) { across(faces.points[it]) }
            val down = DoubleArray(faces.points.size) { faces.points[it].y }
            val depth = DoubleArray(faces.points.size) { depth(faces.points[it]) }
            left = across.min() - 2
            top = down.min() - 2
            width = ((across.max() - left) * SCALE).toInt() + 4
            height = ((down.max() - top) * SCALE).toInt() + 4
            depths = DoubleArray(width * height) { FAR }
            for (face in 0 until faces.count) {
                if (faces.model.alphas[face] >= WornPiece.FIRST_HIDDEN_ALPHA) continue
                val (a, b, c) = faces.corners[face]
                val triangle =
                    Triangle2D(
                        x = doubleArrayOf(column(across[a]), column(across[b]), column(across[c])),
                        y = doubleArrayOf(row(down[a]), row(down[b]), row(down[c])),
                    )
                if (!triangle.isVisible) continue
                triangle.forEachPixel(width, height) { pixel, first, second ->
                    val third = 1 - first - second
                    val own = first * depth[a] + second * depth[b] + third * depth[c]
                    if (own < depths[pixel]) depths[pixel] = own
                }
            }
        }

        fun seen(point: Vec, normal: Vec, slack: Double): Double {
            val facing = -depth(normal)
            val column = (column(across(point)) + 0.5).toInt().coerceIn(0, width - 1)
            val row = (row(point.y) + 0.5).toInt().coerceIn(0, height - 1)
            val isInFront = depth(point) <= depths[row * width + column] + slack
            return if (facing > 0 && isInFront) facing else 0.0
        }

        private fun column(across: Double): Double = (across - left) * SCALE

        private fun row(down: Double): Double = (down - top) * SCALE

        private fun across(point: Vec): Double = Math.fma(point.z, turn.sin, point.x * turn.cos)

        private fun depth(point: Vec): Double = Math.fma(point.z, turn.cos, point.x * -turn.sin)
    }

    private companion object {
        const val SIDES = 8

        /** Pixels for each unit. */
        const val SCALE = 2.0
        const val FAR = 1e9
    }
}
