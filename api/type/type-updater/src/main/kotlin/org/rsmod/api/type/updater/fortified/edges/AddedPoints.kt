package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.JointPartners
import org.rsmod.api.type.updater.fortified.JointPlaces
import org.rsmod.api.type.updater.fortified.edges.RaisedArmor.GridPoint

/**
 * Has the last word on the joints and places of points that the armor itself does not have.
 *
 * There has to be a new one for each [RaisedArmor], as it can remember the points.
 */
internal interface AddedPoints {
    fun joint(joint: Int): Int

    fun isFree(point: GridPoint, joint: Int): Boolean

    fun add(point: GridPoint, joint: Int)

    /** Changes nothing, which is how the metal was designed. */
    object Anywhere : AddedPoints {
        override fun joint(joint: Int): Int = joint

        override fun isFree(point: GridPoint, joint: Int): Boolean = true

        override fun add(point: GridPoint, joint: Int) {}
    }

    /** Makes sure that the client can still move the player, see [JointPlaces]. */
    class NextTo(private val taken: JointPlaces.Taken) : AddedPoints {
        override fun joint(joint: Int): Int = JointPartners.of(joint)

        override fun isFree(point: GridPoint, joint: Int): Boolean =
            taken.isFree(point.toPlace(), joint)

        override fun add(point: GridPoint, joint: Int) {
            taken.add(point.toPlace(), joint)
        }

        private fun GridPoint.toPlace() = JointPlaces.Place(x, y, z)
    }
}
