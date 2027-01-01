package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.DISTANCE
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.TO_BACK
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Ray
import org.rsmod.game.type.obj.Wearpos

/** Makes bands for a torso that has large areas of bare skin. */
internal class ChestBands(private val design: ArmorDesign) {
    private val faces = design.surface.faces
    private val parts = design.surface.parts

    /**
     * Without pauldrons one looks at the chest first, so its lower edge and its collar get a band.
     */
    fun addToSleeveless() {
        val bareArms =
            (0 until faces.count).filter {
                faces.isSkin(it) && (parts[it] == BodyPart.Shoulder || parts[it] == BodyPart.Upper)
            }
        val isSleeveless =
            design.surface.wearpos == Wearpos.Torso &&
                !design.isBare &&
                faces.areaOf(bareArms) >= 0.1 * faces.areaOf((0 until faces.count).toList()) &&
                design.bands.none { it.zone == BandZone.Shoulder }
        if (!isSleeveless) return
        addWaist()
        collar()?.let(design.bands::add)
    }

    /** The lower edge of the chest. The underside below it becomes metal as well. */
    private fun addWaist() {
        val surface = design.surface
        val edges = HashMap<Int, MutableList<EdgeBand.Cell>>()
        val undersides = sortedSetOf<Int>()
        for (face in 0 until faces.count) {
            val isOnFront =
                surface.isPlain(face) &&
                    faces.normals[face].z < -0.2 &&
                    (parts[face] == BodyPart.Torso || parts[face] == BodyPart.Belt) &&
                    !surface.shape.isUnderside(face) &&
                    faces.middles[face].y <= -105
            if (!isOnFront) continue
            for ((i, other) in surface.neighbours[face].withIndex()) {
                if (other == NONE || !surface.shape.isUnderside(other)) continue
                if (surface.sheetOf[other] != surface.sheetOf[face]) continue
                undersides += other
                val corners = faces.placesOf[face].map(faces.places::get)
                edges.getOrPut(surface.sheetOf[face], ::ArrayList) +=
                    EdgeBand.Cell(corners[i], corners[(i + 1) % 3], WAIST_WIDTH, WAIST_WIDTH)
            }
        }
        if (undersides.isNotEmpty()) {
            design.addStrip(undersides.toList(), plate = 2, BandZone.Body, height = 0.0)
        }
        for ((sheet, cells) in edges.toSortedMap()) addWaist(sheet, cells)
    }

    private fun addWaist(sheet: Int, cells: List<EdgeBand.Cell>) {
        val band =
            EdgeBand(
                plate = 2,
                zone = BandZone.Body,
                sheets = listOf(sheet),
                cells = cells,
                middle = cells.map { it.middle }.sum() / cells.size.toDouble(),
                width = WAIST_WIDTH,
                isFirm = true,
            )
        if (band.length < SHORTEST) return
        band.score = band.width * band.length
        design.bands += band
        // The waist goes around the body in one piece.
        for (other in design.bands) {
            val isSameEdge =
                other.zone == BandZone.Body &&
                    other.sheet == sheet &&
                    abs(other.middle.y - band.middle.y) < 6
            if (!isSameEdge) continue
            other.plate = 2
            other.isFirm = true
        }
    }

    /** The upper edge of the chest, with the V that it has there. */
    private fun collar(): EdgeBand? {
        val surface = design.surface
        val rays =
            EdgeMath.steps(-15.0, 15.0, count = 16).mapNotNull { x ->
                val top =
                    HEIGHTS.firstOrNull { y ->
                        val hit = surface.shape.hit(Vec(x, y, -DISTANCE), TO_BACK)
                        hit != null &&
                            surface.isPlain(hit.face) &&
                            parts[hit.face] == BodyPart.Torso &&
                            surface.sheets[surface.sheetOf[hit.face]].let {
                                it != null && it.area > 150
                            }
                    } ?: return@mapNotNull null
                val width = 3.9 * (1 - 0.5 * StrictMath.pow(abs(x / 15), 4.0))
                Ray(Vec(x, top + 1.2, -DISTANCE), TO_BACK, width)
            }
        if (rays.size <= 12) return null
        val sheets = surface.sheetsOn(setOf(BodyPart.Torso))
        val band = BandDrawer(surface).draw(rays, plate = 3, BandZone.Body, sheets).band
        band.isFirm = true
        return band.takeIf { it.length > SHORTEST }
    }

    /**
     * Armor that is mostly skin has no plates on the body. Its straps become metal, and the rim of
     * a guard beside the neck.
     */
    fun addToBare() {
        if (!design.isBare) return
        val straps = faces.patches.filter(::isStrap).sortedBy { faces.boxOf(it).low.y }
        for ((index, strap) in straps.withIndex()) {
            val plate = if (index == 0) 2 else 3
            design.addStrip(strap.faces.toList(), plate, BandZone.Detail, height = 0.0)
        }
        for (side in listOf(-1, 1)) {
            val guard = guard(side)
            if (guard != null && guard.cells.isNotEmpty()) design.bands += guard
        }
    }

    private fun isStrap(patch: ArmorFaces.Patch): Boolean {
        val size = faces.boxOf(patch).size
        return !faces.isSkin(patch.id) &&
            patch.faces.all { parts[it] == BodyPart.Torso || parts[it] == BodyPart.Belt } &&
            design.surface.shape.widthOf(patch) < 5 &&
            maxOf(size.x, size.y, size.z) > 20
    }

    /** Up along the front edge of the guard, over its top, and down at the back. */
    private fun guard(side: Int): EdgeBand? {
        val surface = design.surface
        val sheets =
            surface.sheets
                .filterValues {
                    it.part == BodyPart.Shoulder && it.low.y < -175 && it.middle.x * side > 0
                }
                .keys
        val corners =
            (0 until faces.count)
                .filter { surface.sheetOf[it] in sheets }
                .flatMap { face -> faces.placesOf[face].map(faces.places::get) }
        if (corners.isEmpty()) return null
        val top = corners.minOf { it.y }
        val highest = corners.filter { it.y < top + 4 }.map { abs(it.x) }.toDoubleArray()
        val across = EdgeMath.sum(highest) / highest.size
        fun rim(down: Double): Double = side * (across - 0.1 * (down - top))

        val front =
            List(6) { top + 23 - 2.5 * it }
                .map { Ray(Vec(rim(it), it, -DISTANCE), TO_BACK, GUARD_WIDTH) }
        val above =
            EdgeMath.steps(-11.0, 16.0, count = 10).map {
                Ray(Vec(rim(top), -230.0, it), Vec(0.0, 1.0, 0.0), GUARD_WIDTH)
            }
        val back =
            listOf(top + 14, top + 16.5).map {
                Ray(Vec(rim(it), it, DISTANCE), BandDrawer.TO_FRONT, GUARD_WIDTH)
            }
        val drawn =
            BandDrawer(surface)
                .draw(front + above + back, plate = 3, BandZone.Detail, sheets.sorted(), side)
        drawn.band.isFirm = true
        return drawn.band
    }

    private companion object {
        const val WAIST_WIDTH = 5.5
        const val GUARD_WIDTH = 3.1

        /** Bands have to be longer than this. */
        const val SHORTEST = 20

        /** Where the chest can begin below the neck. */
        val HEIGHTS = List(40) { -170 + 0.5 * it }
    }
}
