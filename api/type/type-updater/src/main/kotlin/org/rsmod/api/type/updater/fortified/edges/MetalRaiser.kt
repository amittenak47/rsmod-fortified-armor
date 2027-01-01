package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.PlateMath
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.RaisedArmor.GridPoint

/** Lifts the metal faces out of the armor, and closes their sides with a slope. */
internal class MetalRaiser
private constructor(
    private val surface: ArmorSurface,
    private val cut: CutArmor,
    private val form: MetalForm,
    private val added: AddedPoints,
) {
    /** A place on the metal of a sheet. */
    private data class MetalPlace(val metal: Int, val place: Place)

    private data class MetalSide(val metal: Int, val from: Place, val to: Place)

    /** A piece of the rim, with the direction that the metal next to it looks in. */
    private class RimEdge(val along: Vec, val normal: Vec)

    /** What is known about one place on top of the metal. */
    private class Top {
        var normal = Vec.ZERO

        /** For places on the rim: the directions that lead into the metal. */
        val inward = ArrayList<Vec>()
    }

    private val metal = cut.faces.filter { it.isMetal }
    private val sides = HashSet<MetalSide>()
    private val tops = HashMap<MetalPlace, Top>()
    private val rims = HashMap<Place, MutableList<RimEdge>>()

    private val points = ArrayList<GridPoint>()
    private val labels = ArrayList<Int>()
    private val faces = ArrayList<RaisedArmor.Face>()
    private val numbers = HashMap<Any, Int>()

    private fun metalOf(face: CutArmor.Face): Int = surface.metalOf[face.source]

    private fun side(face: CutArmor.Face, index: Int, isReversed: Boolean = false): MetalSide {
        val from = cut.places[face.corners[index]]
        val to = cut.places[face.corners[(index + 1) % 3]]
        return if (isReversed) {
            MetalSide(metalOf(face), to, from)
        } else {
            MetalSide(metalOf(face), from, to)
        }
    }

    private fun isRim(face: CutArmor.Face, index: Int): Boolean =
        side(face, index, isReversed = true) !in sides

    private fun raise(): RaisedArmor {
        for (face in metal) for (i in 0..2) sides += side(face, i)
        metal.forEach(::measure)
        for (face in cut.faces) if (!face.isMetal) addArmor(face)
        metal.forEach(::addMetal)
        return RaisedArmor(points, labels, faces)
    }

    private fun measure(face: CutArmor.Face) {
        val corners = face.corners.map(cut.points::get)
        val normal = ((corners[1] - corners[0]) cross (corners[2] - corners[0])).unit()
        for (i in 0..2) {
            val next = (corners[(i + 1) % 3] - corners[i]).unit()
            val last = (corners[(i + 2) % 3] - corners[i]).unit()
            val angle = EdgeMath.angle(next dot last)
            val place = cut.places[face.corners[i]]
            val nextPlace = cut.places[face.corners[(i + 1) % 3]]
            val top = tops.getOrPut(MetalPlace(metalOf(face), place), ::Top)
            top.normal += normal * angle
            if (isRim(face, i)) {
                val inward = inward(face, i)
                for (end in listOf(place, nextPlace)) {
                    tops.getOrPut(MetalPlace(metalOf(face), end), ::Top).inward += inward
                    rims.getOrPut(end, ::ArrayList) += RimEdge(next, normal)
                }
            }
        }
    }

    /** Returns the direction that leads from one side of a face into the metal. */
    private fun inward(face: CutArmor.Face, side: Int): Vec {
        val (a, b, c) = face.corners.map(cut.points::get)
        val normal = ((b - a) cross (c - a)).unit()
        val from = cut.points[face.corners[side]]
        return (normal cross (cut.points[face.corners[(side + 1) % 3]] - from)).unit()
    }

    private fun addArmor(face: CutArmor.Face) {
        val (a, b, c) = face.corners.map(::armorPoint)
        val isSmooth = surface.faces.model.renderTypes[face.source] and FLAT == 0
        val isCut = face.corners.any { it >= surface.faces.points.size }
        val outward = if (isCut) surface.faces.normals[face.source] else null
        add(a, b, c, face, outward, isMetal = false, isSmooth = isSmooth)
    }

    private fun addMetal(face: CutArmor.Face) {
        val top = face.corners.map { topPoint(face, it) }
        val normal = surface.faces.normals[face.source]
        add(top[0], top[1], top[2], face, normal, isMetal = true, isSmooth = true)
        for (i in 0..2) {
            if (!isRim(face, i)) continue
            val next = (i + 1) % 3
            val from = basePoint(face.corners[i])
            val to = basePoint(face.corners[next])
            val outward = normal * 0.5 - inward(face, i)
            add(top[next], top[i], from, face, outward, isMetal = true, isSmooth = false)
            add(top[next], from, to, face, outward, isMetal = true, isSmooth = false)
        }
    }

    /**
     * @param outward the side that the face has to be seen from. A narrow face can turn over when
     *   its corners move to whole numbers, and then it is left out.
     */
    private fun add(
        a: Int,
        b: Int,
        c: Int,
        face: CutArmor.Face,
        outward: Vec?,
        isMetal: Boolean,
        isSmooth: Boolean,
    ) {
        val (first, second, third) =
            listOf(a, b, c).map { points[it] }.map { (x, y, z) -> wholeVec(x, y, z) }
        val normal = (second - first) cross (third - first)
        val isLine = normal.x == 0.0 && normal.y == 0.0 && normal.z == 0.0
        if (isLine || outward != null && (normal dot outward) < 0) return
        val own = surface.faces.model.priorities[face.source]
        val alpha = surface.faces.model.alphas[face.source]
        faces +=
            RaisedArmor.Face(
                a = a,
                b = b,
                c = c,
                source = face.source,
                isMetal = isMetal,
                isSmooth = isSmooth,
                priority = if (isMetal) form.priority(surface.sheetOf[face.source], own) else own,
                alpha = if (isMetal && alpha >= FIRST_CLEAR_ALPHA) 0 else alpha,
            )
    }

    private data class ArmorKey(val point: Int)

    private data class BaseKey(val point: Int)

    private data class TopKey(val place: MetalPlace, val label: Int)

    private fun armorPoint(point: Int): Int = point(ArmorKey(point), cut.points[point], point)

    /** The metal has its own points where it leaves the armor, so that the light is not mixed. */
    private fun basePoint(point: Int): Int = point(BaseKey(point), cut.points[point], point)

    private fun topPoint(face: CutArmor.Face, point: Int): Int {
        val place = MetalPlace(metalOf(face), cut.places[point])
        val top = tops.getValue(place)
        var raised = form.height(surface.sheetOf[face.source])
        var inset = Vec.ZERO
        if (top.inward.isEmpty()) {
            raised += ROUNDNESS
        } else {
            val sum = top.inward.sum()
            val inward = sum.unit()
            val length = sum.length() / top.inward.size
            // Where a band ends beside the face it runs out to nothing.
            if (form.hasLowEdges && inward.z > 0.6) raised *= 0.15
            if (length > 0.35) {
                val distance = minOf(BEVEL / maxOf(length, 0.6), BEVEL * 1.5)
                val slope = if (form.hasLowEdges) 1 + maxOf(0.0, inward.y) else 1.0
                inset = inward * distance * minOf(1.0, raised) * slope
            } else {
                // The metal is very narrow here, so it can not stand out as much.
                raised *= 0.6
            }
        }
        val goal = cut.points[point] + top.normal.unit() * raised + inset
        return point(TopKey(place, cut.labels[point]), goal, point, isOnArmor = false)
    }

    private fun point(key: Any, goal: Vec, point: Int, isOnArmor: Boolean = true): Int =
        numbers.getOrPut(key) {
            // The points of the armor itself already are whole numbers, and have to stay there.
            if (isOnArmor && point < surface.faces.points.size) {
                points += GridRounding.round(goal)
                labels += cut.labels[point]
            } else {
                val joint = added.joint(cut.labels[point])
                val place = GridRounding.round(goal, straightRim(point)) { added.isFree(it, joint) }
                added.add(place, joint)
                points += place
                labels += joint
            }
            points.lastIndex
        }

    /** Returns the direction of the rim at a point, if it runs straight through it. */
    private fun straightRim(point: Int): GridRounding.Rim? {
        val edges = rims[cut.places[point]] ?: return null
        val first = edges.first().along
        val along =
            edges.map { if ((it.along dot first) > 0) it.along * 1.0 else it.along * -1.0 }.sum()
        val normal = edges.map { it.normal }.sum().unit()
        val flat = along - normal * (along dot normal)
        if (flat.length() <= 0.8 * edges.size) return null
        return GridRounding.Rim(flat.unit(), normal)
    }

    companion object {
        private const val FLAT = 1

        /** Metal that is made from faces like this can not be seen through. */
        private const val FIRST_CLEAR_ALPHA = 100

        /** How far the top is moved in from the rim, so that the sides are a slope. */
        private const val BEVEL = 1.0

        /** Away from its rim the metal is this much higher. */
        private const val ROUNDNESS = 0.35

        fun raise(
            surface: ArmorSurface,
            cut: CutArmor,
            form: MetalForm,
            added: AddedPoints,
        ): RaisedArmor = MetalRaiser(surface, cut, form, added).raise()
    }
}

