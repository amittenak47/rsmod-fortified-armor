package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Reading
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Scales
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.Wearpos

/**
 * Fortifies armor by cutting metal out of it, along the edges and seams that it already has.
 *
 * Every part of the armor keeps its own colour in the middle. Along its edge a band of the armor
 * itself is raised and becomes solid metal. Trims, spikes, emblems, skin and cloth stay as they
 * are. Nothing is laid on top, so the result replaces the worn model.
 *
 * Several threads can use this at once.
 *
 * @param armor all worn models as one, at the height where the client draws them.
 * @param addedPoints is called once for each result.
 */
internal class ReinforcedEdges(
    armor: WornModel,
    private val wearpos: Wearpos,
    private val style: ArmorStyle,
    private val hint: EdgeHint?,
    private val addedPoints: () -> AddedPoints = { AddedPoints.Anywhere },
) {
    /** @property share how much of the visible armor is metal, if that is known. */
    class Result(val armor: RaisedArmor, val share: Double?)

    private class Dressed(val create: () -> RaisedArmor, val share: Double)

    private val faces = ArmorFaces(armor)
    private val shapes = Reading.entries.associateWith { lazy { shape(it) } }

    /** If the metal always is at the same place. See [MetalOutline]. */
    private val hasOutline =
        hint == EdgeHint.Halo || hint == EdgeHint.Pleats || wearpos == Wearpos.LeftHand

    private fun shape(reading: Reading): ArmorShape {
        val scales =
            when {
                reading.ignoresColours -> Scales.None
                hint == EdgeHint.Bib -> Scales.Certain
                style == ArmorStyle.Ranged -> Scales.Possible
                else -> Scales.None
            }
        return ArmorShape(faces, wearpos, reading, scales)
    }

    private fun shapeFor(reading: Reading): ArmorShape = shapes.getValue(reading).value

    /** Returns `null` if the armor has no place for metal. */
    fun create(plates: Int): Result? {
        if (hasOutline) return outline(plates)?.let { Result(it, share = null) }

        val strict = dress(Reading.Strict, plates)
        // There is too little plain armor. Then large areas in a strong colour get metal as well.
        val isEnough = strict != null && strict.share >= EdgeSettings.lowestShare(plates)
        val best = if (isEnough) strict else better(strict, dress(Reading.LargeAreas, plates))
        val final = if (isScarce(best, plates)) better(best, dressShape(plates)) else best
        return final?.let { Result(it.create(), it.share) }
    }

    private fun outline(plates: Int): RaisedArmor? {
        val shape = shapeFor(Reading.OneMaterial)
        val outline =
            when {
                hint == EdgeHint.Halo -> MetalOutline.halo(shape, plates)
                hint == EdgeHint.Pleats -> MetalOutline.hem(shape, plates)
                else -> MetalOutline.rim(shape, plates) ?: return null
            }
        val surface = outline.surface(shape)
        val cut = MetalCutter.cut(surface, outline.field)
        val (bend, tilt) = EdgeSettings.PRECISION.first()
        val simple =
            if (!outline.isPlain) cut
            else PointRemover.remove(surface, RimSmoother.smooth(surface, cut), bend, tilt)
        return MetalRaiser.raise(surface, simple, outline.form, addedPoints())
    }

    private fun better(first: Dressed?, second: Dressed?): Dressed? =
        if (second != null && second.share > (first?.share ?: 0.0)) second else first

    /**
     * Returns if there is next to no metal. All three numbers of plates are always made in the same
     * way, so this is only true if it is the same with the last one.
     */
    private fun isScarce(best: Dressed?, plates: Int): Boolean {
        fun isScarce(dressed: Dressed?) = (dressed?.share ?: 0.0) < EdgeSettings.SCARCE_SHARE
        if (!isScarce(best)) return false
        return plates == EdgeSettings.MOST_PLATES ||
            listOf(Reading.Strict, Reading.LargeAreas).all {
                isScarce(dress(it, EdgeSettings.MOST_PLATES))
            }
    }

    /** Only the shape of the armor counts here, and not its colours. */
    private fun dressShape(plates: Int): Dressed? {
        val withoutTrims = dress(Reading.WithoutTrims, EdgeSettings.MOST_PLATES)
        val isEnough = (withoutTrims?.share ?: 0.0) >= EdgeSettings.SCARCE_SHARE
        return dress(if (isEnough) Reading.WithoutTrims else Reading.OneMaterial, plates)
    }

    private fun dress(reading: Reading, plates: Int): Dressed? {
        val design = ArmorDesign(shapeFor(reading), style, hint)
        design.bands += BandChooser.choose(design, BandFinder.find(design))
        if (wearpos == Wearpos.Hat) HelmetBands(design).add()
        design.bands += ExtraBands(design).create()
        if (style != ArmorStyle.Ranged) ChestBands(design).addToSleeveless()
        design.skirt?.let { SkirtBands(design, it).add() }
        ChestBands(design).addToBare()
        FamousPieces(design).add()

        val lines = BandLines(design)
        if (lines.lines.isEmpty()) return null
        design.joinUndersides()
        design.separateScales()
        return cut(design, lines, plates)
    }

    private fun cut(design: ArmorDesign, lines: BandLines, plates: Int): Dressed {
        val surface = design.surface
        val form = MetalForm.of(wearpos, design.heights, design.priorities)
        val field = BandField(surface, lines)
        val widths = BandWidths(design, lines)
        val details by lazy { HiddenDetails(surface) }
        val factors = ArrayDeque(FACTORS)
        while (true) {
            val share = widths.solve(plates)
            val cut = simplify(surface, cut(design, field), form)
            // The places of points only change at the end, so that they do not change the design.
            val armor = MetalRaiser.raise(surface, cut, form, AddedPoints.Anywhere)
            val isTooLarge = armor.faces.size - faces.count > EdgeSettings.MOST_FACES_WITH_ROUGH_RIM
            if (isTooLarge && widths.leaveOutSmallest(plates)) continue
            val factor = factors.removeFirstOrNull()
            // There is nothing but the eyes below a ridge over them.
            val isFinal =
                factor == null || hint == EdgeHint.Brow || !details.uncover(lines, armor, factor)
            if (isFinal) {
                return Dressed({ MetalRaiser.raise(surface, cut, form, addedPoints()) }, share)
            }
            lines.widths = lines.ends { _, _ -> 0.0 }
        }
    }

    /** Loose scales that are on the metal are left out. */
    private fun cut(design: ArmorDesign, field: MetalField): CutArmor {
        val cut = MetalCutter.cut(design.surface, field)
        if (!design.isScaled) return cut
        val kept = cut.faces.filterNot { it.isMetal && design.isLooseScale(it.source) }
        return CutArmor(cut.points, cut.labels, kept)
    }

    /** Returns the armor with as many points as it can have. */
    private fun simplify(surface: ArmorSurface, cut: CutArmor, form: MetalForm): CutArmor {
        val smooth = RimSmoother.smooth(surface, cut)
        var simple = smooth
        for ((bend, tilt) in EdgeSettings.PRECISION) {
            simple = PointRemover.remove(surface, smooth, bend, tilt)
            val armor = MetalRaiser.raise(surface, simple, form, AddedPoints.Anywhere)
            if (armor.faces.size - faces.count <= EdgeSettings.MOST_FACES) break
        }
        return simple
    }

    private companion object {
        /**
         * How much bands shrink where they cover something. After that they are used as they are.
         */
        val FACTORS = listOf(0.6, 0.0)
    }
}
