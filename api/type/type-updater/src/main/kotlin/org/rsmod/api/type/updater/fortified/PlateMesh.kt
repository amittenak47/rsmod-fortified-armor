package org.rsmod.api.type.updater.fortified

import kotlin.math.abs

/** Returns a direction that points out of the body at a point. */
internal typealias Outward = (Vec) -> Vec

/** Returns the joint of the point in this row and column of a grid. */
internal typealias GridLabels = (row: Int, column: Int) -> Int

/** Which sides of a grid get a visible rim. */
internal data class Rims(
    val top: Boolean = true,
    val bottom: Boolean = true,
    val first: Boolean = true,
    val last: Boolean = true,
)

/**
 * Builds the points and faces of plates. The client only draws one side of a face, so every face is
 * added together with a direction that points out of the body.
 *
 * The order of all steps matters, as it decides the order of the points and faces. The tests
 * compare them with the ones that the previews of the shapes were made with.
 */
internal class PlateMesh {
    class Face(val a: Int, val b: Int, val c: Int, val paint: Paint, val priority: Int)

    private val _points = ArrayList<Vec>()
    private val _labels = ArrayList<Int>()
    private val _faces = ArrayList<Face>()

    val points: List<Vec>
        get() = _points

    val labels: List<Int>
        get() = _labels

    val faces: List<Face>
        get() = _faces

    /** Models can only have whole numbers, so points are rounded right away. */
    fun point(point: Vec, label: Int): Int {
        val x = PlateMath.round(point.x).toDouble()
        val y = PlateMath.round(point.y).toDouble()
        val z = PlateMath.round(point.z).toDouble()
        _points += Vec(x, y, z)
        _labels += label
        return _points.lastIndex
    }

    fun triangle(a: Int, b: Int, c: Int, paint: Paint, priority: Int, outward: Vec) {
        val normal = (_points[b] - _points[a]) cross (_points[c] - _points[a])
        if (normal.x == 0.0 && normal.y == 0.0 && normal.z == 0.0) {
            return
        }
        val isInward = (normal dot outward) < 0
        val second = if (isInward) c else b
        val third = if (isInward) b else c
        _faces += Face(a, second, third, paint, priority)
    }

    /** Adds the corners [a] [b] over [c] [d] as two triangles that are split on the short side. */
    fun quad(a: Int, b: Int, c: Int, d: Int, paint: Paint, priority: Int, outward: Vec) {
        val falling = _points[a] - _points[d]
        val rising = _points[b] - _points[c]
        if ((falling dot falling) <= (rising dot rising)) {
            triangle(a, b, d, paint, priority, outward)
            triangle(a, d, c, paint, priority, outward)
        } else {
            triangle(a, b, c, paint, priority, outward)
            triangle(b, d, c, paint, priority, outward)
        }
    }

    /**
     * Adds a [grid] of points that gets a visible thickness.
     *
     * @param back the number of rows that are also closed on the inside.
     * @param columnPriorities the priority of each column, if they do not all have the same one.
     * @param isLoop if the last column meets the first one again, like a sleeve.
     */
    fun slab(
        grid: List<List<Vec>>,
        outward: Outward,
        labels: GridLabels,
        priority: Int,
        material: Material = Material.METAL,
        back: Int = 0,
        rims: Rims = Rims(),
        isLoop: Boolean = false,
        columnPriorities: List<Int>? = null,
    ) {
        val columns = grid.first().size
        val closed = if (isLoop) grid.map { it + it.first() } else grid
        val ids =
            grid.mapIndexed { r, row ->
                val own = row.mapIndexed { c, point -> point(point, labels(r, c)) }
                if (isLoop) own + own.first() else own
            }
        val slab =
            Slab(
                points = closed,
                ids = ids,
                outward = outward,
                labels = { r, c -> labels(r, c % columns) },
                rims = if (isLoop) rims.copy(first = false, last = false) else rims,
                material = material,
                priorities = columnPriorities ?: List(closed.first().size - 1) { priority },
            )
        for (r in 0 until slab.rows) {
            for (c in 0 until slab.columns) {
                quad(
                    ids[r][c],
                    ids[r][c + 1],
                    ids[r + 1][c],
                    ids[r + 1][c + 1],
                    material.paint,
                    slab.priorities[c],
                    slab.cellOutward(r, c),
                )
            }
        }
        addRims(slab)
        addBack(slab, back)
    }

