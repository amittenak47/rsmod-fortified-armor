package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.hueDistance
import org.rsmod.api.type.updater.fortified.edges.ArmorSurface.Kind

/**
 * A hide with many small scales that lie flat on it. Scales in the colour of the hide are a part of
 * it, and no trims or spikes, so an edge of the hide goes straight through them.
 *
 * @property scaleOn for each loose scale the face below it, and for all other faces [NONE].
 */
internal class ScaledHide private constructor(val scaleOn: IntArray, val kinds: List<Kind>) {
    private class Finder(private val shape: ArmorShape) {
        private val faces = shape.faces
        private val priorities = faces.model.priorities
        private val corners = faces.placesOf.map { face -> face.map(faces.places::get) }

        private val main = shape.mainColour

        val scaleOn = IntArray(faces.count) { NONE }

        /** All dragonhide has the same dark green before it gets its own colour. */
        val isDragonhide: Boolean
            get() =
                ClientColour.hue(main) in 19..24 &&
                    ClientColour.saturation(main) >= 4 &&
                    ClientColour.lightness(main) <= 20

        /** Finds scales with points of their own, and returns how many large ones there are. */
        fun findLoose(): Int {
            val lowest = priorities.min()
            val isAbove = { face: Int -> priorities[face] > lowest && faces.areas[face] > 0 }
            val groups = Groups(faces.count)
            for (face in (0 until faces.count).filter(isAbove)) {
                for (other in shape.neighbours[face]) {
                    val isSame = other != NONE && priorities[other] == priorities[face]
                    if (isSame && isAbove(other)) groups.join(face, other)
                }
            }
            var large = 0
            for (scale in (0 until faces.count).filter(isAbove).groupBy(groups::of).values) {
                val area = faces.areaOf(scale)
                if (scale.size > MOST_FACES || area <= 5 || area >= 180) continue
                val below = scale.map(::faceBelow)
                val any = below.max()
                if (any == NONE) continue
                for ((face, own) in scale.zip(below)) scaleOn[face] = if (own != NONE) own else any
                if (area >= 17) large++
            }
            return large
        }

        private fun faceBelow(scale: Int): Int {
            val middle = faces.middles[scale]
            return (0 until faces.count).firstOrNull { face ->
                val normal = faces.normals[face]
                val distance = (corners[face][0] - middle) dot normal
                (normal fusedDotFromY faces.normals[scale]) > 0.85 &&
                    faces.areas[face] > 0 &&
                    priorities[face] < priorities[scale] &&
                    abs(distance) < 1.6 &&
                    Triangles.isInside(middle + normal * distance, corners[face], normal)
            } ?: NONE
        }

        /** Returns the scales that are a part of the surface itself. */
        fun findFlat(): List<ArmorFaces.Patch> =
            faces.patches.filter { patch ->
                val hue = hueDistance(ClientColour.hue(patch.colour), ClientColour.hue(main))
                val lightness = ClientColour.lightness(patch.colour) - ClientColour.lightness(main)
                patch.area > 4 &&
                    patch.area < 160 &&
                    hue <= 3 &&
                    abs(lightness) <= 14 &&
                    patch.faces.none { scaleOn[it] != NONE } &&
                    flatShare(patch) > 0.6
            }

        private fun flatShare(patch: ArmorFaces.Patch): Double {
            val flat =
                patch.faces.sumOf { face ->
                    shape.neighbours[face].count {
                        it != NONE && (faces.normals[face] dot faces.normals[it]) > 0.85
                    }
                }
            return flat / (3.0 * patch.faces.size)
        }
    }

    companion object {
        private const val MOST_FACES = 4

        /** Returns `null` if the armor does not have enough scales. */
        fun find(shape: ArmorShape, kinds: List<Kind>, isCertain: Boolean): ScaledHide? {
            val finder = Finder(shape)
            val loose = finder.findLoose()
            val flat = finder.findFlat()
            val isScaled = isCertain || loose >= 10 || flat.size >= 8 && finder.isDragonhide
            if (!isScaled) return null
            val newKinds = kinds.toMutableList()
            for (patch in flat) for (face in patch.faces) newKinds[face] = Kind.Plain
            for (face in newKinds.indices) {
                if (finder.scaleOn[face] != NONE) newKinds[face] = Kind.Trim
            }
            return ScaledHide(finder.scaleOn, newKinds)
        }
    }
}
