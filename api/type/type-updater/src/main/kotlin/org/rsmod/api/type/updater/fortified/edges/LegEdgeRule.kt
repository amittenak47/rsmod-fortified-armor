package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import kotlin.math.max
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Reading
import org.rsmod.api.type.updater.fortified.edges.EdgeMath.ramp
import org.rsmod.api.type.updater.fortified.edges.EdgeRule.Band
import org.rsmod.api.type.updater.fortified.edges.EdgeRule.Edge
import org.rsmod.api.type.updater.fortified.edges.SheetEdge.Border

/** For everything that is worn on the legs: tassets, skirts, knees and greaves. */
internal class LegEdgeRule(design: ArmorDesign) : EdgeRule {
    private val surface: ArmorSurface = design.surface
    private val skirt: ShortSkirt? = design.skirt
    private val hasMetalColour: Boolean = design.metalColoured.isNotEmpty()
    private val hasTassets: Boolean = hasTassets()

    private fun hasTassets(): Boolean {
        val faces = surface.faces
        val sheets = surface.sheetsOn(setOf(BodyPart.Hip, BodyPart.Thigh))
        return sheets.map(surface.sheets::getValue).any { sheet ->
            val across = DoubleArray(sheet.faces.size) { faces.middles[sheet.faces[it]].x }
            abs(EdgeMath.sum(across) / across.size) > 12 && sheet.area > 250
        }
    }

    override fun band(edge: Edge): Band? {
        if (skirt != null && edge.sheetNumber == skirt.sheet) return hemOfSkirt(edge)
        val isFlap = skirt != null && edge.face in skirt.flaps
        val isOnHip = edge.part == BodyPart.Hip || edge.part == BodyPart.Thigh
        val isColouredHem = surface.shape.reading != Reading.Strict && isOnHip && edge.down > 0.5
        val isNoEdge =
            edge.isUnderside ||
                edge.border == Border.Flat ||
                edge.border == Border.Paint && !isColouredHem
        if (isFlap || isNoEdge) return null
        val isBrightTasset = hasMetalColour && isOnHip && edge.place.y < -70 && edge.down > 0.05
        if (isBrightTasset && edge.isBright) return hemOverCloth(edge)
        // Cloth that hangs between the tassets.
        if (hasTassets && edge.sheet.isSkirt && abs(edge.sheet.middle.x) < 5) return null
        return limb(edge, isOnHip)
    }

    private fun hemOfSkirt(edge: Edge): Band? {
        val isHem = edge.border != Border.Flat && edge.place.y > edge.sheet.high.y - 10
        return if (isHem) Band(5.5 * ramp(edge.down, 0.3, 0.8), plate = 1) else null
    }

    /** Along every point of a bright tasset over dark cloth. */
    private fun hemOverCloth(edge: Edge): Band {
        val width = 5.5 * ramp(edge.down, 0.0, 0.35) * ramp(abs(edge.place.x), 1.0, 5.0)
        return Band(width, plate = 2, isOverCloth = true)
    }

    private fun limb(edge: Edge, isOnHip: Boolean): Band? {
        val (x, y) = edge.place
        val isLowestTasset = y < -58 && abs(x) > 14
        val isInsideSkirt = edge.sheet.isSkirt && y < edge.sheet.high.y - 15
        return when {
            edge.part == BodyPart.Knee && !isLowestTasset -> knee(edge)
            (isOnHip || edge.part == BodyPart.Knee) && y < -50 && !isInsideSkirt -> hem(edge)
            edge.part == BodyPart.Shin -> shin(edge)
            else -> null
        }
    }

    private fun knee(edge: Edge): Band {
        val across = ramp(abs(edge.down), 0.35, 0.75)
        // There is nothing between the legs.
        val outside = ramp(edge.sideways, -0.75, -0.35)
        return Band(7 * across * (0.55 + 0.45 * max(-edge.normal.z, 0.0)) * outside, plate = 1)
    }

    private fun hem(edge: Edge): Band {
        val (x, y) = edge.place
        val outward = if (y < -70) 0.3 * edge.outward.x * edge.side else 0.0
        return Band(7.5 * ramp(edge.down + outward, 0.25, 0.7) * ramp(abs(x), 3.0, 9.0), plate = 2)
    }

    private fun shin(edge: Edge): Band {
        if (edge.down >= 0) return Band(5 * ramp(edge.down, 0.3, 0.8), plate = 3)
        val front = 0.6 + 0.4 * max(-edge.normal.z, 0.0)
        val isBelowKnee = edge.place.y < -34
        val first = if (skirt == null) 1 else 2
        return Band(7 * ramp(-edge.down, 0.2, 0.7) * front, plate = if (isBelowKnee) first else 3)
    }
}
