package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.hueDistance
import org.rsmod.api.type.updater.fortified.edges.ArmorSurface.Kind
import org.rsmod.game.type.obj.Wearpos

/** Finds the faces that belong to the same [ArmorSurface.Sheet]. */
internal class SheetFinder(private val shape: ArmorShape, private val kinds: List<Kind>) {
    private val faces = shape.faces
    private val twins = shape.twins

    val sheetOf: IntArray = find()

    private fun find(): IntArray {
        val groups = Groups(faces.count)
        for (face in 0 until faces.count) {
            for (other in shape.neighbours[face]) {
                if (other == NONE || !isPlain(face) || !isPlain(other)) continue
                if (isOneSheet(face, other) || isOneSheetOnOtherSide(face, other)) {
                    groups.join(face, other)
                }
            }
        }
        return IntArray(faces.count) { if (isPlain(it)) groups.of(it) else NONE }
    }

    private fun isPlain(face: Int): Boolean = kinds[face] == Kind.Plain

    private fun isOneSheetOnOtherSide(face: Int, other: Int): Boolean {
        val twin = twins[face]
        val otherTwin = twins[other]
        return twin != NONE &&
            otherTwin != NONE &&
            otherTwin in shape.neighbours[twin] &&
            isOneSheet(twin, otherTwin)
    }

    /**
     * Two faces are one sheet if they have nearly the same colour and no step between them. The
     * folds along a limb or down the chest are only how a round body is made from few faces, so
     * they do not count as a step.
     */
    private fun isOneSheet(face: Int, other: Int): Boolean {
        val normal = faces.normals[face]
        val otherNormal = faces.normals[other]
        val bend = normal dot otherNormal
        if (shape.isUnderside(face) != shape.isUnderside(other) && bend < 0.9) return false
        if (shape.reading.ignoresColours) return bend > 0.8 || isOneBody(face, other, lightness = 0)

        val hue = hueDistance(faces.hue(face), faces.hue(other))
        val saturations = listOf(faces.saturation(face), faces.saturation(other))
        val saturation = abs(saturations[0] - saturations[1])
        val lightness = abs(faces.lightness(face) - faces.lightness(other))
        // A pattern on one sheet, if the faces are flat and the colours are related.
        val isPattern = bend > 0.93 && hue <= 2 || bend > 0.8 && saturations.max() <= 3 && hue <= 6
        if (lightness <= 16 && saturation <= 2 && isPattern) return true

        val isOtherHue = hue > 1 && saturations.min() > 0
        val isOtherSaturation = saturation > if (saturations.min() > 3) 2 else 1
        // Bright armor over grey cloth.
        val isCloth = lightness > 50 && (saturations[0] == 0) != (saturations[1] == 0)
        if (isOtherHue || isOtherSaturation || lightness > 60 || isCloth) return false
        return isOneBody(face, other, lightness)
    }

    /** Returns if the fold between two faces is only there because a body is round. */
    private fun isOneBody(face: Int, other: Int, lightness: Int): Boolean {
        val normal = faces.normals[face]
        val otherNormal = faces.normals[other]
        val bend = normal dot otherNormal
        val fold = normal cross otherNormal
        val upright = if (fold.length() > MARGIN) abs(fold.y) / fold.length() else 1.0
        if (upright > 0.85) return bend > -0.2
        if (upright < 0.6 && lightness > 16) return false
        if (bend > 0.78) return true
        val isOutward = (normal dot (faces.middles[other] - faces.middles[face])) <= 0.2
        val isSoft =
            if (upright > 0.6) {
                bend > -0.2
            } else {
                bend > 0.5 && faces.colours[face] == faces.colours[other]
            }
        return isOutward && isSoft
    }

    private companion object {
        const val MARGIN = 1e-6
    }
}

/**
 * The underside of a shoulder piece, or the closed bottom of a cuirass or a tasset. The line around
 * it is the lower edge of the armor, whatever colours it has.
 */
internal fun ArmorShape.isUnderside(face: Int): Boolean {
    val normal = faces.normals[face]
    return when (val part = parts[face]) {
        BodyPart.Shoulder,
        BodyPart.Upper -> normal.y > 0.6 && normal.x * side(face) < 0.35
        else -> {
            val isBottom = part == BodyPart.Hip || part == BodyPart.Thigh
            val isWaist = part == BodyPart.Belt || part == BodyPart.Torso
            val canBeClosed = wearpos == Wearpos.Torso || wearpos == Wearpos.Legs
            canBeClosed && normal.y > 0.85 && (isBottom || isWaist && faces.middles[face].y > -119)
        }
    }
}
