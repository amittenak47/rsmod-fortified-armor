package org.rsmod.api.type.updater.fortified.edges

import org.rsmod.api.type.updater.fortified.JointPlaces
import org.rsmod.api.type.updater.fortified.Paint
import org.rsmod.api.type.updater.fortified.PlateShapes
import org.rsmod.api.type.updater.fortified.TextureFrame
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornModelDecoder
import org.rsmod.api.type.updater.fortified.edges.RaisedArmor.GridPoint
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.Wearpos

/** Makes the worn models of armor with metal edges. They replace the ones of the armor. */
internal object FinishedArmor {
    /** The client does not draw these faces, but it does use their points. */
    private const val HIDDEN_ALPHA = 255

    /**
     * Returns the armor with each number of plates, or `null` if it has no place for metal.
     *
     * @param armor all worn models as one, at the height where the client draws them.
     */
    fun create(
        armor: WornModel,
        wearpos: Wearpos,
        style: ArmorStyle,
        hint: EdgeHint?,
        counts: IntRange,
        places: JointPlaces,
    ): List<WornModel>? {
        // No worn armor has weights, and it is not known how new points should follow them.
        if (armor.weights.isNotEmpty()) return null
        val edges =
            ReinforcedEdges(armor, wearpos, style, hint) {
                AddedPoints.NextTo(places.Taken(listOf(armor)))
            }
        return counts.map { plates ->
            val result = edges.create(plates) ?: return null
            if (result.armor.faces.none { it.isMetal }) return null
            create(result.armor, armor)
        }
    }

    private fun create(raised: RaisedArmor, armor: WornModel): WornModel {
        val faces = raised.faces
        val points = ArrayList(raised.points)
        val labels = ArrayList(raised.labels)

        fun addPoint(place: GridPoint, label: Int): Int {
            points += place
            labels += label
            return points.lastIndex
        }

        // Some armor has a texture of its own, and the points that say how it lies on a face.
        val usedFrames =
            faces
                .filter { !it.isMetal && armor.textures[it.source] != WornModel.NONE }
                .map { armor.textureFrames[it.source] }
                .filter { it != WornModel.NONE }
                .distinct()
                .sorted()
        val frames =
            usedFrames.map { frame ->
                val (origin, right, down) =
                    armor.frames[frame]
                        .run { listOf(origin, right, down) }
                        .map { point -> addPoint(armor.place(point), armor.labels[point]) }
                TextureFrame(origin, right, down)
            }

        val hidden = missingPivots(raised, armor).map { (place, label) -> addPoint(place, label) }
        val hiddenFaces = hidden.chunked(3) { (it + it + it).take(3) }

        fun <T> perFace(hiddenValue: T, value: (RaisedArmor.Face) -> T): List<T> =
            faces.map(value) + List(hiddenFaces.size) { hiddenValue }

        fun own(values: IntArray): IntArray = perFace(0) { values[it.source] }.toIntArray()

        return WornModel(
            x = IntArray(points.size) { points[it].x },
            y = IntArray(points.size) { points[it].y },
            z = IntArray(points.size) { points[it].z },
            labels = labels.toIntArray(),
            weights = emptyList(),
            a = (faces.map { it.a } + hiddenFaces.map { it[0] }).toIntArray(),
            b = (faces.map { it.b } + hiddenFaces.map { it[1] }).toIntArray(),
            c = (faces.map { it.c } + hiddenFaces.map { it[2] }).toIntArray(),
            // The client only looks at the texture of metal.
            colours =
                perFace(WornModelDecoder.WHITE) {
                        if (it.isMetal) WornModelDecoder.WHITE else armor.colours[it.source]
                    }
                    .toIntArray(),
            renderTypes = perFace(1) { if (it.isSmooth) 0 else 1 }.toIntArray(),
            priorities = perFace(armor.priorities.first()) { it.priority }.toIntArray(),
            alphas = perFace(HIDDEN_ALPHA) { it.alpha }.toIntArray(),
            faceLabels = own(armor.faceLabels),
            biases = own(armor.biases),
            textures =
                perFace(WornModel.NONE) {
                        when {
                            // The sides are light metal, or have the colour of an enchantment.
                            it.isSide -> Paint.textureOf(Paint.Studs)
                            it.isMetal -> Paint.textureOf(Paint.Metal)
                            else -> armor.textures[it.source]
                        }
                    }
                    .toIntArray(),
            textureFrames =
                perFace(WornModel.NONE) {
                        if (it.isMetal) WornModel.NONE
                        else usedFrames.indexOf(armor.textureFrames[it.source])
                    }
                    .toIntArray(),
            frames = frames,
        )
    }

    /**
     * Metal can take the place of points that the client turns parts of the body around. They have
     * to be somewhere in the model or the arms and legs would bend at another place.
     */
    private fun missingPivots(raised: RaisedArmor, armor: WornModel): List<Pair<GridPoint, Int>> {
        val joints = LinkedHashMap<GridPoint, Int>()
        for (face in 0 until armor.faceCount) {
            for (point in listOf(armor.a[face], armor.b[face], armor.c[face])) {
                joints.putIfAbsent(armor.place(point), armor.labels[point])
            }
        }
        for (frame in armor.frames) {
            for (point in listOf(frame.origin, frame.right, frame.down)) {
                joints.putIfAbsent(armor.place(point), armor.labels[point])
            }
        }
        val kept =
            raised.faces
                .flatMap { listOf(it.a, it.b, it.c) }
                .map { raised.points[it] to raised.labels[it] }
                .toSet()
        return joints.toList().filter { it.second in PlateShapes.PIVOTS && it !in kept }
    }

    private fun WornModel.place(point: Int) = GridPoint(x[point], y[point], z[point])
}
