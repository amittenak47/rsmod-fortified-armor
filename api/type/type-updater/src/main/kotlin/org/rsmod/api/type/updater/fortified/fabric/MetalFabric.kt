package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.JointPlaces
import org.rsmod.api.type.updater.fortified.PlateShapes
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornPiece
import org.rsmod.game.type.obj.Wearpos

/**
 * Creates the threads of metal fabric on ranged and magic armor.
 *
 * Nothing is glued on the armor. Every face that a thread runs over is there a second time, with
 * the texture of that thread, and the rest of the face is see-through. Both are always at the same
 * depth, and the client draws the one that comes last on top.
 */
internal class MetalFabric(private val places: JointPlaces) {
    /**
     * @property models the worn models of the armor, at the height where the client draws them.
     * @property cloth what [ClothColours] found.
     * @property layers the number of pieces of fabric on the armor, from 1 to 3.
     */
    class Request(
        val models: List<WornModel>,
        val sex: PlateShapes.Sex,
        val wearpos: Wearpos,
        val isRobe: Boolean,
        val isDragonhide: Boolean,
        val layers: Int,
        val cloth: Set<Int>,
    )

    /** Returns a model with the threads, or `null` if there is no place for any. */
    fun create(request: Request): WornModel? {
        val visible =
            request.models.flatMap { model ->
                (0 until model.faceCount)
                    .filter { model.alphas[it] < WornPiece.FIRST_HIDDEN_ALPHA }
                    .map { ClothFace(model, it) }
            }
        val cloth = visible.filter { ClothColours.code(it.model, it.index) in request.cloth }
        val hasScales = !request.isRobe && request.wearpos in SCALED
        val scales = if (hasScales) Scale.findAll(cloth) else emptyList()
        val labels = FrameLabels(request.models, request.wearpos)
        val frames = FRAMES.getValue(request.wearpos)
        val builder = FabricBuilder(request.models, places.Taken(request.models), labels, frames)
        if (request.isDragonhide && request.wearpos == Wearpos.LeftHand) {
            val onShield = ShieldScale.findAll(visible)
            onShield.forEachIndexed { index, it -> builder.addScale(it, request.layers, index) }
            if (onShield.isNotEmpty()) {
                return builder.build()
            }
        }
        scales.forEachIndexed { index, scale -> builder.addScale(scale, request.layers, index) }

        val onScales = scales.flatMapTo(HashSet()) { it.faces }
        val crossings = crossings(request, cloth.filter { it !in onScales }, scales)
        for ((line, phase) in lines(crossings, builder.freeFrames)) {
            builder.addThread(line, THREAD_WIDTH, phase)
        }
        return builder.build()
    }

    /** Everything that one thread runs over, and when the light does that. */
    private class Thread(val crossings: List<Crossing>, val phase: Double)

    private fun crossings(
        request: Request,
        faces: List<ClothFace>,
        scales: List<Scale>,
    ): List<Thread> {
        val corners = faces.flatMap { it.corners }
        val pattern =
            FabricPattern(
                wearpos = request.wearpos,
                layers = request.layers,
                isRobe = request.isRobe,
                isDragonhide = scales.isNotEmpty() || request.isDragonhide && !request.isRobe,
                hasScalesInFront = scales.count { it.isInFront } >= Scale.SMALLEST_COUNT,
                armsIn = if (request.sex == PlateShapes.Sex.Woman) ARMS_OF_WOMEN else 0.0,
                isSkirt = request.models.maxOf { it.x.max() } > WIDEST_LEG,
                middle = if (corners.isEmpty()) Vec.ZERO else Vec.middle(*corners.toTypedArray()),
            )
        val threads = LinkedHashMap<Pair<String, Int>, ArrayList<Crossing>>()
        val around = HashMap<String, Int>()
        for (face in faces) {
            for (group in pattern.threads(face)) {
                group.around?.let { around[group.surface] = it }
                val first = kotlin.math.floor((group.values.min() - group.first) / group.gap)
                val last = kotlin.math.ceil((group.values.max() - group.first) / group.gap)
                for (number in first.toInt()..last.toInt()) {
                    val value = group.first + number * group.gap
                    val crossing = Crossing.of(face, group.values, value) ?: continue
                    if (request.wearpos in UPRIGHT && crossing.isSideways) {
                        continue
                    }
                    val thread = group.around?.let { Math.floorMod(number, it) } ?: number
                    threads.getOrPut(group.surface to thread, ::ArrayList) += crossing
                }
            }
        }
        val surfaces = threads.keys.map { (surface, _) -> surface }.distinct().sorted()
        return threads.map { (thread, crossings) ->
            val (surface, number) = thread
            val first = phase(5 * surfaces.indexOf(surface))
            val count = around[surface]
            val after = if (count == null) phase(number) else phaseAround(number, count)
            Thread(crossings, (first + after) % 1)
        }
    }