    private fun addRims(slab: Slab) {
        val corners = HashMap<List<Int>, Int>()

        // The rim slopes back to the body, so it is hidden when the plate is on the far side.
        fun rimPoint(r: Int, c: Int, down: Int, across: Int): Int =
            corners.getOrPut(listOf(r, c, down, across)) {
                val point = slab.points[r][c]
                val out = slab.outward(point).unit()
                var side = Vec.ZERO
                if (down != 0) {
                    side += (point - slab.points[r - down][c]).unit()
                }
                if (across != 0) {
                    side += (point - slab.points[r][c - across]).unit()
                }
                side = (side - out * (side dot out)).unit()
                point(
                    point + side * slab.material.rimWidth - out * slab.material.rimDepth,
                    slab.labels(r, c),
                )
            }

        fun addSide(cells: List<Pair<Int, Int>>, down: Int, across: Int) {
            // A corner belongs to both of its rims.
            fun corner(r: Int, c: Int): Int =
                rimPoint(
                    r,
                    c,
                    down = if (down != 0) down else slab.downAt(r),
                    across = if (across != 0) across else slab.acrossAt(c),
                )
            for ((from, to) in cells.zipWithNext()) {
                val start = slab.points[from.first][from.second]
                val end = slab.points[to.first][to.second]
                val outward = slab.outward(Vec.middle(start, end))
                val column = minOf(from.second, to.second, slab.columns - 1)
                quad(
                    slab.ids[from.first][from.second],
                    slab.ids[to.first][to.second],
                    corner(from.first, from.second),
                    corner(to.first, to.second),
                    slab.material.rim,
                    slab.priorities[column],
                    outward,
                )
            }
        }

        val rows = 0..slab.rows
        val columns = 0..slab.columns
        if (slab.rims.top) addSide(columns.map { 0 to it }, down = -1, across = 0)
        if (slab.rims.bottom) addSide(columns.map { slab.rows to it }, down = 1, across = 0)
        if (slab.rims.first) addSide(rows.map { it to 0 }, down = 0, across = -1)
        if (slab.rims.last) addSide(rows.map { it to slab.columns }, down = 0, across = 1)
    }

    private fun addBack(slab: Slab, rows: Int) {
        for (r in 0 until rows) {
            for (c in 0 until slab.columns) {
                val middle = Vec.middle(slab.points[r][c], slab.points[r + 1][c + 1])
                val inward = slab.outward(middle) * -1.0
                val corners =
                    listOf(r to c, r to c + 1, r + 1 to c, r + 1 to c + 1).map { (row, column) ->
                        val point = slab.points[row][column]
                        val inside = point - slab.outward(point).unit() * 0.6
                        point(inside, slab.labels(row, column))
                    }
                val (a, b, d, e) = corners
                quad(a, b, d, e, slab.material.rim, slab.priorities[c], inward)
            }
        }
    }

    /** Adds a small pyramid at [base] that points along [outward]. */
    fun stud(
        base: Vec,
        outward: Vec,
        label: Int,
        priority: Int,
        width: Double = 1.6,
        height: Double = 1.4,
    ) {
        val up = outward.unit()
        val other = if (abs(up.y) < 0.9) Vec(0.0, 1.0, 0.0) else Vec(1.0, 0.0, 0.0)
        val side = (up cross other).unit()
        val front = up cross side
        val middle = base + up * 0.4
        val corners =
            listOf(side to width, front to width, side to -width, front to -width).map {
                point(middle + it.first * it.second, label)
            }
        val top = point(base + up * (height + 0.6), label)
        for (i in corners.indices) {
            triangle(corners[i], corners[(i + 1) % 4], top, Paint.Studs, priority, up)
        }
    }

    private class Slab(
        val points: List<List<Vec>>,
        val ids: List<List<Int>>,
        val outward: Outward,
        val labels: GridLabels,
        val rims: Rims,
        val material: Material,
        val priorities: List<Int>,
    ) {
        /** The number of cells, which is one less than the number of points. */
        val rows = points.size - 1
        val columns = points.first().size - 1

        fun cellOutward(r: Int, c: Int): Vec =
            outward(
                Vec.middle(points[r][c], points[r + 1][c + 1], points[r][c + 1], points[r + 1][c])
            )

        fun downAt(r: Int): Int =
            when {
                rims.top && r == 0 -> -1
                rims.bottom && r == rows -> 1
                else -> 0
            }

        fun acrossAt(c: Int): Int =
            when {
                rims.first && c == 0 -> -1
                rims.last && c == columns -> 1
                else -> 0
            }
    }
}

/** Returns the same points and faces as a model with the textures that are sent for each player. */
internal fun PlateMesh.toModel(colours: ArmorColours): WornModel =
    WornModel(
        x = IntArray(points.size) { points[it].x.toInt() },
        y = IntArray(points.size) { points[it].y.toInt() },
        z = IntArray(points.size) { points[it].z.toInt() },
        labels = labels.toIntArray(),
        weights = emptyList(),
        a = IntArray(faces.size) { faces[it].a },
        b = IntArray(faces.size) { faces[it].b },
        c = IntArray(faces.size) { faces[it].c },
        colours = IntArray(faces.size) { colours.inModel(faces[it].paint) },
        renderTypes = IntArray(faces.size) { if (faces[it].paint.isSmooth) 0 else 1 },
        priorities = IntArray(faces.size) { faces[it].priority },
        alphas = IntArray(faces.size),
        faceLabels = IntArray(faces.size),
        biases = IntArray(faces.size),
        textures = IntArray(faces.size) { Paint.textureOf(faces[it].paint) },
        textureFrames = IntArray(faces.size) { WornModel.NONE },
        frames = emptyList(),
    )
