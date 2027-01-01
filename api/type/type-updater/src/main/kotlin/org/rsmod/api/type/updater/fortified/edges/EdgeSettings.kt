package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.game.type.obj.Wearpos

/**
 * The numbers that decide how much metal there is. Lists have one number each for one, two and
 * three plates.
 */
internal object EdgeSettings {
    const val MOST_PLATES: Int = 3

    /** How much of the visible armor is metal. */
    private val SHARE = listOf(0.09, 0.18, 0.30)

    /** Helmets get less: the face and the crest are still the first thing that one sees. */
    private const val SHARE_ON_HEAD = 0.65

    /** With less than this part of the share, some bands of the next plate come early. */
    val ENOUGH: List<Double> = listOf(0.6, 0.72, 0.85)

    /** How much wider a band is with its own plate, with the next one, and with the last one. */
    val GROWTH: List<Double> = listOf(1.0, 1.12, 1.25)

    /**
     * The end of [WIDTH_LIMITS] for a body or legs that would have too little metal otherwise. Not
     * for armor with few edges, which has [WIDTH_WITH_FEW_EDGES], and not for famous pieces.
     */
    val WIDEST_IF_SCARCE: List<Double> = listOf(1.3, 1.45, 1.6)

    /** How much wider all bands are on armor with only two or three edges. */
    val WIDTH_WITH_FEW_EDGES: List<Double> = listOf(0.75, 1.1, 1.6)

    /** How wide a band is compared to what its rule says, for all other armor. */
    val WIDTH_LIMITS: ClosedRange<Double> = 0.7..1.3

    /** The same for pieces with edges that are all known already. */
    val WIDTH_LIMITS_IF_FAMOUS: ClosedRange<Double> = 0.9..1.1

    /** Edges are divided into parts that are not longer than this. */
    const val LONGEST_CELL: Double = 3.5

    /** How far metal stands out of the armor. */
    const val HEIGHT: Double = 1.9

    /** Bands that would be narrower than this are left out. */
    const val NARROWEST: Double = 2.9

    /** Metal that is not wider than this at some point ends there. */
    const val NO_WIDTH: Double = 1.2

    /** How many faces can be added to one piece. A rougher rim is used before there are more. */
    const val MOST_FACES: Int = 500

    /** With more faces than this, the smallest bands of the last plate are left out. */
    const val MOST_FACES_WITH_ROUGH_RIM: Int = 600

    /** The height of a belt that goes around an emblem. */
    const val BELT_AROUND_EMBLEM: Double = 6.0

    /** With less metal than this on three plates, the colours of the armor are not looked at. */
    const val SCARCE_SHARE: Double = 0.025

    /** A rougher rim is better than too many faces, so these are tried one after another. */
    val PRECISION: List<Precision> =
        listOf(Precision(0.45, 0.975), Precision(0.7, 0.95), Precision(1.0, 0.92))

    /** See [PointRemover] for the numbers. */
    data class Precision(val bend: Double, val tilt: Double)

    fun share(plates: Int, wearpos: Wearpos): Double =
        SHARE[plates - 1] * if (wearpos == Wearpos.Hat) SHARE_ON_HEAD else 1.0

    /** With less than this, the large areas in a strong colour get metal as well. */
    fun lowestShare(plates: Int): Double = 0.5 * SHARE[plates - 1]
}

/**
 * Parts of the body that share their bands. Two bands that are too close to each other look like
 * bandages, so then only the larger one is made.
 *
 * @property apart how far apart bands have to be.
 * @property shortest how long a band has to be.
 * @property rank if there is not enough metal then bands with the lowest one come first.
 */
internal enum class BandZone(val apart: Double, val shortest: Double, val rank: Int) {
    Shoulder(apart = 7.0, shortest = 10.0, rank = 0),
    Arm(apart = 10.0, shortest = 10.0, rank = 1),
    Knee(apart = 9.0, shortest = 11.0, rank = 0),
    Hip(apart = 8.0, shortest = 18.0, rank = 1),
    Body(apart = 9.0, shortest = 16.0, rank = 2),
    Shin(apart = 9.0, shortest = 8.0, rank = 2),
    Foot(apart = 13.0, shortest = 8.0, rank = 2),
    Head(apart = 13.0, shortest = 8.0, rank = 2),

    /** Straps, belts and everything else that is not on a joint. */
    Detail(apart = 8.0, shortest = 8.0, rank = 2);

    companion object {
        fun of(part: BodyPart): BandZone =
            when (part) {
                BodyPart.Shoulder -> Shoulder
                BodyPart.Upper,
                BodyPart.Elbow,
                BodyPart.Fore,
                BodyPart.Hand -> Arm
                BodyPart.Knee -> Knee
                BodyPart.Hip,
                BodyPart.Thigh -> Hip
                BodyPart.Belt,
                BodyPart.Torso -> Body
                BodyPart.Toe,
                BodyPart.Heel -> Foot
                BodyPart.Shin -> Shin
                BodyPart.Neck,
                BodyPart.Head -> Head
            }
    }
}
