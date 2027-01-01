package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.edges.EdgeMath.ramp
import org.rsmod.api.type.updater.fortified.edges.EdgeRule.Band
import org.rsmod.api.type.updater.fortified.edges.EdgeRule.Edge

/** For helmets. Their lower edge is made stronger, but never over the eyes or the mouth. */
internal class HeadEdgeRule
private constructor(private val hint: EdgeHint?, reading: ArmorShape.Reading) : EdgeRule {
    /** Where a helmet that is a single material has no other edges than the lower one. */
    private val highest: Int = if (reading.ignoresColours) -230 else -184

    override fun band(edge: Edge): Band? {
        // Not over the snout of an animal.
        if (hint == EdgeHint.Beast && edge.normal.z < -0.2) return null
        val isRim = edge.place.y > if (edge.normal.z > -0.3) highest else LOWEST_MOUTH
        if (edge.border.isOnlyColour || !isRim || edge.sheet.size.x <= 17) return null
        return Band(6 * ramp(edge.down, 0.2, 0.7), plate = 1)
    }

    companion object {
        private const val LOWEST_MOUTH = -180

        fun of(design: ArmorDesign): EdgeRule {
            val surface = design.surface
            return if (design.hint == EdgeHint.Brow) BrowEdgeRule(surface.chin())
            else HeadEdgeRule(design.hint, surface.shape.reading)
        }
    }
}

/**
 * The ridge over the eyes of a closed helmet.
 *
 * @property chin the height where the helmet ends.
 */
private class BrowEdgeRule(private val chin: Double) : EdgeRule {
    override fun band(edge: Edge): Band? {
        val height = edge.place.y - chin
        val isRidge = height > -27 && height < -12 && edge.normal.z < 0.3 && edge.normal.y < 0.3
        if (edge.border == SheetEdge.Border.Flat || !isRidge || edge.sheet.size.x <= 17) return null
        return Band(5 * ramp(edge.down, 0.2, 0.7), plate = 1)
    }
}

/** @property hasBracers if only the forearms are armor, and both of their edges are strong. */
internal class HandEdgeRule(private val hasBracers: Boolean) : EdgeRule {
    override fun band(edge: Edge): Band? =
        when {
            edge.border.isOnlyColour -> null
            edge.part != BodyPart.Fore -> Band(4 * ramp(edge.down, 0.3, 0.8), plate = 2)
            hasBracers ->
                Band(6 * ramp(abs(edge.down), 0.75, 0.95), plate = if (edge.down < 0) 1 else 2)
            else -> Band(6 * ramp(-edge.down, 0.2, 0.7), plate = 1)
        }
}

internal val FeetEdgeRule: EdgeRule = EdgeRule { edge ->
    val isSole = edge.place.y > -7
    when {
        edge.border.isOnlyColour -> null
        edge.part == BodyPart.Shin -> Band(6.5 * ramp(-edge.down, 0.2, 0.7), plate = 1)
        isSole -> Band(5 * ramp(edge.down, 0.3, 0.8), plate = 2)
        else -> null
    }
}
