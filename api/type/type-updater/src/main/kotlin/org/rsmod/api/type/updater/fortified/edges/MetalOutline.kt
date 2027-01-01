package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE

/**
 * Metal for a few kinds of armor that is not looked for on their edges, because it always is at the
 * same place.
 *
 * @property isMetal if a face can become metal at all.
 * @property isPlain if the rim is made smooth, and points that it does not need are removed.
 */
internal class MetalOutline(
    val isMetal: (face: Int) -> Boolean,
    val field: MetalField,
    val form: MetalForm = MetalForm(),
    val isPlain: Boolean = true,
) {
    /** Returns the same armor, but with one sheet for everything that can become metal. */
    fun surface(shape: ArmorShape): ArmorSurface =
        ArmorSurface(shape).withSheets(IntArray(shape.faces.count) { if (isMetal(it)) 0 else NONE })

    companion object {
        /** A ring over the head: a third of its outer side turns to metal with every plate. */
        fun halo(shape: ArmorShape, plates: Int): MetalOutline {
            val faces = shape.faces
            val all = (0 until faces.count).filter { faces.areas[it] > 0 }
            val solid = all.filter { faces.model.alphas[it] < FIRST_CLEAR_ALPHA }
            // Some of them are clear all the way round.
            val ring = if (faces.areaOf(solid) > 0.3 * faces.areaOf(all)) solid else all
            val middle = middle(faces, ring)
            val isRing = ring.toSet()
            val end = if (plates < 3) 60.0 * plates else 200.0
            return MetalOutline(
                isMetal = { it in isRing && outwardness(faces, it, middle) > 0.1 },
                field = { _, points ->
                    DoubleArray(points.size) { (abs(turn(points[it], middle)) - end) * 0.2 }
                },
                form = MetalForm(height = 0.8),
                isPlain = false,
            )
        }

        /**
         * A skirt with many folds: a hem that goes all the way around, and is wider with every
         * plate. The last one makes its belt metal as well.
         */
        fun hem(shape: ArmorShape, plates: Int): MetalOutline {
            val faces = shape.faces
            val cloth = (0 until faces.count).filter { faces.areas[it] > 0 && !faces.isSkin(it) }
            val middle = middle(faces, cloth)
            val lowest = DoubleArray(SECTORS) { -999.0 }
            var top = Double.MAX_VALUE
            for (face in cloth) {
                val corners = faces.placesOf[face].map(faces.places::get)
                for (i in 0..2) {
                    for (step in 0 until 8) {
                        val share = step * 0.125
                        val point = corners[i] * (1 - share) + corners[(i + 1) % 3] * share
                        val sector = sector(point, middle).toInt() % SECTORS
                        lowest[sector] = max(lowest[sector], point.y)
                        top = min(top, point.y)
                    }
                }
            }
            val width = HEM_WIDTHS[plates - 1]
            fun depth(point: Vec): Double {
                val place = (sector(point, middle) - 0.5).mod(SECTORS.toDouble())
                val sector = place.toInt() % SECTORS
                val share = place - floor(place)
                val end = lowest[sector] * (1 - share) + lowest[(sector + 1) % SECTORS] * share
                val hem = end - point.y - width
                return if (plates == 3) min(hem, point.y - top - BELT_WIDTH) else hem
            }
            val isCloth = cloth.toSet()
            return MetalOutline(
                isMetal = { it in isCloth && outwardness(faces, it, middle) > -0.2 },
                field = { _, points -> DoubleArray(points.size) { depth(points[it]) } },
            )
        }

        /**
         * A rim around a shield. What is painted on it or sits in its middle stays as it is, and so
         * does its inside. Returns `null` if it is too thin to have one.
         */
        fun rim(shape: ArmorShape, plates: Int): MetalOutline? {
            val faces = shape.faces
            val outline = ShieldOutline(faces)
            if (outline.isEmpty) return null
            val width = RIM_WIDTHS[plates - 1] * outline.size
            val front =
                EdgeMath.sum(DoubleArray(faces.count) { faces.middles[it].x * faces.areas[it] })
            val side = if (front < 0) -1.0 else 1.0
            return MetalOutline(
                isMetal = {
                    faces.areas[it] > 0 &&
                        faces.normals[it].x * side > -0.3 &&
                        faces.model.alphas[it] < HIDDEN_ALPHA
                },
                field = { _, points ->
                    DoubleArray(points.size) {
                        val depth = outline.depth(points[it])
                        max(depth - width, -depth - 2)
                    }
                },
            )
        }

        private const val FIRST_CLEAR_ALPHA = 100
        private const val HIDDEN_ALPHA = 250

        /** The hem can be at another height in each of these parts of a circle. */
        private const val SECTORS = 24
        private const val BELT_WIDTH = 5.0

        /** One for each number of plates. */
        private val HEM_WIDTHS = listOf(4.5, 7.0, 9.5)

        /** One for each number of plates, as a part of the size of the shield. */
        private val RIM_WIDTHS = listOf(0.07, 0.11, 0.16)

        private fun middle(faces: ArmorFaces, members: List<Int>): Vec =
            members.map { faces.middles[it] * faces.areas[it] }.sum() / faces.areaOf(members)

        /** Returns how much a face looks away from the middle, from the side. */
        private fun outwardness(faces: ArmorFaces, face: Int, middle: Vec): Double {
            val outward = (faces.middles[face] - middle).copy(y = 0.0)
            return faces.normals[face] dot outward / max(outward.length(), TINY)
        }

        /** Returns the direction of a place from the middle, in degrees from the back. */
        private fun turn(point: Vec, middle: Vec): Double =
            StrictMath.atan2(point.x - middle.x, point.z - middle.z) * (180 / Math.PI)

        private fun sector(point: Vec, middle: Vec): Double =
            (turn(point, middle) / (360 / SECTORS)).mod(SECTORS.toDouble())
    }
}
