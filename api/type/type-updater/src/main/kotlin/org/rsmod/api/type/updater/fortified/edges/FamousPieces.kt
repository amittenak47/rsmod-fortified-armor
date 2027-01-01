package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.ceil
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.DISTANCE
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.TO_BACK
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Ray

/** The edges of a few famous pieces that the rules can not find. */
internal class FamousPieces(private val design: ArmorDesign) {
    private val surface = design.surface

    /** A point on the left side of the body, with the width of the band there. */
    private class Point(val place: Vec, val width: Double)

    fun add() {
        when (design.hint) {
            EdgeHint.Tassets -> addTassets()
            EdgeHint.OathLegs -> addOathLegs()
            EdgeHint.OathChest -> addOathChest()
            else -> {}
        }
    }

    /**
     * One line along the whole hem, with the small teeth at its sides below it. The rim of the
     * greaves comes to a point, which is longer with the third plate.
     */
    private fun addTassets() {
        design.bands.removeIf { it.zone == BandZone.Hip || it.zone == BandZone.Shin }
        val hem = surface.sheetsOn(setOf(BodyPart.Hip, BodyPart.Thigh))
        val bands = line(HEM_OF_TASSETS, plate = 1, BandZone.Hip, hem, limit = 1.5)
        for (band in bands) band.isNeverBelow = true
        design.bands += bands
        design.bands += wedge(plate = 2, low = -33, width = 3.4)
        design.bands += wedge(plate = 3, low = -23, width = 4.2)
    }

    /** The rims of the knee plates, above their teeth, and the opening between the tassets. */
    private fun addOathLegs() {
        design.bands.removeIf {
            it.zone == BandZone.Knee || it.zone == BandZone.Shin || it.zone == BandZone.Hip
        }
        val tassets =
            surface.sheetsOn(setOf(BodyPart.Hip, BodyPart.Thigh)).filter {
                val sheet = surface.sheets.getValue(it)
                sheet.low.x < -15 && sheet.high.x > 15
            }
        val knees =
            surface.sheetsOn(setOf(BodyPart.Knee)).filter {
                val area = surface.sheets.getValue(it).area
                area > 300 && area < 900
            }
        design.bands += line(HEM_OF_OATH_TASSETS, plate = 2, BandZone.Hip, tassets)
        design.bands += line(OATH_KNEES, plate = 1, BandZone.Knee, knees)
        design.bands += line(OPENING_OF_OATH_TASSETS, plate = 3, BandZone.Hip, tassets)
    }

    /** A low belt, and with the third plate the edges of the armholes. */
    private fun addOathChest() {
        design.bands.removeIf {
            it.zone == BandZone.Arm || it.zone == BandZone.Body && it.middle.z > 2
        }
        for (band in design.bands.filter { it.zone == BandZone.Body }) {
            band.cells =
                band.cells.map {
                    EdgeBand.Cell(it.from, it.to, it.fromWidth, it.toWidth, OATH_BELT, OATH_BELT)
                }
        }
        val chest = surface.sheetsOn(setOf(BodyPart.Torso))
        design.bands += line(OATH_ARMHOLES, plate = 3, BandZone.Body, chest, limit = 1.1)
    }

    /**
     * A band through some [points], and the same one on the other side of the body.
     *
     * @param limit how much wider than planned it can be.
     */
    private fun line(
        points: List<Point>,
        plate: Int,
        zone: BandZone,
        sheets: List<Int>,
        limit: Double = 1.25,
    ): List<EdgeBand> {
        val fitted = fit(points, sheets)
        val (left, right) =
            listOf(1, -1).map { side ->
                val cells = fitted.zipWithNext().flatMap { (from, to) -> cells(from, to, side) }
                val band =
                    EdgeBand(
                        plate = plate,
                        zone = zone,
                        sheets = sheets,
                        cells = cells,
                        middle = cells.map { it.from }.sum() / cells.size.toDouble(),
                        width = cells.maxOf { it.fromWidth },
                        side = side,
                        isMade = true,
                    )
                band.score = band.width * band.length
                band.limitWidth(limit)
                band
            }
        return EdgeBand.pair(left, right)
    }

