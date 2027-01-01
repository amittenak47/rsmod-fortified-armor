package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.DISTANCE
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.TO_BACK
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.TO_FRONT
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Drawn
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Ray
import org.rsmod.api.type.updater.fortified.edges.EdgeBand.Companion.HAS_OWN_LIMIT
import org.rsmod.api.type.updater.fortified.edges.EdgeBand.Companion.NEVER
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.Wearpos

/**
 * Makes bands for places where armor can be plain and have no edges of its own: the shoulders, the
 * elbows, the knees, the shins, the spine, and the V on the back of rangers. The collar of a bib
 * and the lines on [ScaledChaps] are made here as well.
 *
 * New rings around the knees replace the bands that are there.
 */
internal class ExtraBands(private val design: ArmorDesign) {
    private val surface = design.surface
    private val bands = design.bands
    private val drawer = BandDrawer(surface)
    private val labels = surface.faces.model.labels

    fun create(): List<EdgeBand> =
        when (surface.wearpos) {
            Wearpos.Legs -> if (design.isScaled) ScaledChaps(design).create() else knees() + shins()
            Wearpos.Torso -> torso()
            else -> emptyList()
        }

    private fun knees(): List<EdgeBand> {
        if (SIDES.all(::hasKnee)) return emptyList()
        val pointed = if (isPlainLeg()) pointedKnees().draw() else emptyList()
        design.hasSpurs = pointed.isNotEmpty()
        var rings = pointed.ifEmpty { roundKnees().draw() }
        if (design.skirt != null) {
            // Bare knees below a skirt stay bare.
            val hem = surface.sheets.getValue(design.skirt.sheet).high.y
            rings = rings.filter { it.middle.y > hem }
        }
        if (rings.isNotEmpty()) {
            for (band in bands) if (band.zone == BandZone.Knee) band.plate = NEVER
        }
        return rings
    }

    /** The upper rim of a greave guards the knee as well. */
    private fun hasKnee(side: Int): Boolean =
        has(BandZone.Knee, side, plates = 1) ||
            bands.any {
                val isInFront = it.middle.z < -4
                val isLongRim = design.metalColoured.isNotEmpty() && it.length > 45
                it.part == BodyPart.Shin &&
                    it.side == side &&
                    it.middle.y < -44 &&
                    (isInFront || isLongRim) &&
                    it.outward.y < -0.5
            }

    /** If there is almost nothing but plain armor below the thighs. */
    private fun isPlainLeg(): Boolean {
        if (design.skirt != null) return false
        val leg =
            (0 until surface.faces.count).filter {
                surface.parts[it] == BodyPart.Knee || surface.parts[it] == BodyPart.Shin
            }
        val details = surface.faces.areaOf(leg.filterNot(surface::isPlain))
        return details < 0.03 * surface.faces.areaOf(leg)
    }

    /** A pointed edge below the kneecap, which stays bare. */
    private fun pointedKnees(): Ring =
        Ring(
            joints = KNEES,
            centre = 10.0,
            reach = 100.0,
            width = 3.1,
            plate = 1,
            zone = BandZone.Knee,
            on = AROUND_KNEES,
            heights = listOf(0, 5, -5, 9),
            count = 11,
            bow = 12.0,
            drop = 4.0,
        )

    private fun roundKnees(): Ring =
        Ring(
            joints = KNEES,
            centre = 10.0,
            reach = 95.0,
            width = 3.4,
            plate = if (design.skirt == null) 1 else 2,
            zone = BandZone.Knee,
            on = AROUND_KNEES,
            heights = listOf(0, 5, -5, 9),
        )

