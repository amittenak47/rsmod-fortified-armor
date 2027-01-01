package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornPiece
import org.rsmod.game.type.obj.Wearpos

/**
 * Everything about the surface of a piece that is the same for each number of plates: what touches
 * what, what is on the other side of the body, and what every face is.
 *
 * This never changes after it is made, so several threads can use it.
 *
 * @property reading how strictly the colours are looked at.
 * @param scales if the armor can be a hide with scales on it.
 */
internal class ArmorShape(
    val faces: ArmorFaces,
    val wearpos: Wearpos,
    val reading: Reading = Reading.Strict,
    scales: Scales = Scales.None,
) {
    /** How the colours of the armor are understood. Each one takes more for armor than the last. */
    enum class Reading {
        /** Everything in a strong colour is thought to be cloth or gold, which gets no metal. */
        Strict,

        /** Large areas in a strong colour are armor as well. */
        LargeAreas,

        /** Like [LargeAreas], and all that is no trim is one material. */
        WithoutTrims,

        /** Everything that is no skin is one material. */
        OneMaterial;

        /** If only folds divide the armor, and no colours. */
        val ignoresColours: Boolean
            get() = this == WithoutTrims || this == OneMaterial
    }

    enum class Scales {
        None,

        /** The armor has scales if there are enough of them. */
        Possible,
        Certain,
    }

    val sides: VisibleSides = faces.sides

    val parts: List<BodyPart> = faces.joints.map(::partOf)

    /** The face over each of the three edges of a face, or [NONE] at the end of the armor. */
    val neighbours: List<IntArray> = findNeighbours()

    /** The face at the same place on the other side of the body, or [NONE]. */
    val twins: IntArray = findTwins()

    /** The colour that covers the largest part of the armor. */
    val mainColour: Int

    /** For each scale that lies loose on a hide the face below it, and for others [NONE]. */
    val scaleOn: IntArray

    /** If this is a hide with many small scales. */
    val isScaled: Boolean

    val kinds: List<ArmorSurface.Kind>

    init {
        val own = FaceKinds(this)
        mainColour = own.main
        val canHaveScales = wearpos == Wearpos.Torso || wearpos == Wearpos.Legs
        val hide =
            if (scales == Scales.None || !canHaveScales) null
            else ScaledHide.find(this, own.kinds, isCertain = scales == Scales.Certain)
        isScaled = hide != null
        scaleOn = hide?.scaleOn ?: IntArray(faces.count) { NONE }
        kinds = hide?.kinds ?: own.kinds
    }

    /** Many points all over the armor, see [Samples]. */
    val samples: Samples by lazy { createSamples() }

    /** Returns `-1.0` for faces on the right of the player, and otherwise `1.0`. */
    fun side(face: Int): Double = if (faces.middles[face].x < 0) -1.0 else 1.0

    /** Returns how wide a patch is, if it is thought of as a strip. */
    fun widthOf(patch: ArmorFaces.Patch): Double {
        var border = 0.0
        for (face in patch.faces) {
            val corners = faces.placesOf[face].map(faces.places::get)
            for ((i, other) in neighbours[face].withIndex()) {
                if (other != NONE && faces.patchOf[other] == patch.id) continue
                border += (corners[i] - corners[(i + 1) % 3]).length()
            }
        }
        return 2 * patch.area / border.coerceAtLeast(TINY)
    }

    private fun partOf(joint: Int): BodyPart =
        when (wearpos) {
            Wearpos.Hat -> if (joint in BodyPart.Neck.joints) BodyPart.Neck else BodyPart.Head
            else -> BodyPart.of(joint)
        }

    private fun findNeighbours(): List<IntArray> {
        val byEdge = HashMap<Pair<Int, Int>, MutableList<Int>>()
        faces.placesOf.forEachIndexed { face, corners ->
            for (i in 0..2) {
                byEdge.getOrPut(corners[i] to corners[(i + 1) % 3], ::ArrayList) += face
            }
        }
        return faces.placesOf.mapIndexed { face, corners ->
            IntArray(3) { i ->
                val normal = faces.normals[face]
                val others = byEdge[corners[(i + 1) % 3] to corners[i]].orEmpty()
                val closest =
                    others
                        .filter { it != face && faces.areas[it] > 0 }
                        .maxWithOrNull(
                            compareBy<Int> { (normal dot faces.normals[it]).comparable() }
                                .thenByDescending { it }
                        )
                // Faces that fold back completely are on the other side of the sheet.
                closest?.takeIf { normal dot faces.normals[it] > -0.8 } ?: NONE
            }
        }
    }

    private fun findTwins(): IntArray {
        fun row(face: Int) = EdgeMath.nearest(faces.middles[face].y / 4)
        fun column(face: Int) = EdgeMath.nearest(faces.middles[face].z / 4)
        val byPlace = (0 until faces.count).groupBy { row(it) to column(it) }
        return IntArray(faces.count) { face ->
            val nearby =
                (-1..1).flatMap { down ->
                    (-1..1).flatMap { across ->
                        byPlace[row(face) + down to column(face) + across].orEmpty()
                    }
                }
            nearby
                .filter { isTwin(face, it) }
                .minByOrNull {
                    val apart = faces.middles[it].mirrored() - faces.middles[face]
                    abs(apart.x) + abs(apart.y) + abs(apart.z)
                } ?: NONE
        }
    }

    private fun isTwin(face: Int, other: Int): Boolean {
        val area = faces.areas[face]
        return other != face &&
            faces.areas[other] > 0 &&
            abs(faces.areas[other] - area) <= 0.25 * area + 2 &&
            abs(faces.middles[other].x + faces.middles[face].x) < 2.5 &&
            (faces.normals[other] dot faces.normals[face].mirrored()) > 0.85 &&
            hueDistance(faces.hue(face), faces.hue(other)) <= 2 &&
            abs(faces.saturation(face) - faces.saturation(other)) <= 1
    }

    /**
     * Points that are spread evenly over all faces.
     *
     * @property faces the face that each point is on.
     * @property weights how much of the visible armor each point stands for.
     */
    class Samples(val points: List<Vec>, val faces: IntArray, val weights: DoubleArray)

    private fun createSamples(): Samples {
        val points = ArrayList<Vec>()
        val owners = ArrayList<Int>()
        val areas = ArrayList<Double>()
        for ((face, corners) in faces.placesOf.withIndex()) {
            val area = faces.areas[face]
            if (area <= 0 || faces.model.alphas[face] >= WornPiece.FIRST_HIDDEN_ALPHA) continue
            val (a, b, c) = corners.map(faces.places::get)
            val rows = ceil(sqrt(2 * area) / SAMPLE_STEP).toInt().coerceAtLeast(1)
            val places = ArrayList<Vec>()
            fun add(row: Int, column: Int, offset: Double) {
                val toB = (row + offset) / rows
                val toC = (column + offset) / rows
                places += a + (b - a) * toB + (c - a) * toC
            }
            for (row in 0 until rows) {
                for (column in 0 until rows - row) {
                    add(row, column, offset = 1.0 / 3)
                    if (row + column < rows - 1) add(row, column, offset = 2.0 / 3)
                }
            }
            points += places
            repeat(places.size) {
                owners += face
                areas += area / places.size
            }
        }
        val seen = sides.seen(points, owners.map(faces.normals::get))
        val weights = DoubleArray(points.size) { areas[it] * seen[it] }
        return Samples(points, owners.toIntArray(), weights)
    }

    /** A place where a line first meets the armor. */
    class Hit(val face: Int, val place: Vec)

    /** Returns the first face that a line [from] a point meets in this [direction]. */
    fun hit(from: Vec, direction: Vec): Hit? {
        var closest = NONE
        var shortest = Double.MAX_VALUE
        for (face in 0 until faces.count) {
            val isVisible =
                (faces.normals[face] fusedDotFromY direction) < 0 &&
                    faces.model.alphas[face] < WornPiece.FIRST_HIDDEN_ALPHA &&
                    scaleOn[face] == NONE
            if (!isVisible) continue
            val crossing = crossing(face, from, direction) ?: continue
            val isInside =
                crossing.toB >= -MARGIN &&
                    crossing.toC >= -MARGIN &&
                    crossing.toB + crossing.toC <= 1 + MARGIN
            if (isInside && crossing.distance > 0 && crossing.distance < shortest) {
                closest = face
                shortest = crossing.distance
            }
        }
        return if (closest == NONE) null else Hit(closest, from + direction * shortest)
    }

    /**
     * Where a line meets the plane of a face.
     *
     * @property toB how far it is from the first corner to the second one.
     * @property toC how far it is from the first corner to the last one.
     */
    class Crossing(val toB: Double, val toC: Double, val distance: Double)

    fun crossing(face: Int, from: Vec, direction: Vec): Crossing? {
        val (a, b, c) = faces.placesOf[face].map(faces.places::get)
        val toB = b - a
        val toC = c - a
        val side = direction cross toC
        val size = toB dot side
        if (abs(size) <= TINY) return null
        val offset = from - a
        val turned = offset cross toB
        return Crossing(
            toB = (offset dot side) / size,
            toC = (turned fusedDotFromY direction) / size,
            distance = (toC dot turned) / size,
        )
    }

    companion object {
        const val NONE: Int = -1

        private const val MARGIN = 1e-6
        private const val SAMPLE_STEP = 1.6

        /** Hues are on a circle, where the last one is next to the first one. */
        fun hueDistance(first: Int, second: Int): Int =
            abs(first - second).let { minOf(it, 64 - it) }
    }
}