/** Finds the whole numbers to use for a point. */
internal object GridRounding {
    /** @property normal the direction that the surface faces next to the rim. */
    class Rim(val along: Vec, val normal: Vec)

    private val STEPS =
        (-1..1).flatMap { x -> (-1..1).flatMap { y -> (-1..1).map { z -> GridPoint(x, y, z) } } }

    fun round(point: Vec): GridPoint =
        GridPoint(PlateMath.round(point.x), PlateMath.round(point.y), PlateMath.round(point.z))

    /**
     * Returns one of the closest places that are [free][isFree]. If a point moves along a [rim]
     * then it does not show, but it does if it moves across it.
     */
    fun round(point: Vec, rim: Rim?, isFree: (GridPoint) -> Boolean): GridPoint {
        val nearest = round(point)
        if (rim == null && isFree(nearest)) return nearest
        val candidates =
            STEPS.map { (x, y, z) -> nearest.run { copy(this.x + x, this.y + y, this.z + z) } }
        return candidates
            .filter(isFree)
            .ifEmpty { candidates }
            .minBy { candidate ->
                val offset = wholeVec(candidate.x, candidate.y, candidate.z) - point
                if (rim == null) offset dot offset else rim.cost(offset)
            }
    }

    private fun Rim.cost(offset: Vec): Double {
        val distanceAlong = offset fusedDotFromY along
        val distanceUp = offset fusedDotFromY normal
        val across = (offset dot offset) - distanceAlong * distanceAlong - distanceUp * distanceUp
        return 5 * across + 1.2 * distanceUp * distanceUp + 0.5 * distanceAlong * distanceAlong
    }
}

private fun wholeVec(x: Int, y: Int, z: Int): Vec = Vec(x.toDouble(), y.toDouble(), z.toDouble())