    /**
     * Cuts all threads into straight parts. Every one of them needs a texture frame, and there is
     * only a limited number of those. So threads are less exact on armor with very many faces.
     */
    private fun lines(threads: List<Thread>, frames: Int): List<Pair<ThreadLine, Double>> {
        var tolerance = TOLERANCE
        while (true) {
            val lines =
                threads.flatMap { thread ->
                    ThreadLine.split(thread.crossings, tolerance).map { it to thread.phase }
                }
            if (lines.size <= frames || tolerance > LARGEST_TOLERANCE) {
                return lines.sortedByDescending { (line, _) -> line.length }.take(frames)
            }
            tolerance *= 1.4
        }
    }

    companion object {
        /**
         * Returns when the light runs over the thread or the scale with this [number]. Two that are
         * next to each other are never lit at the same time.
         */
        fun phase(number: Int): Double = ((number * STEP) % 1 + 1) % 1

        /**
         * Does the same for [count] threads around something, where the last one is next to the
         * first one. So all steps together have to end where they started.
         */
        fun phaseAround(number: Int, count: Int): Double {
            val step =
                (1 until count).minBy { step ->
                    // Otherwise only some of the threads have a moment of their own.
                    val isRepeated = (2..step).any { step % it == 0 && count % it == 0 }
                    abs(step.toDouble() / count - STEP) + if (isRepeated) 0.08 else 0.0
                }
            return Math.floorMod(number * step, count).toDouble() / count
        }

        /** The part of a turn with the longest time until anything repeats. */
        private const val STEP = 0.382

        /**
         * The client can only have 255 texture frames for everything that a player wears, and it
         * mixes them up if there are more. So every slot has a share of them.
         */
        private val FRAMES =
            mapOf(
                Wearpos.Torso to 70,
                Wearpos.Legs to 70,
                Wearpos.Hat to 24,
                Wearpos.LeftHand to 24,
                Wearpos.Hands to 24,
                Wearpos.Feet to 24,
            )

        private val SCALED = setOf(Wearpos.Torso, Wearpos.Legs)

        /** Hats and boots have a level part, where threads have to go to the side. */
        private val UPRIGHT = setOf(Wearpos.Torso, Wearpos.Legs, Wearpos.LeftHand)

        /** Robes are wider than this, and legs are not. */
        private const val WIDEST_LEG = 24

        /** The arms of a woman are closer to the body by this much. */
        private const val ARMS_OF_WOMEN = 5.0

        private const val THREAD_WIDTH = 1.3
        private const val TOLERANCE = 0.35
        private const val LARGEST_TOLERANCE = 6.0
    }
}

/** Chooses the joint that a texture follows, which has to be the one of the faces that it is on. */
internal class FrameLabels(models: List<WornModel>, private val wearpos: Wearpos) {
    private class Point(val place: Vec, val label: Int)

    private val points =
        models.flatMap { model ->
            (0 until model.pointCount)
                .filter { model.labels[it] !in PlateShapes.PIVOTS }
                .map { Point(Vec.of(model, it), model.labels[it]) }
        }

    /**
     * The client turns parts of the body around the middle of some joints, so no point can be added
     * to those. Then this takes the closest one that is left.
     */
    fun of(faces: List<ClothFace>): Int {
        val counts =
            faces
                .flatMap { it.labels }
                .filter { it !in PlateShapes.PIVOTS }
                .groupingBy { it }
                .eachCount()
        if (counts.isNotEmpty()) {
            return counts.entries.minWith(compareBy({ -it.value }, { it.key })).key
        }
        val middle = Vec.middle(*faces.flatMap { it.corners }.toTypedArray())
        return points
            .minWithOrNull(compareBy({ (it.place - middle) dot (it.place - middle) }, { it.label }))
            ?.label ?: DEFAULT.getValue(wearpos)
    }

    private companion object {
        val DEFAULT =
            mapOf(
                Wearpos.Hat to 1,
                Wearpos.Torso to 59,
                Wearpos.LeftHand to 194,
                Wearpos.Legs to 41,
                Wearpos.Hands to 19,
                Wearpos.Feet to 45,
            )
    }
}
