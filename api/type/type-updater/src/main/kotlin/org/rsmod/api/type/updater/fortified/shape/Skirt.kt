package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.abs
import kotlin.math.min
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Surface
import org.rsmod.api.type.updater.fortified.Vec

/** How long the part of leg armor is that covers both legs at once. */
internal enum class Skirt {
    /** Trousers, where each leg can be seen. */
    None,

    /** Ends above the shins. */
    Short,

    /** Covers the shins as well. */
    Long;

    companion object {
        fun of(wearer: Wearer): Skirt {
            val sides = listOf(Surface.View.Front, Surface.View.Back).map(wearer.piece::surface)
            // Trousers are open between the legs.
            fun isClosed(y: Double) =
                sides.all { side -> listOf(-3.0, 0.0, 3.0).all { side.depth(it, y) != null } }
            return when {
                !isClosed(-76.0) -> None
                isClosed(-36.0) -> Long
                else -> Short
            }
        }
    }
}

/**
 * The third plate for long skirts. It hangs between the hips, in front and behind, as guards for
 * the shins would make a robe look like trousers.
 */
internal object MiddlePlate {
    private class Row(val height: Double, val halfWidth: Double, val lift: Double, val tip: Double)

    private val rows =
        listOf(
            Row(-110.0, halfWidth = 4.5, lift = 1.2, tip = 0.0),
            Row(-98.0, halfWidth = 6.5, lift = 2.4, tip = 0.0),
            Row(-80.0, halfWidth = 8.0, lift = 3.2, tip = 1.0),
            Row(-64.0, halfWidth = 7.0, lift = 3.4, tip = 7.0),
        )

    fun draw(mesh: PlateMesh, wearer: Wearer) {
        for (view in listOf(Surface.View.Front, Surface.View.Back)) {
            val side = wearer.piece.surface(view)
            val grid =
                rows.map { row ->
                    listOf(-1.0, 0.0, 1.0).map { column ->
                        val x = column * row.halfWidth
                        val middle = 1 - abs(column)
                        val armor = side.closest(x, row.height, distance = 2.0)
                        val body = if (armor == null) -9.0 else min(armor, -7.0)
                        side.point(x, row.height + row.tip * middle, body - row.lift - 1.4 * middle)
                    }
                }
            mesh.slab(
                grid = grid,
                outward = { Vec(it.x * 0.03, 0.0, side.outward.z) },
                labels = label(Joints.HIPS),
                priority = 3,
            )
            mesh.stud(grid[1][1], side.outward, Joints.HIPS, 4, width = 1.7, height = 1.4)
        }
    }
}
