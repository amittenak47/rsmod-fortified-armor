package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.api.type.updater.fortified.edges.ArmorSurface.Kind

/**
 * Finds the drawings on a breastplate: groups of coloured faces that are on one sheet, or loose on
 * top of it.
 */
internal object Emblems {
    private const val FEWEST_FACES = 6
    private const val LARGEST_SIZE = 30
    private val STEPS = listOf(0.0, 0.25, 0.5, 0.75)

    /** Returns many points on the edges of all faces of the emblems. */
    fun find(surface: ArmorSurface): List<Vec> {
        val done = HashSet<Int>()
        return surface.kinds.indices.flatMap { face ->
            val isOnTrunk =
                surface.parts[face] == BodyPart.Torso || surface.parts[face] == BodyPart.Belt
            if (surface.kinds[face] != Kind.Trim || !isOnTrunk || face in done) {
                emptyList()
            } else {
                outline(surface, face, done)
            }
        }
    }

    private fun outline(surface: ArmorSurface, first: Int, done: MutableSet<Int>): List<Vec> {
        val members = linkedSetOf(first)
        val around = HashSet<Int>()
        val left = ArrayDeque(listOf(first))
        while (left.isNotEmpty()) {
            for (other in surface.neighbours[left.removeLast()]) {
                if (other == NONE) continue
                if (surface.kinds[other] != Kind.Trim) around += surface.sheetOf[other]
                else if (members.add(other)) left += other
            }
        }
        done += members

        val faces = surface.faces
        val corners = members.map { face -> faces.placesOf[face].map(faces.places::get) }
        val size = Box.around(corners.flatten()).size
        val isEmblem =
            members.size >= FEWEST_FACES &&
                around.size < 2 &&
                maxOf(size.x, size.y, size.z) < LARGEST_SIZE
        if (!isEmblem) return emptyList()
        return corners.flatMap { face ->
            (0..2).flatMap { i ->
                val along = face[(i + 1) % 3] - face[i]
                STEPS.map { face[i] + along * it }
            }
        }
    }
}
