package org.rsmod.api.type.updater.fortified.edges

/**
 * A face on a picture. The pixels of a face are found in the same way for all pictures.
 *
 * @property x the places of the three corners on the picture.
 */
internal class Triangle2D(private val x: DoubleArray, private val y: DoubleArray) {
    private val size = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0])

    /** Faces can only be seen from one side. */
    val isVisible: Boolean
        get() = size < 0

    /**
     * Calls [draw] for every pixel in this face, with how much the first two corners count there.
     */
    inline fun forEachPixel(
        width: Int,
        height: Int,
        draw: (pixel: Int, first: Double, second: Double) -> Unit,
    ) {
        val columns = maxOf(0, x.min().toInt())..minOf(width - 1, x.max().toInt() + 1)
        val rows = maxOf(0, y.min().toInt())..minOf(height - 1, y.max().toInt() + 1)
        for (row in rows) {
            for (column in columns) {
                val first = share(1, 2, column, row)
                val second = share(2, 0, column, row)
                val third = 1 - first - second
                if (first >= -MARGIN && second >= -MARGIN && third >= -MARGIN) {
                    draw(row * width + column, first, second)
                }
            }
        }
    }

    fun share(from: Int, to: Int, column: Int, row: Int): Double =
        ((x[from] - column) * (y[to] - row) - (x[to] - column) * (y[from] - row)) / size

    companion object {
        const val MARGIN: Double = 1e-6
    }
}
