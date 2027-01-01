package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec

/**
 * Armor with faces that were split along the line where metal begins. Points at the same place are
 * not always the same point here, as the armor itself can have several of them.
 *
 * @property labels the joint of each point.
 */
internal class CutArmor(val points: List<Vec>, val labels: List<Int>, val faces: List<Face>) {
    /**
     * @property corners the numbers of three points.
     * @property source the face of the armor that this is a part of.
     */
    class Face(val corners: IntArray, val source: Int, val isMetal: Boolean) {
        operator fun component1(): IntArray = corners

        operator fun component2(): Int = source

        operator fun component3(): Boolean = isMetal
    }

    /** The place of each point. */
    val places: List<Place> = points.map(::Place)
}

/** Points that are this close to each other are at the same place. */
internal data class Place(val x: Int, val y: Int, val z: Int) {
    constructor(
        point: Vec
    ) : this(
        EdgeMath.nearest(point.x * STEPS),
        EdgeMath.nearest(point.y * STEPS),
        EdgeMath.nearest(point.z * STEPS),
    )

    private companion object {
        const val STEPS = 512
    }
}

/** An edge between two places. See [edgeBetween]. */
internal typealias PlacePair = Pair<Place, Place>

/** Returns the same edge for both directions. */
internal fun edgeBetween(a: Place, b: Place): PlacePair =
    if (compareValuesBy(a, b, Place::x, Place::y, Place::z) <= 0) a to b else b to a

/** Says where the metal goes. */
internal fun interface MetalField {
    /**
     * Returns a number for each of the [points], which is below zero where the sheet of this [face]
     * becomes metal. The metal ends where it is exactly zero.
     */
    fun at(face: Int, points: List<Vec>): DoubleArray
}
