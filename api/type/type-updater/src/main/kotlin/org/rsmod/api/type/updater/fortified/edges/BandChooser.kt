package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import kotlin.math.max
import org.rsmod.api.type.updater.fortified.edges.EdgeBand.Companion.NEVER
import org.rsmod.game.type.obj.Wearpos

/**
 * Chooses a few bold bands from all that are possible: only ones that are wide enough to look
 * solid, and only the largest of those that are close to each other. Whatever is chosen on one side
 * of the body is chosen on the other one as well, if the armor is the same there.
 */
internal class BandChooser
private constructor(private val design: ArmorDesign, private val all: List<EdgeBand>) {
    private val surface = design.surface
    private val isLegs = surface.wearpos == Wearpos.Legs

    private fun choose(): List<EdgeBand> {
        val solid = all.filter { it.sheet !in design.metalColoured && isSolid(it) }
        for (band in solid) band.score = band.width * band.length * band.visible
        findTwins(solid)
        for (band in solid) band.zone = zone(band)
        val matching = keepMatching(solid)
        val long = matching.filter(::isInGoodPlace).filter(::isLongEnough)
        val candidates = long.filter { it.zone != BandZone.Hip || isNextToSkirt(it) }
        preferLowShoulders(candidates)
        // Rings around the calf look like bandages.
        val chosen =
            keepLargest(
                candidates.filter { !isLegs || it.part != BodyPart.Shin || it.middle.z < 2.5 }
            )
        val dressed = orderPlates(chosen).filter { it.plate < NEVER }
        for (band in dressed) band.twin = band.twin?.takeIf { it in dressed }
        return dressed
    }

    private fun isSolid(band: EdgeBand): Boolean {
        val isShoulder = band.part == BodyPart.Shoulder
        val isHip = band.part == BodyPart.Hip || band.part == BodyPart.Thigh
        val narrowest =
            EdgeSettings.NARROWEST - if (isShoulder && band.outward.y > 0.75) 0.4 else 0.0
        return band.width >= narrowest &&
            (!isShoulder || band.outward.y > 0.5) &&
            (!isHip || band.outward.y > if (band.isOverCloth) 0.4 else 0.6) &&
            band.length >= max(8.0, 1.5 * band.width) &&
            band.visible > 0.35
    }

    private fun findTwins(bands: List<EdgeBand>) {
        for (band in bands) {
            fun distance(other: EdgeBand) = (other.middle.mirrored() - band.middle).length()
            band.twin =
                bands
                    .filter {
                        it !== band &&
                            abs(band.middle.x) > 3 &&
                            distance(it) < 5 &&
                            abs(it.length - band.length) < 0.35 * max(band.length, it.length)
                    }
                    .minByOrNull(::distance)
        }
        for (band in bands) if (band.twin?.twin !== band) band.twin = null
        for (band in bands) {
            val twin = band.twin ?: continue
            if (band.side >= 0) continue
            twin.part = band.part
            band.plate = minOf(band.plate, twin.plate)
            twin.plate = band.plate
            band.score = 0.75 * (band.score + twin.score)
            twin.score = band.score
        }
    }

    private fun zone(band: EdgeBand): BandZone {
        val isLowestTasset = abs(band.middle.x) > 14 && band.middle.y < -58
        // A short sleeve guards the shoulder.
        val isSleeve = design.isScaled && band.outward.y > 0.5
        return when (val part = checkNotNull(band.part)) {
            BodyPart.Knee -> if (isLowestTasset) BandZone.Hip else BandZone.Knee
            BodyPart.Upper -> if (isSleeve) BandZone.Shoulder else BandZone.Arm
            else -> BandZone.of(part)
        }
    }

    /**
     * On the trunk only edges that are on both sides are kept, as all others belong to some single
     * detail. On the legs a band has to be on both sides if the edge is. A tasset that is only on
     * one side is fine.
     */
    private fun keepMatching(bands: List<EdgeBand>): List<EdgeBand> {
        val kept =
            bands.filter { band ->
                val isOnOtherSide =
                    when {
                        band.twin != null -> false
                        isLegs -> abs(band.middle.x) >= 4 && isMirrored(band, bands)
                        // The other arm can have an edge that was too narrow for a band.
                        design.metalColoured.isNotEmpty() && band.zone == BandZone.Arm ->
                            surface.wearpos == Wearpos.Torso && isMirrored(band, all)
                        else -> false
                    }
                !isOnOtherSide
            }
        for (band in kept) {
            if (band.zone != BandZone.Body || band.twin != null) continue
            val distances = distancesToTwin(band, bands)
            band.cells = band.cells.filterIndexed { i, _ -> distances[i] < 4 }
            band.length = band.cells.fold(0.0) { sum, cell -> sum + cell.length }
        }
        return kept
    }

    /** Returns if at least half of a band is next to others on the other side of the body. */
    private fun isMirrored(band: EdgeBand, others: List<EdgeBand>): Boolean =
        distancesToTwin(band, others).run { count { it < 5 } / size.toDouble() } >= 0.5

    private fun distancesToTwin(band: EdgeBand, others: List<EdgeBand>): List<Double> {
        val places = others.flatMap { other -> other.cells.map { it.middle } }
        return band.cells.map { cell -> places.minOf { (cell.middle.mirrored() - it).length() } }
    }

    /** The collar has to go around the neck in one piece. */
    private fun isInGoodPlace(band: EdgeBand): Boolean {
        val (x, y, z) = band.middle
        return band.zone != BandZone.Body || !(y < -150 && z < 0 && abs(x) > 4)
    }

    private fun isLongEnough(band: EdgeBand): Boolean {
        val (x, y, z) = band.middle
        val isBody = band.zone == BandZone.Body
        val shortest =
            when {
                isBody && y > -150 && y < -121 && z < 0 && abs(x) < 3 -> 60.0
                // The V on the back.
                isBody && z > 2 && y < -121 && abs(x) > 3 -> 25.0
                else -> band.zone.shortest
            }
        return band.length >= max(shortest, 1.5 * band.width)
    }

    /** There is no belt across the seat. */
    private fun isNextToSkirt(band: EdgeBand): Boolean =
        abs(band.middle.x) > 4 ||
            surface.sheets.values.any { it.isSkirt } ||
            band.isOverCloth ||
            design.skirt != null

    private fun preferLowShoulders(bands: List<EdgeBand>) {
        for (side in SIDES) {
            val shoulders = bands.filter { it.zone == BandZone.Shoulder && it.side == side }
            val lowest = shoulders.maxOfOrNull { lowness(it, side) } ?: continue
            for (band in shoulders) {
                band.score *= StrictMath.exp(-(lowest - lowness(band, side)) / 12)
            }
        }
    }

    private fun lowness(band: EdgeBand, side: Int): Double =
        0.8 * band.middle.y + 0.5 * band.middle.x * side

    private fun keepLargest(bands: List<EdgeBand>): List<EdgeBand> {
        val chosen = ArrayList<EdgeBand>()
        val order = compareBy<EdgeBand>({ (-it.score).comparable() }, { it.middle.x.comparable() })
        for (band in bands.sortedWith(order)) {
            if (band in chosen || chosen.any { isTooClose(band, it) }) continue
            chosen += band
            band.twin?.takeIf { it !in chosen }?.let(chosen::add)
        }
        return chosen
    }

    private fun isTooClose(band: EdgeBand, other: EdgeBand): Boolean {
        if (other.zone != band.zone) return false
        val isLongHem = band.zone == BandZone.Hip && max(band.length, other.length) > 90
        val apart = if (isLongHem) 32.0 else band.zone.apart
        val isSameSheet = other.sheet == band.sheet
        val isNear = (other.middle - band.middle).length() < apart
        if (isNear && ((other.outward dot band.outward) > 0.2 || !isSameSheet)) return true
        // A pauldron has one lower edge.
        return band.zone == BandZone.Shoulder &&
            isSameSheet &&
            abs(other.middle.y - band.middle.y) >= 7
    }

    /** The largest band of a joint comes first, and the others with the last plates. */
    private fun orderPlates(chosen: List<EdgeBand>): List<EdgeBand> {
        fun isShoulder(band: EdgeBand) = band.zone == BandZone.Shoulder
        // Two pauldrons that match have the same bands.
        val isMatching = chosen.any { isShoulder(it) && it.twin != null }
        val bands = chosen.filter { !isMatching || !isShoulder(it) || it.twin != null }
        for (zone in listOf(BandZone.Shoulder, BandZone.Arm, BandZone.Knee)) {
            for (side in SIDES) {
                val joint = bands.filter { it.zone == zone && it.side == side }
                if (zone == BandZone.Knee) orderKnee(joint) else orderJoint(joint, zone)
            }
        }
        return bands
    }

    private fun orderKnee(bands: List<EdgeBand>) {
        val first = bands.firstOrNull() ?: return
        for (band in bands.drop(1)) {
            val isSameEdge = band.sheet == first.sheet && (band.outward dot first.outward) > 0.8
            band.plate =
                when {
                    isSameEdge -> first.plate
                    abs(band.middle.y - first.middle.y) > 9 -> 3
                    else -> NEVER
                }
        }
    }

    private fun orderJoint(bands: List<EdgeBand>, zone: BandZone) {
        val isArmOfHide =
            zone == BandZone.Arm && (design.isScaled || design.hint == EdgeHint.Vambraces)
        val later =
            ArrayDeque(
                when {
                    zone == BandZone.Shoulder && bands.size > 2 -> listOf(2, 3)
                    isArmOfHide -> listOf(2)
                    else -> listOf(3)
                }
            )
        for ((index, band) in bands.withIndex()) {
            if (index == 0) continue
            // The front and the back of a band count as one.
            val otherHalf =
                bands.take(index).firstOrNull {
                    abs(band.middle.y - it.middle.y) < 7 &&
                        it.middle.z * band.middle.z < 0 &&
                        it.plate < NEVER
                }
            band.plate = otherHalf?.plate ?: later.removeFirstOrNull() ?: NEVER
        }
    }

    companion object {
        private val SIDES = listOf(-1, 1)

        /** Returns the best ones of [all] bands. */
        fun choose(design: ArmorDesign, all: List<EdgeBand>): List<EdgeBand> =
            BandChooser(design, all).choose()
    }
}
