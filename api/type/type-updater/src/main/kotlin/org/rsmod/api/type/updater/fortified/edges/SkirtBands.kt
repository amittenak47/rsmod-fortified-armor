package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.DISTANCE
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Ray

/** Makes the bands of a [ShortSkirt]. */
internal class SkirtBands(private val design: ArmorDesign, private val skirt: ShortSkirt) {
    private val faces = design.surface.faces
    private val sheet = design.surface.sheets.getValue(skirt.sheet)

    fun add() {
        addHem()
        addLayers()
    }

    /**
     * Because of its folds or points, a hem can have only a few edges that the rules find. Then it
     * gets one even band all the way around.
     */
    private fun addHem() {
        val found =
            design.bands.filter {
                it.sheet == skirt.sheet && it.part != null && it.part in ShortSkirt.PARTS
            }
        val length = found.fold(0.0) { sum, band -> sum + band.length }
        if (length > 0.55 * 2 * (sheet.size.x + sheet.size.z)) return

        val middle = sheet.middle.copy(y = 0.0)
        val directions =
            (0..360 step 12).map { degrees -> EdgeMath.Turn(degrees.toDouble()).direction() }
        val heights = HEIGHTS.map { sheet.high.y - it }
        val drawer = BandDrawer(design.surface)
        val ends = drawer.ends(skirt.sheet, middle, directions, heights, mostDownward = 0.6)
        if (ends.size < FEWEST_ENDS) return
        val height = ends.sorted()[ends.size / 5] - 1.5
        val rays =
            directions.map { Ray((middle + it * DISTANCE).copy(y = height), -it, width = 4.6) }
        val band = drawer.draw(rays, plate = 1, BandZone.Hip, listOf(skirt.sheet)).band
        if (band.length < SHORTEST_HEM) return
        design.bands -= found.toSet()
        band.limitWidth(1.5)
        design.bands += band
    }

    /** What a skirt has besides its hem: the painted border of its upper layer, and the belt. */
    private fun addLayers() {
        for (patch in faces.patches) {
            val own = patch.faces.filter { design.surface.sheetOf[it] == skirt.sheet }
            val box = faces.boxOf(patch)
            val isLayer =
                box.size.x >= 25 &&
                    patch.colour != design.surface.shape.mainColour &&
                    own.isNotEmpty() &&
                    faces.areaOf(own) <= 0.15 * sheet.area
            if (!isLayer) continue
            val isBelt = box.low.y <= sheet.low.y + 1
            if (isBelt && box.size.y < 7) {
                design.addStrip(own, plate = 3, BandZone.Detail, height = 1.3)
            } else if (!isBelt && design.surface.shape.widthOf(patch) < 9) {
                design.addStrip(own, plate = 2, BandZone.Detail)
            }
        }
    }

    private companion object {
        /** How far above the lowest place of the skirt its hem can end. */
        val HEIGHTS = List(20) { it + 0.5 }

        /** In so many of the directions the end of the skirt has to be found. */
        const val FEWEST_ENDS = 20
        const val SHORTEST_HEM = 80
    }
}
