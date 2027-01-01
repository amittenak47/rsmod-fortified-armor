package org.rsmod.api.type.updater.fortified.edges

/**
 * Armor with metal that stands out of it. All numbers are whole now, like in a model.
 *
 * @property labels the joint of each point.
 */
internal class RaisedArmor(
    val points: List<GridPoint>,
    val labels: List<Int>,
    val faces: List<Face>,
) {
    data class GridPoint(val x: Int, val y: Int, val z: Int)

    /**
     * @property source the face of the armor that this was made from.
     * @property isMetal if it is not one of the faces of the armor anymore.
     * @property isSmooth if the light on it is blended. Metal is smooth, but its sides are not.
     * @property priority the client draws faces with a higher one later.
     */
    class Face(
        val a: Int,
        val b: Int,
        val c: Int,
        val source: Int,
        val isMetal: Boolean,
        val isSmooth: Boolean,
        val priority: Int,
        val alpha: Int,
    ) {
        /** If this is the slope between the metal and the armor. */
        val isSide: Boolean
            get() = isMetal && !isSmooth
    }
}