    /** A keel down both shins. Pointed knees have a short one that comes with the next plate. */
    private fun shins(): List<EdgeBand> {
        val isSpur = design.hasSpurs
        val pair =
            SIDES.zip(listOf(32, 38)).mapNotNull { (side, joint) ->
                val points =
                    surface.faces.points.filterIndexed { i, it ->
                        labels[i] == joint && it.y > -45 && it.y < -15
                    }
                if (points.size <= 3) return@mapNotNull null
                val middle = Box.around(points).middle
                val rays =
                    LINE.map { t ->
                        val down = -44 + (if (isSpur) 14 else 28) * t
                        val from = Vec(middle.x + side * 1.5, down, middle.z - DISTANCE)
                        val width = if (isSpur) 3.2 * (1 - 0.7 * t) else 2.7 * (1 - 0.35 * t)
                        Ray(from, TO_BACK, width)
                    }
                val sheets = design.sheetsOn(BodyPart.Shin, BodyPart.Knee)
                drawer.draw(rays, if (isSpur) 2 else 3, BandZone.Shin, sheets, side)
            }
        val shortest = if (isSpur) 10 else 18
        val isGood =
            pair.size == 2 &&
                pair.all { it.band.length >= shortest } &&
                pair.all { it.calmness > 0.8 }
        if (!isGood) return emptyList()
        for (drawn in pair) drawn.band.isLate = isSpur
        return pair(pair)
    }

    private fun torso(): List<EdgeBand> {
        val extra = ArrayList<EdgeBand>()
        if (design.hint == EdgeHint.Bib) extra += collarOfBib()
        val hasShoulders =
            bands.any { it.zone == BandZone.Arm && it.middle.y < -138 } ||
                SIDES.any { has(BandZone.Shoulder, it) }
        if (!hasShoulders) {
            extra += shoulders().draw()
            design.hasShoulderRings = extra.isNotEmpty()
        }
        if (SIDES.none { has(BandZone.Arm, it) }) extra += elbows().draw()
        return extra + back()
    }

    /** The pointed collar on the chest has an edge along its outline. */
    private fun collarOfBib(): EdgeBand {
        val rays =
            EdgeMath.steps(-15.0, 15.0, count = 13).map { x ->
                val down = -140.8 - maxOf(0.0, abs(x) - 0.5) * 1.08
                val width = 3 * (1 - 0.4 * StrictMath.pow(abs(x) / 15, 3.0))
                Ray(Vec(x, down, -DISTANCE), TO_BACK, width)
            }
        val band = drawer.draw(rays, 2, BandZone.Body, design.sheetsOn(BodyPart.Torso)).band
        band.cells =
            band.cells.map {
                EdgeBand.Cell(it.from, it.to, it.fromWidth, it.toWidth, WIDEST_BIB, WIDEST_BIB)
            }
        band.widest = HAS_OWN_LIMIT
        return band
    }

    private fun shoulders(): Ring =
        Ring(
            joints = listOf(setOf(21), setOf(25)),
            centre = 90.0,
            reach = 85.0,
            width = 3.6,
            plate = 1,
            zone = BandZone.Shoulder,
            on = listOf(BodyPart.Shoulder, BodyPart.Upper),
            heights = listOf(7, 10, 4),
        )

    private fun elbows(): Ring =
        Ring(
            joints = listOf(setOf(17), setOf(23)),
            centre = 110.0,
            reach = 120.0,
            width = 3.2,
            plate = 2,
            zone = BandZone.Arm,
            on = listOf(BodyPart.Elbow, BodyPart.Fore, BodyPart.Upper),
            heights = listOf(0, 4, -4),
        )

    private fun back(): List<EdgeBand> {
        val isCovered =
            bands.any {
                it.zone == BandZone.Body &&
                    it.middle.y > -156 &&
                    it.middle.y < -122 &&
                    it.middle.z > 2 &&
                    it.plate < NEVER
            }
        if (isCovered) return emptyList()
        val top =
            (-172 until -140).firstOrNull { y ->
                val hit = surface.shape.hit(Vec(0.0, y.toDouble(), DISTANCE), TO_FRONT)
                hit != null &&
                    surface.isPlain(hit.face) &&
                    surface.parts[hit.face] == BodyPart.Torso
            } ?: return emptyList()
        return if (design.style == ArmorStyle.Ranged) backOfRanger(top) else spine(top)
    }

    /** Two bands from the shoulders that meet above the waist. */
    private fun backOfRanger(top: Int): List<EdgeBand> {
        val sheets = design.sheetsOn(BodyPart.Torso, BodyPart.Shoulder, BodyPart.Belt)
        val pair =
            SIDES.map { side ->
                val rays =
                    LINE.map { t ->
                        val from = Vec(side * (17 - 14.5 * t), top + 1 + (-119 - top) * t, DISTANCE)
                        Ray(from, TO_FRONT, width = 3.1 * (1 - 0.55 * t))
                    }
                drawer.draw(rays, plate = 2, BandZone.Body, sheets, side)
            }
        return if (pair.all { it.band.length >= 32 }) pair(pair) else emptyList()
    }