    /** The points are the ones of men. On women the same corners are higher or lower. */
    private fun fit(points: List<Point>, sheets: List<Int>): List<Point> {
        val corners =
            surface.sheetOf.indices
                .filter { surface.sheetOf[it] in sheets }
                .flatMap { face -> surface.faces.placesOf[face].map(surface.faces.places::get) }
                .distinct()
                .sortedWith(compareBy(Vec::x, Vec::y, Vec::z))
        fun distance(point: Vec, corner: Vec): Double = (point - corner).length()
        fun meanDistance(down: Double): Double {
            val distances =
                DoubleArray(points.size) { i ->
                    val moved = points[i].place + Vec(0.0, down, 0.0)
                    corners.minOf { distance(moved, it) }
                }
            return EdgeMath.sum(distances) / distances.size
        }
        if (meanDistance(0.0) <= 1) return points
        val down = (-18..18).minBy { meanDistance(it.toDouble()) }.toDouble()
        return points.map { point ->
            val moved = point.place + Vec(0.0, down, 0.0)
            val corner = corners.minBy { distance(moved, it) }
            val isNext = distance(moved, corner) < 4
            Point(if (isNext) Vec(corner.x, moved.y, corner.z) else moved, point.width)
        }
    }

    private fun cells(from: Point, to: Point, side: Int): List<EdgeBand.Cell> {
        val start = from.place.copy(x = from.place.x * side)
        val along = to.place.copy(x = to.place.x * side) - start
        val growth = to.width - from.width
        val count = ceil(along.length() / EdgeSettings.LONGEST_CELL).toInt().coerceAtLeast(1)
        fun place(index: Int): Vec = start + along * index.toDouble() / count.toDouble()
        fun width(index: Int): Double = from.width + growth * index / count
        return List(count) { EdgeBand.Cell(place(it), place(it + 1), width(it), width(it + 1)) }
    }

    /** A band down the front of both shins that runs to a point. */
    private fun wedge(plate: Int, low: Int, width: Double): List<EdgeBand> {
        val sheets = surface.sheetsOn(setOf(BodyPart.Shin, BodyPart.Knee))
        val (left, right) =
            listOf(1, -1).map { side ->
                val rays =
                    EdgeMath.steps(0.0, 1.0, count = 9).map { t ->
                        val from =
                            Vec(side * 8.3, TOP_OF_SHINS + (low - TOP_OF_SHINS) * t, -DISTANCE)
                        Ray(from, TO_BACK, width * (1 - 0.85 * t))
                    }
                val band = BandDrawer(surface).draw(rays, plate, BandZone.Shin, sheets, side).band
                band.limitWidth(1.1)
                band
            }
        return EdgeBand.pair(left, right)
    }

    private companion object {
        const val TOP_OF_SHINS = -45
        const val OATH_BELT = 5.0

        fun at(x: Double, y: Double, z: Double, width: Double): Point = Point(Vec(x, y, z), width)

        val HEM_OF_TASSETS =
            listOf(
                at(9.5, -80.0, -13.5, width = 0.8),
                at(15.0, -76.0, -11.0, width = 3.8),
                at(19.0, -80.0, -8.0, width = 3.2),
                at(20.0, -81.5, -3.0, width = 3.0),
                at(20.0, -80.5, 2.0, width = 3.0),
                at(17.0, -75.3, 4.0, width = 3.4),
                at(13.0, -70.0, 10.0, width = 4.0),
                at(6.0, -78.0, 13.0, width = 3.0),
                at(0.0, -77.5, 15.0, width = 3.0),
            )
        val HEM_OF_OATH_TASSETS =
            listOf(
                at(13.0, -92.0, -12.0, width = 1.6),
                at(16.0, -89.0, -12.0, width = 4.2),
                at(20.0, -89.0, -12.0, width = 6.4),
                at(20.0, -87.0, 11.0, width = 6.8),
                at(10.0, -87.0, 13.0, width = 3.0),
            )
        val OATH_KNEES =
            listOf(
                at(2.0, -54.0, -11.0, width = 2.6),
                at(7.0, -54.0, -15.0, width = 2.8),
                at(13.0, -54.0, -15.0, width = 2.8),
                at(19.0, -54.0, -11.0, width = 3.0),
                at(20.0, -49.0, -2.0, width = 3.8),
                at(20.0, -52.0, 10.0, width = 3.0),
            )
        val OPENING_OF_OATH_TASSETS =
            listOf(
                at(1.0, -107.0, -10.0, width = 2.4),
                at(5.0, -103.0, -10.0, width = 2.8),
                at(7.0, -97.0, -10.0, width = 3.0),
                at(10.0, -88.0, -12.0, width = 3.0),
            )
        val OATH_ARMHOLES =
            listOf(
                at(13.0, -160.0, -11.0, width = 1.6),
                at(14.0, -152.0, -13.0, width = 3.0),
                at(18.0, -145.0, -11.0, width = 4.0),
                at(19.0, -142.0, -2.0, width = 4.0),
                at(19.0, -144.0, 9.0, width = 4.0),
                at(15.0, -150.0, 10.0, width = 3.0),
                at(14.0, -158.0, 9.0, width = 1.6),
            )
    }
}
