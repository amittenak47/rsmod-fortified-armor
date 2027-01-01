package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import kotlin.math.max
import org.rsmod.api.type.updater.fortified.edges.EdgeMath.ramp
import org.rsmod.api.type.updater.fortified.edges.EdgeRule.Band
import org.rsmod.api.type.updater.fortified.edges.EdgeRule.Edge
import org.rsmod.api.type.updater.fortified.edges.SheetEdge.Border
import org.rsmod.game.type.obj.ArmorStyle

/** For everything that is worn on the torso: shoulders, sleeves, the chest and the back. */
internal class BodyEdgeRule(design: ArmorDesign) : EdgeRule {
    private val isRanged: Boolean = design.style == ArmorStyle.Ranged
    private val hasMantle: Boolean = design.hint == EdgeHint.Mantle
    private val isScaled: Boolean = design.isScaled

    /** The height where the armor begins below the neck. */
    private val neck: Double = neck(design.surface)

    override fun band(edge: Edge): Band? =
        when {
            edge.isUnderside -> null
            isBrightCollar(edge) -> {
                val down = ramp(edge.down, 0.2, 0.6)
                Band(5.5 * down * ramp(abs(edge.place.x), 0.0, 5.0), plate = 3)
            }
            edge.border.isOnlyColour && !isColouredEdge(edge) -> null
            isMantle(edge) -> mantle(edge)
            else -> joint(edge)
        }

    /** The lower edge of a bright collar over a dark chest. */
    private fun isBrightCollar(edge: Edge): Boolean =
        edge.part == BodyPart.Torso &&
            edge.normal.z < -0.2 &&
            edge.place.y > neck + 6 &&
            edge.place.y < -128 &&
            edge.down > 0.2 &&
            edge.sheet.size.x >= 28 &&
            edge.sheet.low.y < -155 &&
            edge.isBright

    /** Where only the colour changes, there is an edge above a belt and on the back of rangers. */
    private fun isColouredEdge(edge: Edge): Boolean {
        val isOnBack = isRanged && edge.normal.z > 0.3 && edge.border == Border.Paint
        val belt = if (isScaled) -127 else -123
        return isOnBack || isOnTrunk(edge) && edge.down > 0.8 && edge.place.y > belt
    }

    private fun isOnTrunk(edge: Edge): Boolean =
        edge.part == BodyPart.Belt || edge.part == BodyPart.Torso

    private fun isMantle(edge: Edge): Boolean =
        hasMantle && edge.saturation >= 5 && edge.part != BodyPart.Belt && edge.sheet.low.y < -145

    private fun mantle(edge: Edge): Band? {
        if (edge.place.y >= -128) return null
        return Band(6.5 * ramp(edge.outward.x * edge.side + 0.6 * edge.down, 0.3, 0.8), plate = 1)
    }

    private fun joint(edge: Edge): Band? =
        when (edge.part) {
            BodyPart.Shoulder -> {
                val down = ramp(0.8 * edge.down + 0.5 * edge.outward.x * edge.side, 0.15, 0.65)
                Band(7.5 * down * (0.65 + 0.35 * max(edge.sideways, 0.0)), plate = 1)
            }
            BodyPart.Upper -> {
                val isShoulder = isScaled || edge.sheet.part == BodyPart.Shoulder
                val outside = if (isScaled) ramp(abs(edge.place.x), 16.5, 20.0) else 1.0
                Band(6 * ramp(edge.down, 0.1, 0.6) * outside, plate = if (isShoulder) 1 else 2)
            }
            BodyPart.Elbow -> Band(6 * ramp(abs(edge.down), 0.3, 0.8), plate = 2)
            BodyPart.Fore,
            BodyPart.Hand -> forearm(edge)
            BodyPart.Belt,
            BodyPart.Torso -> if (edge.sheet.area > 150) trunk(edge) else null
            else -> null
        }

    private fun forearm(edge: Edge): Band? {
        // The lower edge of scaled sleeves is next to the bracers.
        if (isScaled && edge.part == BodyPart.Fore && edge.down > 0) return null
        val widest = if (edge.down < 0) 7 else 5
        val across = ramp(abs(edge.down), 0.3, 0.8)
        return Band(widest * across * (0.6 + 0.4 * max(edge.sideways, 0.0)), plate = 2)
    }

    private fun trunk(edge: Edge): Band? {
        val (x, y) = edge.place
        val isOnBack = edge.normal.z > 0.3
        val isHem = y > -128 && edge.down > 0.3
        val isNextToNeck = y < neck + 13
        return when {
            isHem && edge.sheet.size.y > 9 && edge.sheet.size.x >= 28 -> hem(edge)
            isScaled && isNextToNeck -> null
            edge.border != Border.Step && isNextToNeck && edge.down < -0.2 && abs(x) < 17 ->
                Band(6 * ramp(-edge.down, 0.2, 0.7), plate = 3)
            // The V that the back of some armor already has.
            isOnBack && y < -120 && isRanged -> {
                if (y <= neck + 4) return null
                val across = ramp(abs(edge.outward.x), 0.2, 0.4)
                Band(6.5 * ramp(edge.down, 0.15, 0.4) * across, plate = 2)
            }
            isOnBack && y < -125 && abs(edge.outward.x) > 0.5 && abs(x) > 10 -> Band(5.0, plate = 3)
            else -> null
        }
    }

    /** On a scaled hide the hem opens in a flat V, like the scales. */
    private fun hem(edge: Edge): Band {
        val isOpen = isScaled && edge.normal.z < -0.3
        val open = if (isOpen) 0.45 + 0.55 * minOf(1.0, abs(edge.place.x) / 13) else 1.0
        return Band(7 * ramp(edge.down, 0.3, 0.8) * open, plate = 3)
    }

    private companion object {
        const val USUAL_NECK = -160.0

        fun neck(surface: ArmorSurface): Double =
            (0 until surface.faces.count)
                .filter { surface.parts[it] == BodyPart.Torso && surface.isPlain(it) }
                .flatMap { surface.faces.placesOf[it].map(surface.faces.places::get) }
                .filter { abs(it.x) < 16 }
                .minOfOrNull { it.y } ?: USUAL_NECK
    }
}
