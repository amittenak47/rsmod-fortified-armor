package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.edges.EdgeBand.Companion.NEVER
import org.rsmod.game.type.obj.Wearpos

/**
 * Finds out how wide the bands have to be, so that there is about the same share of metal on all
 * armor, no matter how many edges it has.
 */
internal class BandWidths(private val design: ArmorDesign, private val lines: BandLines) {
    private val surface = design.surface
    private val bands = design.bands

    /** A point on the armor, with its place next to every line on the same sheet. */
    private class Point(val weight: Double, val distances: DoubleArray, val closest: DoubleArray)

    private class SheetPoints(val lines: List<BandLines.Line>, val points: List<Point>)

    private val total = total()
    private val sheets = measure()

    /** Skin does not count if there is more of it than of armor. */
    private fun total(): Double {
        val samples = surface.shape.samples
        if (!design.isBare) return EdgeMath.sum(samples.weights)
        val onArmor = samples.faces.indices.filterNot { surface.faces.isSkin(samples.faces[it]) }
        return EdgeMath.sum(DoubleArray(onArmor.size) { samples.weights[onArmor[it]] })
    }

    private fun measure(): List<SheetPoints> {
        val samples = surface.shape.samples
        val bySheet = samples.faces.indices.groupBy { surface.sheetOf[samples.faces[it]] }
        return lines.bySheet.map { (sheet, own) ->
            val points =
                bySheet[sheet].orEmpty().map { sample ->
                    val point = samples.points[sample]
                    val closest = DoubleArray(own.size) { own[it].closest(point) }
                    val distances = DoubleArray(own.size) { own[it].distance(point, closest[it]) }
                    Point(samples.weights[sample], distances, closest)
                }
            SheetPoints(own, points)
        }
    }

    /** Returns how much of the visible armor is metal. */
    private fun share(widths: BandLines.Ends): Double {
        var metal = 0.0
        for (sheet in sheets) {
            val covered =
                sheet.points.filter { point ->
                    sheet.lines.indices.any {
                        val line = sheet.lines[it]
                        BandLines.depth(line, point.distances[it], point.closest[it], widths) < 0
                    }
                }
            metal += EdgeMath.sum(DoubleArray(covered.size) { covered[it].weight })
        }
        return metal / total.coerceAtLeast(TINY)
    }

    private fun goal(plates: Int): Double = EdgeSettings.share(plates, surface.wearpos)

    /** Sets the widths for this number of [plates], and returns the share of metal. */
    fun solve(plates: Int): Double {
        val hasFewEdges = hasFewEdges()
        for (plate in 1..plates) lines.widths = addPlate(plate, hasFewEdges)
        return share(lines.widths)
    }

    private fun hasFewEdges(): Boolean {
        if (design.isScaledChaps) return true
        if (design.hasSpurs || design.isFamous) return false
        val widest =
            lines.ends { line, isStart ->
                val isUsed = line.band.plate < NEVER
                val width = lines.wanted.at(line, isStart) * 2
                if (isUsed) minOf(width, lines.limits.at(line, isStart)) else 0.0
            }
        return share(widest) < 0.5 * goal(EdgeSettings.MOST_PLATES)
    }

    private fun BandLines.Ends.at(line: BandLines.Line, isStart: Boolean): Double =
        (if (isStart) from else to)[line.index]

    private fun addPlate(plate: Int, hasFewEdges: Boolean): BandLines.Ends {
        val before = lines.widths
        fun scaled(scale: Double) =
            lines.ends { line, isStart ->
                val isOn = line.band.plate <= plate
                val growth = EdgeSettings.GROWTH[(plate - line.band.plate).coerceIn(0, 2)]
                val width = lines.wanted.at(line, isStart) * growth * scale
                val own = if (isOn) minOf(width, lines.limits.at(line, isStart)) else 0.0
                maxOf(before.at(line, isStart), own)
            }

        // With only two or three edges in all, the plates differ by their width.
        val fixedWidth = EdgeSettings.WIDTH_WITH_FEW_EDGES[plate - 1]
        val limits =
            when {
                hasFewEdges -> fixedWidth - 0.01..fixedWidth
                design.isFamous -> EdgeSettings.WIDTH_LIMITS_IF_FAMOUS
                else -> EdgeSettings.WIDTH_LIMITS
            }
        var low = limits.start
        var high = limits.endInclusive
        val goal = goal(plate)
        val enough = EdgeSettings.ENOUGH[plate - 1] * goal
        while (canTakeBands(plate)) {
            val share = share(scaled(high))
            if (share >= enough || !takeNextBand(plate, share / goal)) break
        }
        val isLarge = surface.wearpos == Wearpos.Torso || surface.wearpos == Wearpos.Legs
        val canBeWider = isLarge && !hasFewEdges && !design.isFamous
        if (canBeWider && share(scaled(high)) < enough)
            high = EdgeSettings.WIDEST_IF_SCARCE[plate - 1]
        var widths = before
        repeat(HALVINGS) {
            val middle = (low + high) / 2
            widths = scaled(middle)
            if (share(widths) < goal) low = middle else high = middle
        }
        return widths
    }

    /** On a scaled body the plates are only filled up if there is nothing else for one of them. */
    private fun canTakeBands(plate: Int): Boolean {
        if (design.isFamous) return false
        if (!design.isScaled) return true
        return surface.wearpos == Wearpos.Torso && lines.lines.none { it.band.plate == plate }
    }

    /**
     * Armor with too few edges for this [plate] gets a band of the next one now. But every plate
     * has to add something, so some are kept for later if there already is some metal.
     *
     * @param share how much metal there is, as a part of what there should be.
     */
    private fun takeNextBand(plate: Int, share: Double): Boolean {
        val later = bands.filter { it.plate > plate && it.plate < NEVER && !it.isFirm }
        if (later.isEmpty()) return false
        val pairs = later.map { setOfNotNull(it, it.twin) }.distinct().size
        val isLastPlate = plate == EdgeSettings.MOST_PLATES
        val hasSome = share > 0.4
        if (hasSome && !isLastPlate && pairs <= EdgeSettings.MOST_PLATES - plate) return false
        if (hasSome && later.all { it.plate > plate + 1 }) return false
        // Here it is better to have few bands than one that belongs to the next plate.
        val isCalm = design.metalColoured.isNotEmpty() || design.hasShoulderRings
        if (isCalm && share > 0.25) return false
        val order =
            compareBy<EdgeBand>(
                { it.isLate },
                { it.plate },
                { it.zone.rank },
                { (-it.score).comparable() },
            )
        val next = later.minWith(order)
        if (next.isLate) return false
        next.plate = plate
        next.twin?.plate = plate
        return true
    }

    /** Returns `false` if there is no band that can be left out. */
    fun leaveOutSmallest(plates: Int): Boolean {
        val last = bands.filter { it.plate == plates && !it.isFirm }
        val pairs = last.map { setOfNotNull(it, it.twin) }.distinct().size
        if (plates == 1 || pairs < 2) return false
        val smallest = last.minWith(compareBy({ Math.rint(it.score * 1e6) }, { it.middle.x }))
        smallest.plate = NEVER
        smallest.twin?.plate = NEVER
        lines.widths = lines.ends { _, _ -> 0.0 }
        return true
    }

    private companion object {
        /** How often the range of possible widths is divided in half. */
        const val HALVINGS = 8
    }
}
