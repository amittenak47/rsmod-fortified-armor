package org.rsmod.api.type.updater.fortified

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.shape.BodySide
import org.rsmod.api.type.updater.fortified.shape.Joints

/**
 * Makes sure that no point of a plate is at the same place as a point that follows another joint.
 *
 * The client puts everything that a player wears into one model, and all points at the same place
 * become one there. That one follows the joint of the first of them. If plates on both legs touch
 * each other then a part of the left one would stay with the right leg while the player walks. So
 * the second one is moved by one or two units, which can not be seen.
 *
 * All models have to be at the height where the client draws them.
 *
 * @param armor all models of armor. Arms hang next to the hips, and a player can wear any gloves
 *   with any legs. So plates stay away from everything that could be there.
 */
internal class JointPlaces(armor: List<WornModel>) {
    internal data class Place(val x: Int, val y: Int, val z: Int) {
        val isNextToHips: Boolean
            get() = abs(x) in HIPS_X && y in HIPS_Y
    }

    private val placesOfArms = HashSet<Place>()
    private val placesOfHips = HashSet<Place>()

    init {
        for (model in armor) {
            for (point in 0 until model.pointCount) {
                val place = model.place(point)
                if (place.isNextToHips) {
                    (if (model.labels[point] in ARMS) placesOfArms else placesOfHips) += place
                }
            }
        }
    }

    /**
     * Returns the same [plates] with a place of its own for every joint.
     *
     * @param armor the other models of the same obj. The client adds them before the plates.
     */
    fun separate(plates: WornModel, armor: List<WornModel>): WornModel {
        val taken = Taken(armor)
        val places =
            List(plates.pointCount) { point ->
                val joint = plates.labels[point]
                val place = plates.place(point)
                val own = neighbours(place, joint).firstOrNull { taken.isFree(it, joint) }
                (own ?: place).also { taken.add(it, joint) }
            }
        return plates.withPoints(
            x = IntArray(places.size) { places[it].x },
            y = IntArray(places.size) { places[it].y },
            z = IntArray(places.size) { places[it].z },
        )
    }

    /**
     * The places on one piece of armor that already belong to a joint.
     *
     * @param armor the models of that piece, in the order that the client adds them in.
     */
    internal inner class Taken(armor: List<WornModel>) {
        private val joints = HashMap<Place, Int>()

        init {
            for (model in armor) {
                for (point in 0 until model.pointCount) {
                    add(model.place(point), model.labels[point])
                }
            }
        }

        fun jointAt(point: Vec): Int? = joints[place(point)]

        fun isFree(point: Vec, joint: Int): Boolean = isFree(place(point), joint)

        fun add(point: Vec, joint: Int) = add(place(point), joint)

        internal fun isFree(place: Place, joint: Int): Boolean =
            (joints[place] ?: joint) == joint && isFor(joint, place)

        internal fun add(place: Place, joint: Int) {
            joints.putIfAbsent(place, joint)
        }

        private fun place(point: Vec) = Place(point.x.toInt(), point.y.toInt(), point.z.toInt())
    }

    /**
     * The plates on gloves and on legs do not know each other. So next to the hips the ones on arms
     * only use odd places, and all others even ones.
     */
    private fun isFor(joint: Int, place: Place): Boolean {
        if (!place.isNextToHips) {
            return true
        }
        val isOdd = place.x % 2 != 0
        return if (joint in ARMS) {
            isOdd && place !in placesOfHips
        } else {
            !isOdd && place !in placesOfArms
        }
    }

    /** Returns the [place] first, then the closest ones. Limbs are moved away from each other. */
    private fun neighbours(place: Place, joint: Int): Sequence<Place> {
        val (x, y, z) = place
        val side = BodySide.of(joint)?.sign?.toInt() ?: if (x < 0) -1 else 1
        return sequenceOf(place) +
            sequenceOf(1, 2).flatMap { distance ->
                sequenceOf(
                    Place(x + side * distance, y, z),
                    Place(x, y + distance, z),
                    Place(x, y - distance, z),
                    Place(x, y, z + distance),
                    Place(x, y, z - distance),
                    Place(x - side * distance, y, z),
                )
            }
    }

    private fun WornModel.place(point: Int): Place = Place(x[point], y[point], z[point])

    private companion object {
        /** Where the arms of a player can touch the legs. */
        val HIPS_X = 8..36
        val HIPS_Y = -125..-75

        /** Everything that moves with an arm, also the joints that the client turns it around. */
        val ARMS =
            BodySide.entries.flatMap { it.arm }.toSet() +
                setOf(Joints.RIGHT_HAND, Joints.SHIELD, Joints.LARGE_SHIELD)
    }
}
