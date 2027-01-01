package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.game.type.obj.Wearpos

/**
 * Decides which edges of the armor are made stronger with metal. There is one for every slot.
 *
 * How wide a band is depends on where the edge is and which way it points. It is the widest where a
 * blow would land, and runs out to nothing where the edge turns away.
 */
internal fun interface EdgeRule {
    /** Returns `null` for edges that get no metal. */
    fun band(edge: Edge): Band?

    /**
     * @property width how far the band reaches from the edge into the armor.
     * @property plate the band is there from this number of plates, from 1 to 3.
     * @property isOverCloth see [EdgeBand.isOverCloth].
     */
    class Band(val width: Double, val plate: Int, val isOverCloth: Boolean = false)

    /**
     * A place on an edge, with everything that rules ask about.
     *
     * @property outward the direction along the surface that leads over the edge.
     */
    class Edge(
        private val surface: ArmorSurface,
        edge: SheetEdge,
        val place: Vec = middle(surface, edge),
    ) {
        val face: Int = edge.face
        val border: SheetEdge.Border = edge.border
        val outward: Vec = edge.outward

        val part: BodyPart = surface.parts[face]
        val sheetNumber: Int = surface.sheetOf[face]
        val sheet: ArmorSurface.Sheet = surface.sheet(face)
        val normal: Vec = surface.faces.normals[face]
        val saturation: Int = surface.faces.saturation(face)
        val isUnderside: Boolean
            get() = surface.shape.isUnderside(face)

        /** The side of the body, see [ArmorSurface.side]. */
        val side: Double = surface.side(face)

        /** How much the edge points down. */
        val down: Double = outward.y

        /** How much the armor faces away from the middle of the body. */
        val sideways: Double = normal.x * side

        /** If something much darker is on the other side. */
        val isBright: Boolean
            get() {
                val faces = surface.faces
                val corners = faces.placesOf[face].map(faces.places::get)
                val closest =
                    (0..2).minBy { ((corners[it] + corners[(it + 1) % 3]) / 2.0 - place).length() }
                val other = surface.neighbours[face][closest]
                return other != NONE && faces.lightness(face) - faces.lightness(other) >= 40
            }

        private companion object {
            fun middle(surface: ArmorSurface, edge: SheetEdge): Vec =
                (surface.faces.places[edge.from] + surface.faces.places[edge.to]) / 2.0
        }
    }

    companion object {
        fun of(design: ArmorDesign): EdgeRule =
            when (design.surface.wearpos) {
                Wearpos.Hat -> HeadEdgeRule.of(design)
                Wearpos.Torso -> BodyEdgeRule(design)
                Wearpos.Legs -> LegEdgeRule(design)
                Wearpos.Hands -> HandEdgeRule(hasBracers = design.hint == EdgeHint.Vambraces)
                Wearpos.Feet -> FeetEdgeRule
                else -> EdgeRule { null }
            }
    }
}
