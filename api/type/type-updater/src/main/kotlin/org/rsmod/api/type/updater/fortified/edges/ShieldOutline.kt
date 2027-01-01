package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt
import org.rsmod.api.type.updater.fortified.Vec

/**
 * The outline of a shield as it is seen from the side of the player, without its spikes and horns.
 * These are found by making the shield smaller until they are gone, and then larger again.
 */
internal class ShieldOutline(faces: ArmorFaces) {
    private class Cell(val down: Int, val across: Int)

    /** Cells of one unit each, which are a part of something or not. */
    private inner class Grid(private val cells: BooleanArray = BooleanArray(height * width)) {
        operator fun get(down: Int, across: Int): Boolean = cells[down * width + across]

        operator fun set(down: Int, across: Int, value: Boolean) {
            cells[down * width + across] = value
        }

        fun cells(): List<Cell> =
            cells.indices.filter { cells[it] }.map { Cell(it / width, it % width) }

        fun not(): Grid = Grid(BooleanArray(cells.size) { !cells[it] })

        /** Returns the cells right outside of these ones. */
        fun border(): List<Cell> =
            not().cells().filter { (it.down to it.across).neighbours().any { (y, z) -> get(y, z) } }

        private fun Pair<Int, Int>.neighbours(): List<Pair<Int, Int>> =
            listOf(
                    first - 1 to second,
                    first + 1 to second,
                    first to second - 1,
                    first to second + 1,
                )
                .filter { (down, across) -> down in 0 until height && across in 0 until width }
    }

    private val top: Double
    private val left: Double
    private val height: Int
    private val width: Int

    /** The square root of the area of the shield. */
    val size: Double

    private val body: Grid

    /** The cells on both sides of the outline. */
    private val rim: List<Cell>

    /** If nothing of the shield can be seen from the side, and there is no outline. */
    val isEmpty: Boolean
        get() = rim.isEmpty()

    init {
        val visible =
            (0 until faces.count)
                .filter { faces.areas[it] > 0 }
                .map { faces.placesOf[it].map(faces.places::get) }
        val points = visible.flatten()
        top = points.minOf { it.y } - MARGIN
        left = points.minOf { it.z } - MARGIN
        height = ceil(points.maxOf { it.y } + MARGIN - top).toInt()
        width = ceil(points.maxOf { it.z } + MARGIN - left).toInt()

        val all = Grid()
        for (corners in visible) fill(all, corners)
        val cells = all.cells()
        size = sqrt(cells.size.toDouble())
        val reach = WIDEST_SPIKE * size
        val outside = all.border()
        val deep = Grid()
        for (cell in cells) deep[cell.down, cell.across] = distance(cell, outside) > reach
        val deepRim = deep.not().border()
        // A shield that is as narrow as a spike stays as it is.
        body = if (deepRim.isEmpty()) all else Grid()
        if (deepRim.isNotEmpty()) {
            for (cell in cells + outside) {
                body[cell.down, cell.across] =
                    deep[cell.down, cell.across] || distance(cell, deepRim) <= reach
            }
        }
        rim = body.border() + body.not().border()
    }

    private fun fill(grid: Grid, corners: List<Vec>) {
        val rows = cells(corners.minOf { it.y } - top, corners.maxOf { it.y } - top)
        val columns = cells(corners.minOf { it.z } - left, corners.maxOf { it.z } - left)
        for (down in rows) {
            for (across in columns) {
                val y = down + 0.5 + top
                val z = across + 0.5 + left
                val sides =
                    (0..2).map { i ->
                        val from = corners[i]
                        val to = corners[(i + 1) % 3]
                        (to.y - from.y) * (z - from.z) - (to.z - from.z) * (y - from.y)
                    }
                if (sides.all { it >= 0 } || sides.all { it <= 0 }) grid[down, across] = true
            }
        }
    }

    private fun cells(from: Double, to: Double): IntRange =
        floor(from).toInt() until ceil(to).toInt()

    private fun distance(cell: Cell, others: List<Cell>): Double =
        sqrt(
            others
                .minOf {
                    val down = cell.down - it.down
                    val across = cell.across - it.across
                    down * down + across * across
                }
                .toDouble()
        )

    /** Returns how far a place is inside of the outline, and a number below zero outside of it. */
    fun depth(point: Vec): Double {
        val nearest =
            rim.minOf {
                val down = point.y - (it.down + 0.5 + top)
                val across = point.z - (it.across + 0.5 + left)
                down * down + across * across
            }
        val down = floor(point.y - top).toInt().coerceIn(0, height - 1)
        val across = floor(point.z - left).toInt().coerceIn(0, width - 1)
        return if (body[down, across]) sqrt(nearest) else -sqrt(nearest)
    }

    private companion object {
        const val MARGIN = 8

        /** Half the width of everything that is left out, as a part of the size of the shield. */
        const val WIDEST_SPIKE = 0.085
    }
}
