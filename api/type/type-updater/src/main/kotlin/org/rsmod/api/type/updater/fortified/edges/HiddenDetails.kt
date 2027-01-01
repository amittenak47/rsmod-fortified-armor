package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorSurface.Kind
import org.rsmod.game.type.obj.Wearpos

/**
 * Makes bands step back where the raised metal would cover a trim, a spike or a wing of the armor.
 * This compares pictures of the armor before and after.
 */
internal class HiddenDetails(private val surface: ArmorSurface) {
    private val shape = surface.shape
    private val model = surface.faces.model
    private val middle = (model.y.min() + model.y.max()) / 2.0

    private val before =
        TURNS.map { turn ->
            val armor =
                ClientPicture.Model(
                    points = surface.faces.points,
                    corners = surface.faces.corners,
                    priorities = model.priorities,
                    alphas = model.alphas,
                )
            ClientPicture.draw(armor, turn, middle)
        }

    /** How much it matters if a face is covered. */
    private val importance =
        IntArray(surface.faces.count) { face ->
            val isFoot = surface.wearpos == Wearpos.Feet
            when (surface.kinds[face]) {
                Kind.Plain -> 0
                Kind.Spike ->
                    when {
                        !isFoot -> 2
                        surface.faces.colours[face] == shape.mainColour -> 0
                        else -> 4
                    }
                // Scales are always cut where the metal is.
                else -> if (shape.scaleOn[face] == ArmorShape.NONE) 1 else 0
            }
        }

    /** The pixels of every metal face, and how much it covers there. */
    private class Covered(val pixels: IntArray, val cost: IntArray)

    private fun covered(armor: RaisedArmor): Covered {
        val picture =
            ClientPicture.Model(
                points =
                    armor.points.map { Vec(it.x.toDouble(), it.y.toDouble(), it.z.toDouble()) },
                corners = armor.faces.map { intArrayOf(it.a, it.b, it.c) },
                priorities = IntArray(armor.faces.size) { armor.faces[it].priority },
                alphas = IntArray(armor.faces.size) { armor.faces[it].alpha },
            )
        val covered = Covered(IntArray(armor.faces.size), IntArray(armor.faces.size))
        for ((turn, old) in TURNS.zip(before)) {
            val now = ClientPicture.draw(picture, turn, middle)
            for ((pixel, face) in now.withIndex()) {
                if (face == ClientPicture.NONE || !armor.faces[face].isMetal) continue
                covered.pixels[face]++
                if (old[pixel] != ClientPicture.NONE) covered.cost[face] += importance[old[pixel]]
            }
        }
        return covered
    }

    /**
     * Makes the [lines] smaller that cover something.
     *
     * @param factor how much is left of their width.
     * @return `false` if nothing had to change.
     */
    fun uncover(lines: BandLines, armor: RaisedArmor, factor: Double): Boolean {
        val bad = covering(lines, armor)
        if (bad.isEmpty()) return false

        val factors = HashMap<Corner, Double>()
        for (line in lines.lines) for (end in line.ends) factors[Corner(end)] = 1.0
        for (line in bad) {
            for (end in line.ends) {
                // The other side of the body has to stay the same.
                val twin = Corner(end).let { it.copy(x = -it.x) }
                factors[Corner(end)] = factor
                for (corner in factors.keys.filter(twin::isNextTo)) factors[corner] = factor
            }
        }
        repeat(ROUNDS_TO_FULL_WIDTH) {
            val old = HashMap(factors)
            for (line in lines.lines) {
                val (from, to) = line.ends.map(::Corner)
                factors[from] = minOf(factors.getValue(from), old.getValue(to) + 0.5)
                factors[to] = minOf(factors.getValue(to), old.getValue(from) + 0.5)
            }
        }
        for (line in lines.lines.filterNot { it.isFirm }) {
            val (from, to) = line.ends.map(::Corner)
            lines.wanted.from[line.index] *= factors.getValue(from)
            lines.wanted.to[line.index] *= factors.getValue(to)
        }
        return true
    }

    private fun covering(lines: BandLines, armor: RaisedArmor): List<BandLines.Line> {
        val covered = covered(armor)
        val pixels = IntArray(lines.lines.size)
        val cost = IntArray(lines.lines.size)
        for ((index, face) in armor.faces.withIndex()) {
            if (!face.isMetal || covered.pixels[index] == 0) continue
            val own = lines.bySheet[surface.sheetOf[face.source]] ?: continue
            val (a, b, c) = listOf(face.a, face.b, face.c).map(armor.points::get)
            val middle = Vec(mean(a.x, b.x, c.x), mean(a.y, b.y, c.y), mean(a.z, b.z, c.z))
            val line =
                own.minBy { line ->
                    val closest = line.closest(middle)
                    val from = lines.widths.from[line.index] * (1 - closest)
                    val to = lines.widths.to[line.index] * closest
                    (line.distance(middle, closest) - from - to).comparable()
                }
            pixels[line.index] += covered.pixels[index]
            cost[line.index] += covered.cost[index]
        }
        return lines.lines.filter {
            !it.isFirm && cost[it.index] > 5 && cost[it.index] > 0.25 * pixels[it.index]
        }
    }

    private fun mean(a: Int, b: Int, c: Int): Double = (a + b + c) / 3.0

    /** The end of a line, where the next one begins. */
    private data class Corner(val x: Int, val y: Int, val z: Int) {
        constructor(
            point: Vec
        ) : this(
            EdgeMath.nearest(point.x * STEPS),
            EdgeMath.nearest(point.y * STEPS),
            EdgeMath.nearest(point.z * STEPS),
        )

        fun isNextTo(other: Corner): Boolean =
            Math.abs(x - other.x) + Math.abs(y - other.y) + Math.abs(z - other.z) < 2.5 * STEPS
    }

    private companion object {
        val TURNS = List(8) { EdgeMath.Turn(it * 45.0) }
        const val STEPS = 8

        /** The width does not change at once, but over this many lines. */
        const val ROUNDS_TO_FULL_WIDTH = 2
    }
}
