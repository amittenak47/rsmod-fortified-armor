package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Limb
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Rims

/** A band around the forehead first, then a guard over the neck that gets wider. */
internal object MeleeHead : PieceShape {
    private val material = Material.METAL.withThickness(1.8)

    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        val band = HatBand(wearer)
        addBand(band)
        // There has to be something to put the guard on, and nothing that is in its way.
        val hasRoom = band.coveredAt(band.height + 5) > 3 && !band.hasBrim(width = 13.0)
        if (plates == 1 || !hasRoom) {
            return
        }
        if (band.isHigh) {
            addBackOfHood(band, isWide = plates == 3)
        } else {
            addNeckGuard(band, isWide = plates == 3)
        }
    }

    private fun PlateMesh.addBand(band: HatBand) {
        val angles = HatBand.AROUND
        val middle = band.row(angles, down = 0.0, lift = 1.9)
        slab(
            grid =
                listOf(
                    band.topRow(angles, down = -4.5),
                    middle,
                    band.row(angles, down = 5.0, lift = 1.5),
                ),
            outward = band.head::outward,
            labels = label(Joints.HEAD),
            priority = band.priority,
            material = material,
            rims = Rims(top = false),
            isLoop = true,
        )
        for (point in listOf(middle[1], middle[9])) {
            stud(point, band.head.outward(point), Joints.HEAD, 9, width = 1.7, height = 1.4)
        }
    }

    /** Hoods have no neck that could be seen, so this lies on the back of the head. */
    private fun PlateMesh.addBackOfHood(band: HatBand, isWide: Boolean) {
        val angles =
            if (isWide) {
                degrees(104, 122, 141, 160, 180, 200, 219, 238, 256)
            } else {
                degrees(145, 162, 180, 198, 215)
            }
        fun row(down: Double, lift: Double, tip: Double = 0.0) =
            band.looseRow(angles, down, lift, tip = { tip * towardsMiddle(it, angles) })
        slab(
            grid = listOf(row(8.0, 1.0), row(13.0, 1.9), row(19.0, 1.6, tip = 3.0)),
            outward = band.head::outward,
            labels = label(Joints.HEAD),
            priority = band.priority,
            material = material,
        )
    }

    /** It ends where the helmet gets wide. The wide one reaches around to the cheeks. */
    private fun PlateMesh.addNeckGuard(band: HatBand, isWide: Boolean) {
        var end = 23.5
        while (end > 15 && band.radiusAt(band.height + end) > band.radius + 5) {
            end -= 2.5
        }
        val angles =
            if (isWide) {
                degrees(40, 66, 94, 122, 151, 180, 209, 238, 266, 294, 320)
            } else {
                degrees(112, 135, 158, 180, 202, 225, 248)
            }
        val tip = angles.indices.map { Limb.Bump(0.0, 2.2 * towardsMiddle(it, angles)) }
        val widest = 1.4
        slab(
            grid =
                listOf(
                    band.row(angles, down = 7.0, lift = 1.0, widest = widest),
                    band.row(angles, down = 7 + (end - 7) * 0.45, lift = 1.8, widest = widest),
                    band.row(angles, down = end, lift = 2.6, tip, widest),
                ),
            outward = band.head::outward,
            labels = label(Joints.HEAD),
            priority = band.priority,
            material = material,
            rims = Rims(top = false),
        )
    }

    /** Returns `1.0` for the column in the middle, and `0.0` for the first and the last one. */
    private fun towardsMiddle(column: Int, angles: List<Double>): Double {
        val middle = angles.size / 2
        return 1 - abs(column - middle) / middle.toDouble()
    }
}
