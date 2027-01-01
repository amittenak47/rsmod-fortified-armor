package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMath
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Rims
import org.rsmod.api.type.updater.fortified.Surface
import org.rsmod.api.type.updater.fortified.Vec

/** A panel over the back that is shaped like the muscles below it. */
internal class BackPanel(wearer: Wearer, private val rows: List<Row>) {
    /**
     * @property halfWidth how far the row reaches to each side.
     * @property lift the distance to the armor.
     * @property swell how far the muscles at both sides of the back stand out.
     * @property curve how much lower the sides are than the middle.
     * @property tip how far the middle hangs down.
     */
    class Row(
        val height: Double,
        val halfWidth: Double,
        val lift: Double,
        val swell: Double,
        val curve: Double,
        val tip: Double = 0.0,
    )

    private val back = wearer.piece.surface(Surface.View.Back)
    private val heights = rows.map { it.height }

    fun halfWidthAt(y: Double): Double = PlateMath.table(y, heights, rows.map { it.halfWidth })

    fun liftAt(y: Double): Double = PlateMath.table(y, heights, rows.map { it.lift })

    fun swellAt(y: Double): Double = PlateMath.table(y, heights, rows.map { it.swell })

    /** Returns the point on this panel, and [lift] moves it farther away from the body. */
    fun point(x: Double, y: Double, lift: Double = 0.0): Vec {
        // From 0 in the middle to 1 at the sides.
        val side = min(abs(x) / halfWidthAt(y), 1.0)
        // Nothing is closer to the body than this, also where the armor is open.
        val body = -9 + 6 * max(side - 0.5, 0.0) * 2
        val armor = back.closest(x, y, distance = 2.0) ?: body
        val muscle = PlateMath.pow(PlateMath.sin(180 * min(side * 1.05, 1.0)), 0.9)
        val depth =
            min(armor, body) -
                liftAt(y) * (1 - 0.5 * max(side - 0.7, 0.0) / 0.3) -
                swellAt(y) * muscle -
                lift
        return back.point(x, y, depth)
    }

    fun outward(point: Vec): Vec = Vec(point.x * 0.03, 0.0, 1.0)

    /** Draws these [rows], which can also be only a part of the panel. */
    fun draw(
        mesh: PlateMesh,
        priority: Int,
        material: Material,
        rows: List<Row> = this.rows,
        rims: Rims = Rims(),
    ) {
        val grid =
            rows.map { row ->
                COLUMNS.map { side ->
                    val y = row.height + side * side * row.curve + row.tip * (1 - abs(side))
                    point(side * row.halfWidth, y)
                }
            }
        mesh.slab(
            grid = grid,
            outward = ::outward,
            labels = label(Joints.CHEST),
            priority = priority,
            material = material,
            rims = rims,
        )
    }

    companion object {
        /** From the left to the right side, as a part of the width of each row. */
        val COLUMNS: List<Double> = listOf(-1.0, -0.72, -0.36, 0.0, 0.36, 0.72, 1.0)
    }
}
