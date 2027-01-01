package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.BandDrawer.Companion.DISTANCE
import org.rsmod.game.type.obj.Wearpos

/**
 * A short skirt that closes in front of both legs and behind them. Flaps and scales on its hem are
 * covered by the metal there, so that it is one even band.
 *
 * @property sheet the number of the skirt.
 * @property flaps faces that are a part of the skirt, but lie on top of it.
 * @property surface the armor with a sheet of its own for every flap.
 * @property height how far the hem has to stand out.
 * @property priority what the hem has to be drawn after, if there is anything below it.
 */
internal class ShortSkirt
private constructor(
    val sheet: Int,
    val flaps: Set<Int>,
    val surface: ArmorSurface,
    val height: Double,
    val priority: Int?,
) {
    companion object {
        /** The parts of the body that it can hang in front of. */
        val PARTS: Set<BodyPart> = setOf(BodyPart.Hip, BodyPart.Thigh, BodyPart.Knee)

        /** More than this would look like a shelf. */
        private const val HIGHEST = 3.0
        private val SIDES = listOf(1.0, -1.0)

        fun find(surface: ArmorSurface): ShortSkirt? {
            if (surface.wearpos != Wearpos.Legs) return null
            val number = surface.largestSheet() ?: return null
            val lowest = surface.sheets.getValue(number).high.y
            val isSkirt =
                lowest > -60 && lowest < -43 && SIDES.all { isClosed(surface, number, it) }
            return if (isSkirt) measure(surface, number) else null
        }

        private fun isClosed(surface: ArmorSurface, number: Int, side: Double): Boolean =
            listOf(-1.0, 0.0, 1.0).any { x ->
                listOf(-75.0, -70.0, -65.0).any { y ->
                    val from = Vec(x, y, -DISTANCE * side)
                    val hit = surface.shape.hit(from, Vec(0.0, 0.0, side))
                    hit != null && surface.sheetOf[hit.face] == number
                }
            }

        private fun measure(surface: ArmorSurface, number: Int): ShortSkirt {
            val faces = surface.faces
            val sheet = surface.sheets.getValue(number)
            val flaps = LinkedHashSet<Int>()
            var height = EdgeSettings.HEIGHT
            var priority: Int? = null
            for (face in 0 until faces.count) {
                if (!isOnHem(surface, sheet, face)) continue
                val above = heightAbove(surface, sheet, face)
                val isSmall = faces.patch(faces.patchOf[face]).area < 0.03 * sheet.area
                val isOnSkirt = surface.sheetOf[face] == number
                if (isOnSkirt && isSmall) flaps += face
                if (above != null && (!isOnSkirt || isSmall)) {
                    height = maxOf(height, above + 1)
                    priority = maxOf(priority ?: 0, faces.model.priorities[face] + 1)
                }
            }
            val sheetOf = surface.sheetOf.copyOf()
            for (face in flaps) sheetOf[face] = face
            return ShortSkirt(
                sheet = number,
                flaps = flaps,
                surface = surface.withSheets(sheetOf),
                height = minOf(height, HIGHEST),
                priority = priority,
            )
        }

        private fun isOnHem(surface: ArmorSurface, sheet: ArmorSurface.Sheet, face: Int): Boolean {
            val faces = surface.faces
            val lowest = faces.placesOf[face].maxOf { faces.places[it].y }
            return lowest > sheet.high.y - 12 &&
                surface.parts[face] in PARTS &&
                faces.areas[face] > 0 &&
                !faces.isSkin(face)
        }

        /** Returns how far the middle of a face is above the skirt, if it is there. */
        private fun heightAbove(
            surface: ArmorSurface,
            sheet: ArmorSurface.Sheet,
            face: Int,
        ): Double? {
            val normals = surface.faces.normals
            val normal = normals[face]
            val middle = surface.faces.middles[face] + normal * 0.01
            return sheet.faces
                .filter { it != face && (normals[it] fusedDotFromY normal) > 0.3 }
                .mapNotNull { surface.shape.crossing(it, middle + normal, -normal) }
                .filter { it.toB >= -0.02 && it.toC >= -0.02 && it.toB + it.toC <= 1.02 }
                .map { it.distance - 1 }
                .filter { it > -0.5 && it < 3.5 }
                .minOrNull()
        }
    }
}
