package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import kotlin.math.max
import org.rsmod.api.type.updater.fortified.PlateMath
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.game.type.obj.Wearpos

/**
 * Threads next to each other on a face. Every corner has a value, and there is a thread wherever
 * that is [first] plus any number of [gap]s.
 *
 * @property surface the part of the armor. A thread only goes on from one face to another there.
 * @property around the number of threads on something round, where the last one is next to the
 *   first one again.
 */
internal class Threads(
    val surface: String,
    val values: List<Double>,
    val gap: Double,
    val first: Double,
    val around: Int? = null,
)

/**
 * Decides where the threads of metal fabric run. On robes they go straight down and spread out with
 * the folds, and there are only a few of them. Dragonhide without scales of its own, like the back
 * of a body, gets threads in the form of scales.
 *
 * @param layers how many pieces of fabric there are on the armor. Each one puts the threads closer
 *   together.
 * @param middle the middle of all faces.
 */
internal class FabricPattern(
    private val wearpos: Wearpos,
    private val layers: Int,
    private val isRobe: Boolean,
    private val isDragonhide: Boolean,
    private val hasScalesInFront: Boolean,
    private val armsIn: Double,
    private val isSkirt: Boolean,
    private val middle: Vec,
) {
    private val gap = (if (isRobe) ROBE_GAPS else HIDE_GAPS)[layers - 1]
    private val gapAround = (if (isRobe) ROBE_GAPS_AROUND else HIDE_GAPS)[layers - 1]

    fun threads(face: ClothFace): List<Threads> =
        when {
            face.isLevel -> emptyList()
            wearpos == Wearpos.Torso -> torso(face)
            wearpos == Wearpos.Legs -> legs(face)
            wearpos == Wearpos.Hands -> hands(face)
            wearpos == Wearpos.Feet -> feet(face)
            wearpos == Wearpos.Hat -> listOfNotNull(around(face, HEAD))
            else -> shield(face)
        }

    private fun torso(face: ClothFace): List<Threads> =
        when {
            face.isOnArm && face.isFrontOrBack ->
                straight(face, hasMiddle = isRobe || layers == 2) {
                    // Arms are not held straight down.
                    abs(it.x) + armsIn - ARM_X - 0.13 * (it.y + 130).coerceIn(-20.0, 30.0)
                }
            face.isOnArm ->
                if (isRobe && layers < 3) {
                    emptyList()
                } else {
                    straight(face, hasMiddle = isRobe || layers == 2) { it.z - 1 }
                }
            !isDragonhide -> straight(face) { if (face.isFrontOrBack) it.x else it.z }
            // Most fronts have scales of their own.
            face.isFrontOrBack && (face.normal.z > 0 || !hasScalesInFront) -> scales(face, BACK)
            else -> emptyList()
        }

    private fun legs(face: ClothFace): List<Threads> =
        when {
            isSkirt -> listOfNotNull(around(face, SKIRT))
            isDragonhide -> emptyList()
            else -> listOfNotNull(around(face, leg(face.side)))
        }

    private fun hands(face: ClothFace): List<Threads> {
        val wrist = wrist(face.side)
        if (!isDragonhide) {
            return listOfNotNull(around(face, wrist))
        }
        val angles = angles(face, wrist) ?: return emptyList()
        val count = FEWEST_AROUND + layers
        val degrees = 360.0 / count
        return listOf(-1, 1).map { direction ->
            Threads(
                surface = "${wrist.name} $direction",
                values =
                    angles.zip(face.corners) { angle, corner ->
                        angle + direction * (corner.y - WRIST_Y) * degrees / WRIST_SCALE
                    },
                gap = degrees,
                first = 0.0,
                around = count,
            )
        }
    }

    private fun feet(face: ClothFace): List<Threads> =
        when {
            face.isFrontOrBack ->
                straight(face, hasMiddle = isRobe || layers == 2) { abs(it.x) - 9 }
            isRobe && layers == 1 -> emptyList()
            isRobe -> straight(face, hasMiddle = true, SMALL_GAPS[layers - 1]) { it.z }
            else -> straight(face) { it.z }
        }

    /** Most shields are held so that they look to the side, and some look to the front. */
    private fun shield(face: ClothFace): List<Threads> =
        straight(face, hasMiddle = true, if (isRobe) SMALL_GAPS[layers - 1] else gap) {
            // Some are so small that there would be nothing in other places.
            if (face.isFrontOrBack) it.x - middle.x else it.z - middle.z
        }

    private fun straight(
        face: ClothFace,
        // Two layers have a thread in the middle, so that they look different from one.
        hasMiddle: Boolean = layers == 2,
        gap: Double = this.gap,
        value: (Vec) -> Double,
    ): List<Threads> {
        val view =
            if (face.isFrontOrBack) {
                if (face.normal.z < 0) "front" else "back"
            } else {
                if (face.normal.x < 0) "right" else "left"
            }
        val part = if (face.isOnArm || wearpos == Wearpos.Feet) "${face.side}" else "middle"
        return listOf(
            Threads(
                surface = "$part $view",
                values = face.corners.map(value),
                gap = gap,
                first = if (hasMiddle) 0.0 else gap / 2,
            )
        )
    }

    /** Lines that cross each other, which leaves the shape of long scales between them. */
    private fun scales(face: ClothFace, size: ScaleSize): List<Threads> =
        listOf(-1, 1).map { direction ->
            Threads(
                surface = "scales ${if (face.normal.z < 0) "front" else "back"} $direction",
                values =
                    face.corners.map {
                        it.x + direction * (it.y - size.top) * size.width / size.height
                    },
                gap = size.width,
                first = 0.0,
            )
        }

    private fun around(face: ClothFace, round: Round): Threads? {
        val angles = angles(face, round)
        if (angles == null) {
            // The end of something round, like the top of a hat.
            val values = face.corners.map { it.x }
            return Threads("${round.name} end", values, gap, first = 0.0)
        }
        val count =
            max(FEWEST_AROUND + layers, PlateMath.round(2 * Math.PI * round.radius / gapAround))
        val degrees = 360.0 / count
        val first = if (layers == 2) 0.0 else degrees / 2
        return Threads(round.name, angles, degrees, first, around = count)
    }

    /** Returns where the corners are around the middle, in degrees, or `null` if they are on it. */
    private fun angles(face: ClothFace, round: Round): List<Double>? {
        val places =
            face.corners.map {
                val x = (it.x - round.x(it.y)) / round.scaleX
                val z = (it.z - round.z(it.y)) / round.scaleZ
                Vec(x, 0.0, -z).unit()
            }
        val sum = places.reduce(Vec::plus)
        val middle = degrees(sum)
        val angles =
            places.map { place ->
                val angle = degrees(place) - middle
                middle + ((angle + 180) % 360 + 360) % 360 - 180
            }
        return angles.takeIf { it.max() - it.min() <= 150 }
    }

    private fun degrees(place: Vec): Double =
        PlateMath.angle(place.x, place.z) / PlateMath.RADIANS_PER_DEGREE

    /** Something that threads go around, with its middle at every height. */
    private class Round(
        val name: String,
        val radius: Double,
        val scaleX: Double = 1.0,
        val scaleZ: Double = 1.0,
        val x: (Double) -> Double = { 0.0 },
        val z: (Double) -> Double = { 0.0 },
    )

    private class ScaleSize(val width: Double, val height: Double, val top: Double)

    private fun leg(side: Double) = Round("leg $side", radius = 8.0, x = { side * 8.5 })

    private fun wrist(side: Double) =
        Round(
            name = "wrist $side",
            radius = 4.5,
            x = { side * (29 - armsIn + 0.18 * (it + 103)) },
            z = { 1.0 },
        )

    private companion object {
        val HIDE_GAPS = listOf(13.0, 9.5, 7.0)

        /** Two layers have the same threads as one, and another one in the middle. */
        val ROBE_GAPS = listOf(27.0, 13.5, 14.0)
        /** For boots and shields that go with robes. */
        val SMALL_GAPS = listOf(27.0, 13.5, 8.0)
        val ROBE_GAPS_AROUND = listOf(27.0, 20.0, 14.0)

        val HEAD = Round("head", radius = 10.5, z = { -2.0 })

        /** A skirt is wider than it is deep. */
        val SKIRT = Round("skirt", 21.0, scaleZ = 0.75, z = { 2 + 0.05 * (it + 106) })

        /** The same size as most of the real scales on the front of a body. */
        val BACK = ScaleSize(width = 13.0, height = 27.0, top = -162.0)

        const val ARM_X = 28.5
        const val WRIST_Y = -116.0
        const val WRIST_SCALE = 17.0

        /** At least one more thread goes around something with every layer. */
        const val FEWEST_AROUND = 2
    }
}