    /** A keel from the collar to a point above the waist. */
    private fun spine(top: Int): List<EdgeBand> {
        val rays =
            LINE.map { t ->
                val from = Vec(0.0, top + (-122 - top) * t, DISTANCE)
                Ray(from, TO_FRONT, width = 3.4 * (1 - 0.8 * t))
            }
        val drawn = drawer.draw(rays, plate = 3, BandZone.Body, design.sheetsOn(BodyPart.Torso))
        val isGood = drawn.band.length >= 24 && drawn.calmness > 0.7
        return if (isGood) listOf(drawn.band) else emptyList()
    }

    private fun has(zone: BandZone, side: Int, plates: Int = 3): Boolean =
        bands.any { it.zone == zone && it.plate <= plates && it.side == side }

    private fun pair(pair: List<Drawn>): List<EdgeBand> = EdgeBand.pair(pair[0].band, pair[1].band)

    /**
     * The same band around both limbs, at the first of some heights where nothing is in its way.
     *
     * @property joints the joints in the middle of the ring, for the right and the left limb.
     * @property centre where the middle of the band is, in degrees from the front of the body.
     * @property reach how far it goes to both sides from there.
     * @property on the parts that can become metal for this.
     * @property count how many points it has.
     * @property bow how much lower its middle is than its ends. It runs out to a point there.
     * @property drop how much lower all of it is.
     */
    private inner class Ring(
        private val joints: List<Set<Int>>,
        private val centre: Double,
        private val reach: Double,
        private val width: Double,
        private val plate: Int,
        private val zone: BandZone,
        private val on: List<BodyPart>,
        private val heights: List<Int>,
        private val count: Int = LINE.size,
        private val bow: Double = 0.0,
        private val drop: Double = 0.0,
    ) {
        fun draw(): List<EdgeBand> {
            val sheets = design.sheetsOn(*on.toTypedArray())
            var best: List<Drawn> = emptyList()
            var mostVisible = 0.0
            for (height in heights) {
                val pair =
                    SIDES.zip(joints).map { (side, own) ->
                        draw(side, own, height, sheets) ?: return emptyList()
                    }
                val isBehindSkirt = zone == BandZone.Knee && pair.any { it.onLongSkirt > 1 }
                val isBroken = bow != 0.0 && pair.any { it.calmness < 0.99 }
                if (isBehindSkirt || isBroken) continue
                val visible = pair.minOf { it.band.length * it.band.visible }
                if (best.isEmpty() || visible > 1.25 * mostVisible) {
                    best = pair
                    mostVisible = visible
                }
            }
            return if (best.isNotEmpty() && mostVisible >= 14) pair(best) else emptyList()
        }

        private fun draw(side: Int, own: Set<Int>, height: Int, sheets: List<Int>): Drawn? {
            val points =
                surface.faces.points.filterIndexed { i, it -> labels[i] in own && it.x * side > 0 }
            if (points.size < 3) return null
            val down = EdgeMath.sum(DoubleArray(points.size) { points[it].y }) / points.size
            val middle = Box.around(points).middle.copy(y = down + height)
            val rays =
                (0 until count).map { k ->
                    val t = 2.0 * k / (count - 1) - 1
                    val outward = EdgeMath.Turn(centre + t * reach).direction(side)
                    val share =
                        if (bow == 0.0) 1 - StrictMath.pow(abs(t), 2.5) else 1 - 0.55 * t * t
                    val lower = drop + bow * (0.5 - StrictMath.pow(abs(t), 1.3))
                    val from = middle + outward * DISTANCE + Vec(0.0, lower, 0.0)
                    Ray(from, -outward, width * share)
                }
            return drawer.draw(rays, plate, zone, sheets, side)
        }
    }

    private companion object {
        /** The right side of the body first. */
        val SIDES = listOf(-1, 1)

        /** From the start to the end of a line. */
        val LINE = EdgeMath.steps(0.0, 1.0, count = 9)

        val KNEES = listOf(setOf(31, 33), setOf(36, 37))
        val AROUND_KNEES = listOf(BodyPart.Knee, BodyPart.Thigh, BodyPart.Shin)

        const val WIDEST_BIB = 2.2
    }
}
