package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE

/**
 * A band of metal along an edge. Some of this changes while the bands are chosen.
 *
 * @property plate the band is there from this number of plates, or [NEVER].
 * @property sheets the numbers of the sheets that can become metal for this.
 * @property middle the average place of the band.
 * @property width the average width, before it is known how much metal there should be.
 * @property visible how much of the band is not behind some other part of the armor, from `0.0` to
 *   `1.0`.
 * @property part the part of the body that most of an edge is on.
 * @property side `-1` on the right of the player and `1` on the left. Bands that are made for the
 *   middle have `0`, but the ones on edges always have one of the other two.
 * @property outward the average direction that leads over the edge.
 * @property isMade if the armor has no edge here, see [BandDrawer].
 * @property isOverCloth if it is the edge of a bright tasset over dark cloth.
 * @property isLate if it never comes before its own plate.
 * @property isFirm if it also never steps back from something that it covers.
 */
internal class EdgeBand(
    var plate: Int,
    var zone: BandZone,
    val sheets: List<Int>,
    var cells: List<Cell>,
    val middle: Vec,
    val width: Double,
    var length: Double = cells.fold(0.0) { sum, cell -> sum + cell.length },
    val visible: Double = 1.0,
    var part: BodyPart? = null,
    val side: Int = 0,
    val outward: Vec = Vec.ZERO,
    val isMade: Boolean = false,
    val isOverCloth: Boolean = false,
    var isLate: Boolean = false,
    var isFirm: Boolean = false,
) {
    /**
     * A short and straight part of a band.
     *
     * @property fromLimit the band can not be wider than this at [from], as the armor ends there.
     */
    class Cell(
        val from: Vec,
        val to: Vec,
        val fromWidth: Double,
        val toWidth: Double,
        val fromLimit: Double = NO_LIMIT,
        val toLimit: Double = NO_LIMIT,
    ) {
        val middle: Vec = (from + to) / 2.0
        val length: Double = (to - from).length()
    }

    /** The same band on the other side of the body. */
    var twin: EdgeBand? = null

    /** Of bands that are too close to each other, the one with the highest score stays. */
    var score: Double = 0.0

    /** How much wider than its rule says it can get, if that is not decided by its place. */
    var widest: Double? = null

    /** If everything that hangs below the line stays as it is. */
    var isNeverBelow: Boolean = false

    /** The sheet that the edge belongs to, or [NONE] if there is no edge. */
    val sheet: Int
        get() = if (isMade) NONE else sheets.single()

    /** Sets how wide the band can be, compared to what its rule says. */
    fun limitWidth(scale: Double) {
        cells =
            cells.map {
                Cell(
                    from = it.from,
                    to = it.to,
                    fromWidth = it.fromWidth,
                    toWidth = it.toWidth,
                    fromLimit = scale * it.fromWidth,
                    toLimit = scale * it.toWidth,
                )
            }
    }

    companion object {
        const val NEVER: Int = 9

        /** So much for [widest] that only the limits of the cells count. */
        const val HAS_OWN_LIMIT: Double = 9.0
        private const val NO_LIMIT = 99.0

        /** Makes two bands the same one on both sides of the body. */
        fun pair(first: EdgeBand, second: EdgeBand): List<EdgeBand> {
            first.twin = second
            second.twin = first
            return listOf(first, second)
        }
    }
}
