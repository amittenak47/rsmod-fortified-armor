package org.rsmod.api.type.updater.fortified

import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.Wearpos

/** Decides what plates look like on a piece of armor. */
internal fun interface PlateShapes {
    /**
     * Returns the points and faces that are added to the armor, or `null` if nothing is drawn on
     * the armor itself. (e.g., for plates that orbit the player)
     *
     * This is called by several threads at once, but never with the same [Request.piece].
     */
    fun create(request: Request): PlateMesh?

    /**
     * @property piece the worn models, at the height where the client draws them.
     * @property plates the number of plates on the piece, from 1 to 3.
     */
    class Request(
        val piece: WornPiece,
        val sex: Sex,
        val wearpos: Wearpos,
        val style: ArmorStyle,
        val plates: Int,
    )

    enum class Sex {
        Man,
        Woman,
    }

    companion object {
        /**
         * The client turns parts of the body around the average place of all points with one of
         * these labels. Any plate that uses them would move that place, and the arms and legs of
         * the player would come loose.
         */
        val PIVOTS: Set<Int> =
            setOf(
                0,
                2,
                3,
                6,
                9,
                10,
                13,
                14,
                17,
                21,
                23,
                25,
                27,
                28,
                29,
                31,
                34,
                35,
                37,
                39,
                40,
                42,
                47,
                48,
                86,
            )
    }
}
