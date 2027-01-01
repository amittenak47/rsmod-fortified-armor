package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec

/** The cells of all bands on one piece, with how wide they really are. See [BandWidths]. */
internal class BandLines(design: ArmorDesign) {
    /**
     * @property index the place of this line in all lists of numbers for lines.
     * @property isFirm if it never steps back from something that it covers.
     */
    class Line(
        val index: Int,
        val band: EdgeBand,
        val from: Vec,
        val to: Vec,
        val isFirm: Boolean,
    ) {
        private val along = to - from
        private val squaredLength = (along dot along).coerceAtLeast(TINY)

        val ends: List<Vec>
            get() = listOf(from, to)

        /** Returns the closest place on this line, from `0.0` at its start to `1.0`. */
        fun closest(point: Vec): Double =
            (((point - from) dot along) / squaredLength).coerceIn(0.0, 1.0)

        fun distance(point: Vec, closest: Double): Double =
            (point - from - along * closest).length()
    }

    /** One number for the start of each line, and one for its end. */
    class Ends(val from: DoubleArray, val to: DoubleArray)

    val lines: List<Line> =
        design.bands
            .flatMap { band -> band.cells.map { band to it } }
            .mapIndexed { index, (band, cell) ->
                Line(index, band, cell.from, cell.to, isFirm = isFirm(band, design))
            }

    /** The lines on each sheet of the armor. */
    val bySheet: Map<Int, List<Line>> =
        LinkedHashMap<Int, MutableList<Line>>().also { map ->
            for (line in lines) {
                for (sheet in line.band.sheets) map.getOrPut(sheet, ::ArrayList) += line
            }
        }

    /** The widths that the rules want. */
    val wanted: Ends

    /** The widths that still fit on the armor. */
    val limits: Ends

    var widths: Ends = ends { _, _ -> 0.0 }

    init {
        val cells = design.bands.flatMap { it.cells }
        val widest = design.bands.flatMap { band -> band.cells.map { widest(band, design) } }
        wanted = ends { line, isStart ->
            cells[line.index].run { if (isStart) fromWidth else toWidth }
        }
        limits = ends { line, isStart ->
            val limit = cells[line.index].run { if (isStart) fromLimit else toLimit }
            val width = cells[line.index].run { if (isStart) fromWidth else toWidth }
            minOf(limit, widest[line.index] * width + 0.5)
        }
    }

    private fun isFirm(band: EdgeBand, design: ArmorDesign): Boolean =
        band.isFirm || band.widest != null || isHemOfSkirt(band, design)

    private fun isHemOfSkirt(band: EdgeBand, design: ArmorDesign): Boolean =
        design.skirt != null && band.sheet == design.skirt.sheet

    /** Returns how much wider a band can get if there is not enough metal. */
    private fun widest(band: EdgeBand, design: ArmorDesign): Double {
        val isFrontOfWaist = band.isFirm && !band.isMade && band.middle.z < -5
        val isOnHide =
            design.isScaled && (band.zone == BandZone.Body || band.zone == BandZone.Shoulder)
        val isOnBack =
            band.zone == BandZone.Body && band.middle.y < -121 && design.hint != EdgeHint.Mantle
        return band.widest
            ?: when {
                isHemOfSkirt(band, design) || isFrontOfWaist || isOnHide -> 1.15
                // A V or a keel stays a line, no matter how much metal there should be.
                band.isMade || band.zone == BandZone.Knee || isOnBack -> 1.3
                else -> 1.6
            }
    }

    fun ends(number: (line: Line, isStart: Boolean) -> Double): Ends =
        Ends(
            from = DoubleArray(lines.size) { number(lines[it], true) },
            to = DoubleArray(lines.size) { number(lines[it], false) },
        )

    companion object {
        /** Returns a number below zero for points that are on the band of a line. */
        fun depth(
            line: Line,
            distance: Double,
            closest: Double,
            widths: Ends,
            margin: Double = 0.0,
        ): Double {
            val width = widths.from[line.index] * (1 - closest) + widths.to[line.index] * closest
            return if (width > EdgeSettings.NO_WIDTH) distance - width - margin else distance + 0.5
        }
    }
}

/** Says where the metal of all bands goes. */
internal class BandField(private val surface: ArmorSurface, private val lines: BandLines) :
    MetalField {
    override fun at(face: Int, points: List<Vec>): DoubleArray {
        val sheet = surface.sheetOf[face]
        val own = lines.bySheet[ArmorDesign.sheetBelow(sheet)].orEmpty()
        // More of a scale is cut away, so that it is not on the metal.
        val margin = if (ArmorDesign.isScaleSheet(sheet)) AROUND_SCALES else 0.0
        return DoubleArray(points.size) { i ->
            own.minOfOrNull { line -> depth(line, points[i], margin) } ?: NO_LINE
        }
    }

    private fun depth(line: BandLines.Line, point: Vec, margin: Double): Double {
        val closest = line.closest(point)
        val distance = line.distance(point, closest)
        val depth = BandLines.depth(line, distance, closest, lines.widths, margin)
        if (!line.band.isNeverBelow) return depth
        return maxOf(depth, point.y - line.from.y - closest * (line.to.y - line.from.y))
    }

    private companion object {
        const val NO_LINE = 99.0
        const val AROUND_SCALES = 1.3
    }
}
