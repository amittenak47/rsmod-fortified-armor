package org.rsmod.api.type.updater.fortified

/**
 * What one side of a piece looks like: the closest depth at every whole number across and down.
 * Smaller depths are closer to the viewer.
 */
internal class Surface(piece: WornPiece, private val view: View) {
    /** The directions to the right, down and away for somebody who looks at this side. */
    enum class View(val across: Vec, val down: Vec, val away: Vec) {
        Front(Vec(1.0, 0.0, 0.0), Vec(0.0, 1.0, 0.0), Vec(0.0, 0.0, 1.0)),
        Back(Vec(-1.0, 0.0, 0.0), Vec(0.0, 1.0, 0.0), Vec(0.0, 0.0, -1.0)),
        Left(Vec(0.0, 0.0, 1.0), Vec(0.0, 1.0, 0.0), Vec(-1.0, 0.0, 0.0)),
        Right(Vec(0.0, 0.0, -1.0), Vec(0.0, 1.0, 0.0), Vec(1.0, 0.0, 0.0)),
        Top(Vec(1.0, 0.0, 0.0), Vec(0.0, 0.0, -1.0), Vec(0.0, 1.0, 0.0)),
    }

    private val depths = HashMap<Long, Double>()

    init {
        piece.triangles.forEach(::add)
    }

    /** The direction that this side looks to. */
    val outward: Vec = view.away * -1.0

    /** The number of whole places that are covered. */
    val area: Int
        get() = depths.size

    /**
     * What is covered, as a whole.
     *
     * @property middleX the average place, so this is where most of it is.
     */
    class Extent(
        val columns: IntRange,
        val rows: IntRange,
        val middleX: Double,
        val middleY: Double,
    )

    /** Only works if anything is covered at all. */
    fun extent(): Extent {
        val columns = depths.keys.map(::column)
        val rows = depths.keys.map(::row)
        return Extent(
            columns = columns.min()..columns.max(),
            rows = rows.min()..rows.max(),
            middleX = columns.sum().toDouble() / area,
            middleY = rows.sum().toDouble() / area,
        )
    }

    /** Returns from where to where this is covered at the height [y], or `null` for nowhere. */
    fun columnsAt(y: Double): IntRange? {
        val row = PlateMath.round(y)
        val covered = depths.keys.filter { row(it) == row }.map(::column)
        return if (covered.isEmpty()) null else covered.min()..covered.max()
    }

    private fun add(triangle: WornPiece.Triangle) {
        val x = IntArray(3) { (triangle.corners[it] dot view.across).toInt() }
        val y = IntArray(3) { (triangle.corners[it] dot view.down).toInt() }
        val z = DoubleArray(3) { triangle.corners[it] dot view.away }
        val area = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0])
        if (area >= 0) {
            // This face looks away from the viewer.
            return
        }
        for (row in y.min()..y.max()) {
            for (column in x.min()..x.max()) {
                val first = (x[1] - column) * (y[2] - row) - (x[2] - column) * (y[1] - row)
                val second = (x[2] - column) * (y[0] - row) - (x[0] - column) * (y[2] - row)
                val weight0 = first.toDouble() / area
                val weight1 = second.toDouble() / area
                val weight2 = 1 - weight0 - weight1
                if (weight0 >= EDGE && weight1 >= EDGE && weight2 >= EDGE) {
                    val depth = weight0 * z[0] + weight1 * z[1] + weight2 * z[2]
                    depths.merge(key(column, row), depth, ::minOf)
                }
            }
        }
    }

    private fun key(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFF)

    private fun column(key: Long): Int = (key shr 32).toInt()

    private fun row(key: Long): Int = key.toInt()

    /** Returns `null` if nothing is there. */
    fun depth(x: Double, y: Double): Double? = depths[key(PlateMath.round(x), PlateMath.round(y))]

    /** Returns the closest depth of nine places that are [distance] apart. */
    fun closest(x: Double, y: Double, distance: Double): Double? {
        val steps = listOf(-distance, 0.0, distance)
        return steps.flatMap { a -> steps.mapNotNull { b -> depth(x + a, y + b) } }.minOrNull()
    }

    fun point(x: Double, y: Double, depth: Double): Vec =
        view.across * x + view.down * y + view.away * depth

    private companion object {
        /** Points right on the edge of a face belong to it. */
        const val EDGE = -1e-9
    }
}
