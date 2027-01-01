package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec

/**
 * Takes the small zigzags out of the line where metal ends. Only points that were added by the cut
 * are moved, and only along the surface.
 */
internal object RimSmoother {
    private const val ROUNDS = 3

    /** No point ends up farther from its old place than this. */
    private const val FARTHEST = 1.1

    /** A direction along an edge of a sheet. */
    private data class Side(val sheet: Int, val from: Place, val to: Place)

    fun smooth(surface: ArmorSurface, cut: CutArmor): CutArmor {
        val rim = Rim(surface, cut)
        val old = LinkedHashMap<Place, Vec>()
        cut.places.forEachIndexed { point, place -> old.putIfAbsent(place, cut.points[point]) }
        val current = HashMap(old)
        repeat(ROUNDS) {
            val moved = HashMap<Place, Vec>()
            for ((place, neighbours) in rim.neighbours) {
                if (place in rim.fixed || neighbours.size != 2) continue
                val (first, second) = neighbours.toList()
                val normal = rim.normals.getValue(place).unit()
                val now = current.getValue(place)
                val start = old.getValue(place)
                val toMiddle = (current.getValue(first) + current.getValue(second)) / 2.0 - now
                val along = toMiddle - normal * (toMiddle dot normal)
                val offset = now + along * 0.5 - start
                moved[place] = start + offset * minOf(1.0, FARTHEST / maxOf(offset.length(), TINY))
            }
            current += moved
        }
        return CutArmor(cut.places.map(current::getValue), cut.labels, cut.faces)
    }

    /** The line between the metal and the rest of the same sheet. */
    private class Rim(surface: ArmorSurface, cut: CutArmor) {
        /** Places that stay where they are: all of the armor itself, and the ends of sheets. */
        val fixed = cut.places.take(surface.faces.points.size).toHashSet()

        val neighbours = LinkedHashMap<Place, MutableSet<Place>>()

        /** The directions that the faces next to each place look in, added up. */
        val normals = HashMap<Place, Vec>()

        init {
            val metal = LinkedHashMap<Side, Int>()
            val armor = HashSet<Pair<Int, PlacePair>>()
            for ((corners, face, isMetal) in cut.faces) {
                val sheet = surface.sheetOf[face]
                for (i in 0..2) {
                    val from = cut.places[corners[i]]
                    val to = cut.places[corners[(i + 1) % 3]]
                    if (isMetal) {
                        metal[Side(sheet, from, to)] = face
                    } else {
                        armor += sheet to edgeBetween(from, to)
                    }
                }
            }
            for ((side, face) in metal) {
                if (Side(side.sheet, side.to, side.from) in metal) continue
                if (side.sheet to edgeBetween(side.from, side.to) !in armor) {
                    fixed += side.from
                    fixed += side.to
                    continue
                }
                neighbours.getOrPut(side.from, ::LinkedHashSet) += side.to
                neighbours.getOrPut(side.to, ::LinkedHashSet) += side.from
                for (place in listOf(side.from, side.to)) {
                    normals.merge(place, surface.faces.normals[face], Vec::plus)
                }
            }
        }
    }
}
