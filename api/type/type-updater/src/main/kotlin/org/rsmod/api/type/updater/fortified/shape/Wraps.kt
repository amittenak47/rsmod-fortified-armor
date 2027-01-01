package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.GridLabels
import org.rsmod.api.type.updater.fortified.Limb
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMath
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Rims

/**
 * The client draws the faces of a player from priority 0 to 9, and puts 10 and 11 between those by
 * their depth. Arms use 10, and this is how plates are drawn after the arm that they are on.
 */
internal const val ARM_PRIORITY: Int = 10
internal const val LAST_PRIORITY: Int = 11

internal fun degrees(vararg angles: Int): List<Double> = angles.map { it.toDouble() }

/** Returns directions all around a limb, for everything that is closed. */
internal fun circle(step: Int): List<Double> = (0 until 360 step step).map { it.toDouble() }

/** Moves each column of a row out by one of these distances. */
internal fun bumps(vararg out: Double): List<Limb.Bump> = out.map { Limb.Bump(it) }

/** Moves each column of a row out and down. */
internal fun bumps(vararg outAndDown: Pair<Double, Double>): List<Limb.Bump> =
    outAndDown.map { (out, down) -> Limb.Bump(out, down) }

internal fun label(label: Int): GridLabels = { _, _ -> label }

/** Adds a plate that lies around the [limb], with a column for each of the [angles]. */
internal fun PlateMesh.wrap(
    limb: Limb,
    angles: List<Double>,
    rows: List<Limb.Row>,
    label: Int,
    priority: Int,
    material: Material = Material.METAL,
    rims: Rims = Rims(),
    isLoop: Boolean = false,
    columnPriorities: List<Int>? = null,
) {
    slab(
        grid = limb.wrap(angles, rows),
        outward = limb::outward,
        labels = label(label),
        priority = priority,
        material = material,
        rims = rims,
        isLoop = isLoop,
        columnPriorities = columnPriorities,
    )
}

/** Adds a stud on a plate around a [limb], at this [distance] from the armor below the plate. */
internal fun PlateMesh.stud(
    limb: Limb,
    degrees: Double,
    height: Double,
    distance: Double,
    label: Int,
    priority: Int,
    width: Double,
    length: Double,
    area: Double = 2.0,
) {
    val point = limb.point(degrees, height, limb.distance(degrees, height, area) + distance)
    stud(point, limb.outward(point), label, priority, width, length)
}

/**
 * Returns the priorities for plates around an arm. The client only sorts the faces of arms by their
 * depth, so a large face of a sleeve could be drawn over a plate. Everything that looks away from
 * the body is drawn after them instead. On the arm behind the body this is never seen, as it looks
 * away from the viewer there.
 *
 * @param outward how far a column has to look away from the body, from `0.0` to `1.0` for none.
 */
internal fun armPriorities(angles: List<Double>, outward: Double): List<Int> =
    angles.zipWithNext { from, to ->
        if (PlateMath.sin((from + to) / 2) > outward) LAST_PRIORITY else ARM_PRIORITY
    }

/** The directions that a sleeve has its columns in. */
internal val SLEEVE: List<Double> = circle(step = 45)

/** The same as [armPriorities] for a closed sleeve. */
internal fun sleevePriorities(outward: Double): List<Int> = armPriorities(SLEEVE + 360.0, outward)

/**
 * One row of a sleeve.
 *
 * @property swell how much of the largest swelling of the sleeve this row has, up to `1.0`.
 */
internal class SleeveRow(val height: Double, val lift: Double, val swell: Double = 0.0)

/**
 * Adds a closed sleeve around a [limb]. It evens out small bumps of the armor below it.
 *
 * @param label returns the joint for a height, as a sleeve over the elbow has to bend there.
 * @param swelling how far each of the 8 columns can swell out.
 */
internal fun PlateMesh.sleeve(
    limb: Limb,
    rows: List<SleeveRow>,
    label: (height: Double) -> Int,
    priorities: List<Int>,
    material: Material,
    swelling: List<Double>? = null,
    rims: Rims = Rims(),
) {
    val grid =
        rows.map { row ->
            val distances = SLEEVE.map { limb.distance(it, row.height, area = 1.0) }
            SLEEVE.mapIndexed { column, angle ->
                val before = distances[(column + SLEEVE.size - 1) % SLEEVE.size]
                val after = distances[(column + 1) % SLEEVE.size]
                val even = (before + 2 * distances[column] + after) / 4
                val swell = (swelling?.get(column) ?: 0.0) * row.swell
                limb.point(angle, row.height, even + row.lift + swell)
            }
        }
    slab(
        grid = grid,
        outward = limb::outward,
        labels = { row, _ -> label(rows[row].height) },
        priority = priorities.first(),
        material = material,
        rims = rims,
        isLoop = true,
        columnPriorities = priorities,
    )
}
