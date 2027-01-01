package org.rsmod.api.type.updater.fortified

/**
 * A model that is drawn on players, in the same form for every format that the client reads. Parts
 * that a file can leave out are filled in with what the client uses instead, so two models that
 * look the same to the client are equal here.
 *
 * @property x the points, where negative numbers are to the right of the player.
 * @property y the heights, where negative numbers are up.
 * @property z the depths, where negative numbers are to the front of the player.
 * @property labels the joint that each point follows in animations.
 * @property weights pairs of a bone and a weight for each point, or empty if there are none at all.
 * @property a the first corner of each face. The second and third one are in [b] and [c].
 * @property renderTypes `0` for faces that are lit smoothly, `1` for flat ones.
 * @property alphas how transparent each face is. (`0` for solid, `254` and `255` are not drawn)
 * @property biases moves faces closer for clients that check the depth.
 * @property textures the texture of each face, or [NONE].
 * @property textureFrames the index in [frames] of each face, or [NONE] if the texture is put on
 *   the three corners of the face itself.
 */
public class WornModel(
    public val x: IntArray,
    public val y: IntArray,
    public val z: IntArray,
    public val labels: IntArray,
    public val weights: List<List<Int>>,
    public val a: IntArray,
    public val b: IntArray,
    public val c: IntArray,
    public val colours: IntArray,
    public val renderTypes: IntArray,
    public val priorities: IntArray,
    public val alphas: IntArray,
    public val faceLabels: IntArray,
    public val biases: IntArray,
    public val textures: IntArray,
    public val textureFrames: IntArray,
    public val frames: List<TextureFrame>,
) {
    public val pointCount: Int
        get() = x.size

    public val faceCount: Int
        get() = a.size

    private val pointArrays = listOf(x, y, z, labels)

    private val faceArrays =
        listOf(
            a,
            b,
            c,
            colours,
            renderTypes,
            priorities,
            alphas,
            faceLabels,
            biases,
            textures,
            textureFrames,
        )

    init {
        require(pointArrays.all { it.size == pointCount }) { "Every point needs all its parts." }
        require(faceArrays.all { it.size == faceCount }) { "Every face needs all its parts." }
        require(weights.isEmpty() || weights.size == pointCount) { "Every point needs weights." }
    }

    /** Returns this model moved by [height]. */
    public fun movedBy(height: Int): WornModel =
        if (height == 0) this else copy(y = IntArray(pointCount) { y[it] + height })

    /** Returns this model with its points at other places. */
    internal fun withPoints(x: IntArray, y: IntArray, z: IntArray): WornModel =
        copy(x = x, y = y, z = z)

    public fun withPriorities(transform: (Int) -> Int): WornModel =
        copy(priorities = IntArray(faceCount) { transform(priorities[it]) })

    private fun copy(
        x: IntArray = this.x,
        y: IntArray = this.y,
        z: IntArray = this.z,
        priorities: IntArray = this.priorities,
    ): WornModel =
        WornModel(
            x = x,
            y = y,
            z = z,
            labels = labels,
            weights = weights,
            a = a,
            b = b,
            c = c,
            colours = colours,
            renderTypes = renderTypes,
            priorities = priorities,
            alphas = alphas,
            faceLabels = faceLabels,
            biases = biases,
            textures = textures,
            textureFrames = textureFrames,
            frames = frames,
        )

    override fun equals(other: Any?): Boolean =
        other is WornModel &&
            pointArrays.zip(other.pointArrays).all { (own, its) -> own.contentEquals(its) } &&
            faceArrays.zip(other.faceArrays).all { (own, its) -> own.contentEquals(its) } &&
            weights == other.weights &&
            frames == other.frames

    override fun hashCode(): Int =
        (pointArrays + faceArrays).fold(frames.hashCode()) { hash, array ->
            31 * hash + array.contentHashCode()
        }

    override fun toString(): String =
        "WornModel(points=$pointCount, faces=$faceCount, frames=${frames.size})"

    public companion object {
        public const val NONE: Int = -1

        /** Returns one model with the points and faces of all [models], in the same order. */
        public fun merge(models: List<WornModel>): WornModel {
            val firstPoints = models.runningFold(0) { sum, model -> sum + model.pointCount }
            val firstFrames = models.runningFold(0) { sum, model -> sum + model.frames.size }

            fun all(part: (WornModel) -> IntArray): IntArray =
                IntArray(models.sumOf { part(it).size }).also { all ->
                    models.fold(0) { start, model ->
                        part(model).copyInto(all, start)
                        start + part(model).size
                    }
                }

            fun moved(firsts: List<Int>, part: (WornModel) -> IntArray): IntArray =
                models
                    .flatMapIndexed { index, model ->
                        part(model).map { if (it == NONE) NONE else it + firsts[index] }
                    }
                    .toIntArray()

            val hasWeights = models.any { it.weights.isNotEmpty() }
            return WornModel(
                x = all { it.x },
                y = all { it.y },
                z = all { it.z },
                labels = all { it.labels },
                weights =
                    if (hasWeights) {
                        models.flatMap {
                            it.weights.ifEmpty { List(it.pointCount) { emptyList() } }
                        }
                    } else {
                        emptyList()
                    },
                a = moved(firstPoints) { it.a },
                b = moved(firstPoints) { it.b },
                c = moved(firstPoints) { it.c },
                colours = all { it.colours },
                renderTypes = all { it.renderTypes },
                priorities = all { it.priorities },
                alphas = all { it.alphas },
                faceLabels = all { it.faceLabels },
                biases = all { it.biases },
                textures = all { it.textures },
                textureFrames = moved(firstFrames) { it.textureFrames },
                frames =
                    models.flatMapIndexed { index, model ->
                        model.frames.map { it.movedBy(firstPoints[index]) }
                    },
            )
        }
    }
}

/**
 * Three points that say how a texture lies on faces: its top left corner is at [origin], its top
 * right corner at [right], and its bottom left corner at [down].
 */
public data class TextureFrame(val origin: Int, val right: Int, val down: Int) {
    internal fun movedBy(points: Int): TextureFrame =
        TextureFrame(origin + points, right + points, down + points)
}
