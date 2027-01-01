package org.rsmod.api.type.updater.fortified.shape

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Material
import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.Rims
import org.rsmod.api.type.updater.fortified.Vec

/** A band of hide with metal on the forehead first, then on the temples, then hide on the neck. */
internal object RangedHead : PieceShape {
    override fun PlateMesh.draw(wearer: Wearer, plates: Int) {
        val band = HatBand(wearer)
        val around = degrees(-125, -80, -40, 0, 40, 80, 125)
        val hide =
            listOf(band.topRow(around, down = -4.0), band.row(around, down = 1.5, lift = 1.3))
        addPlate(band, hide, band.priority, Material.HIDE)

        val forehead = degrees(-30, 0, 30)
        val middle = band.row(forehead, down = -1.0, lift = 2.6, bumps(0.0, 1.2, 0.0))
        val front =
            listOf(
                band.topRow(forehead, down = -5.0, lift = 0.6),
                middle,
                band.row(forehead, down = 3.0, lift = 1.8),
            )
        addPlate(band, front, priority = 9, Material.METAL.withThickness(1.6))
        stud(middle[1], Vec(0.0, 0.0, -1.0), Joints.HEAD, 9, width = 1.7, height = 1.4)

        if (plates > 1) {
            for (side in BodySide.entries) {
                val temple = listOf(66.0, 90.0, 114.0).map { side.sign * it }
                val rows =
                    listOf(
                        band.topRow(temple, down = -4.5, lift = 0.6),
                        band.row(temple, down = 0.0, lift = 2.8),
                        band.row(temple, down = 4.0, lift = 1.8),
                    )
                addPlate(band, rows, priority = 9, Material.METAL.withThickness(1.5))
            }
        }
        if (plates > 2 && !band.hasBrim()) {
            addNeckFlap(band)
        }
    }

    private fun PlateMesh.addPlate(
        band: HatBand,
        rows: List<List<Vec>>,
        priority: Int,
        material: Material,
        rims: Rims = Rims(),
    ) {
        slab(rows, band.head::outward, label(Joints.HEAD), priority, material, rims = rims)
    }

    /** A flap of hide that gets narrower at the bottom, where it is also round. */
    private fun PlateMesh.addNeckFlap(band: HatBand) {
        val columns = listOf(-1.0, -0.5, 0.0, 0.5, 1.0)
        fun row(down: Double, width: Double, lift: Double, tip: Double = 0.0) =
            band.looseRow(
                angles = columns.map { 180 + it * width },
                down = down,
                lift = lift,
                tip = { tip * (1 - abs(columns[it])) },
                farthest = band.radius * 1.3 + 2,
            )
        val rows =
            listOf(row(-3.0, 46.0, 0.6), row(6.0, 44.0, 1.4), row(15.0, 32.0, 1.8, tip = 3.0))
        addPlate(band, rows, band.priority, Material.HIDE)
    }
}
