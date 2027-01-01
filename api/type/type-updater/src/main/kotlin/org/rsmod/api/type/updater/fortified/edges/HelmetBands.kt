package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.DISTANCE
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Ray

/** Makes the bands of closed helmets, where the lower edge is hard to find. */
internal class HelmetBands(private val design: ArmorDesign) {
    private val surface = design.surface

    fun add() {
        val bands = design.bands
        if (design.hint == EdgeHint.Brow) {
            // There is nothing but the eyes below the ridge.
            for (band in bands) band.isNeverBelow = true
            if (bands.isNotEmpty()) nape()?.let(bands::add)
            for (band in bands) band.limitWidth(1.15)
        } else if (bands.isEmpty() && surface.shape.reading == ArmorShape.Reading.OneMaterial) {
            bands += listOfNotNull(nape()).map(::asOnlyBand)
        }
    }

    private fun asOnlyBand(band: EdgeBand): EdgeBand {
        band.plate = 1
        band.cells =
            band.cells.map {
                EdgeBand.Cell(
                    from = it.from,
                    to = it.to,
                    fromWidth = 1.8 * it.fromWidth,
                    toWidth = 1.8 * it.toWidth,
                    fromLimit = 3 * it.fromWidth,
                    toLimit = 3 * it.toWidth,
                )
            }
        return band
    }

    /** The rim at the back of a helmet, as low as its largest sheet goes. */
    private fun nape(): EdgeBand? {
        val largest = surface.largestSheet() ?: return null
        val middle = Vec(0.0, 0.0, surface.sheets.getValue(largest).middle.z)
        val line = EdgeMath.steps(-1.0, 1.0, count = 13)
        val directions = line.map { t -> EdgeMath.Turn(180 + 80 * t).direction() }
        val drawer = BandDrawer(surface)
        val ends = drawer.ends(largest, middle, directions, HEIGHTS, mostDownward = 0.45)
        if (ends.size < FEWEST_ENDS) return null
        val height = ends.sorted()[ends.size / 2] - 1.5
        val rays =
            line.zip(directions).map { (t, direction) ->
                val from = (middle + direction * DISTANCE).copy(y = height)
                Ray(from, -direction, width = 3 * (1 - StrictMath.pow(abs(t), 3.0)))
            }
        val drawn = drawer.draw(rays, plate = 2, BandZone.Head, listOf(largest))
        return drawn.band.takeIf { it.length > 18 && drawn.calmness > 0.7 }
    }

    private companion object {
        val HEIGHTS = (-166 downTo -191).map(Int::toDouble)

        /** In so many of the directions the end of the helmet has to be found. */
        const val FEWEST_ENDS = 9
    }
}
