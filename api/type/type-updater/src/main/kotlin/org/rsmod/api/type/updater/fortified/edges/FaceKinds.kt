package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.hueDistance
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Reading
import org.rsmod.api.type.updater.fortified.edges.ArmorSurface.Kind

/**
 * Decides what every face of a piece of armor is.
 *
 * Trims and emblems are small or narrow patches in a colour that stands out, and all patches in a
 * strong colour that the main material does not have. (e.g., gold or a coloured cloth)
 */
internal class FaceKinds(private val shape: ArmorShape) {
    private val faces = shape.faces

    /** How much of the armor has each colour. */
    private val areas =
        LinkedHashMap<Int, Double>().also { areas ->
            for (face in 0 until faces.count) {
                areas.merge(faces.colours[face], faces.areas[face], Double::plus)
            }
        }

    private val total = areas.values.sum()

    /** The colour that covers the largest part of the armor. */
    val main: Int =
        areas.keys
            .filter { it != ArmorFaces.SKIN && lightness(it) > DARK }
            .sorted()
            .maxByOrNull(areas::getValue) ?: 0

    val kinds: List<Kind> = if (shape.reading == Reading.OneMaterial) findMaterial() else find()

    private fun findMaterial(): List<Kind> =
        List(faces.count) { face ->
            val isArmor =
                faces.colours[face] != ArmorFaces.SKIN &&
                    faces.model.alphas[face] < FIRST_ALPHA_OF_NO_ARMOR &&
                    faces.model.textures[face] == WornModel.NONE &&
                    faces.areas[face] > 0
            if (isArmor) Kind.Plain else Kind.Never
        }

    private fun find(): List<Kind> {
        val kinds = Array(faces.count) { Kind.Plain }
        for (patch in faces.patches) {
            val kind =
                when {
                    faces.model.textures[patch.id] != WornModel.NONE -> Kind.Never
                    lightness(patch.colour) <= DARK -> Kind.Never
                    isTrim(patch) -> Kind.Trim
                    else -> continue
                }
            for (face in patch.faces) kinds[face] = kind
        }
        val spikes =
            if (shape.reading == Reading.WithoutTrims) BooleanArray(faces.count)
            else Spikes.find(faces)
        for (face in kinds.indices) {
            val isArmor =
                faces.colours[face] != ArmorFaces.SKIN &&
                    shape.parts[face] != BodyPart.Neck &&
                    faces.model.alphas[face] < FIRST_CLEAR_ALPHA &&
                    faces.areas[face] > 0
            if (!isArmor) kinds[face] = Kind.Never else if (spikes[face]) kinds[face] = Kind.Spike
        }
        // Plain armor on one side is the same on the other one, even if it has a darker shade.
        return kinds.mapIndexed { face, kind ->
            val twin = shape.twins[face]
            val isPlain = kind == Kind.Trim && twin != NONE && kinds[twin] == Kind.Plain
            if (isPlain) Kind.Plain else kind
        }
    }

    private fun isTrim(patch: ArmorFaces.Patch): Boolean {
        val hue = ClientColour.hue(patch.colour)
        val saturation = ClientColour.saturation(patch.colour)
        val lightness = lightness(patch.colour)
        val mainHue = ClientColour.hue(main)
        val mainSaturation = ClientColour.saturation(main)
        val hueDistance = hueDistance(hue, mainHue)
        val lightnessDistance = abs(lightness - lightness(main))

        val share = areas.getValue(patch.colour)
        // A colour that covers more than this is a material of its own.
        val isRare = share < 0.075 * total
        val isCommon = share > 0.15 * total
        val isSameLeather =
            mainSaturation == 1 && hueDistance <= 4 && lightnessDistance <= 12 && !isRare
        val isStrong = saturation > 2 || saturation == 2 && isRare
        val isOther = mainSaturation < 2 && !isSameLeather || hueDistance >= 5
        if (isStrong && isOther && !(shape.reading != Reading.Strict && isCommon)) return true

        val width = shape.widthOf(patch)
        val largest = neighbours(patch).maxByOrNull { it.area }
        // A strip that differs from the larger patch next to it is a trim as well.
        val isStrip =
            largest != null &&
                width < 4.5 &&
                patch.area < 0.7 * largest.area &&
                abs(lightness - lightness(largest.colour)) >= 12 &&
                isRare
        val standsOut =
            isRare &&
                (lightnessDistance >= 12 ||
                    saturation >= 2 && hueDistance >= 4 ||
                    abs(saturation - mainSaturation) >= 2)
        return isStrip || standsOut && (width < 2.1 || patch.area < 36)
    }

    private fun neighbours(patch: ArmorFaces.Patch): List<ArmorFaces.Patch> =
        patch.faces
            .flatMap { shape.neighbours[it].toList() }
            .filter { it != NONE && faces.patchOf[it] != patch.id }
            .map { faces.patchOf[it] }
            .distinct()
            .sorted()
            .map(faces::patch)

    private fun lightness(colour: Int): Int = ClientColour.lightness(colour)

    private companion object {
        /** Anything up to this lightness looks black. */
        const val DARK = 6

        /** Faces from this are so clear that metal would not fit. */
        const val FIRST_CLEAR_ALPHA = 100

        /**
         * If all of the armor is one material, then clear faces are a part of it as well. This also
         * is a little higher than `WornPiece.FIRST_HIDDEN_ALPHA`.
         */
        const val FIRST_ALPHA_OF_NO_ARMOR = 210
    }
}

/** Finds faces that run to a sharp point: horns, spikes and the tips of wings. */
internal object Spikes {
    private const val WIDEST_TIP = 150
    private const val SHORTEST = 5

    fun find(faces: ArmorFaces): BooleanArray {
        val angles = DoubleArray(faces.places.size)
        val counts = IntArray(faces.places.size)
        for (i in 0..2) {
            for (corners in faces.placesOf) {
                val (point, next, last) = List(3) { faces.places[corners[(i + it) % 3]] }
                val a = next - point
                val b = last - point
                val cos = (a dot b) / (a.length() * b.length()).coerceAtLeast(TINY)
                angles[corners[i]] += StrictMath.acos(cos.coerceIn(-1.0, 1.0)) * (180 / Math.PI)
                counts[corners[i]]++
            }
        }
        return BooleanArray(faces.count) { face ->
            val corners = faces.placesOf[face]
            val longest =
                (0..2).maxOf { i ->
                    (faces.places[corners[i]] - faces.places[corners[(i + 1) % 3]]).length()
                }
            longest >= SHORTEST && corners.any { angles[it] < WIDEST_TIP && counts[it] >= 3 }
        }
    }
}
