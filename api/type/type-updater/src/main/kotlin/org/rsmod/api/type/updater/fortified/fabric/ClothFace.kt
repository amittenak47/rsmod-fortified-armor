package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import kotlin.math.sign
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.point
import org.rsmod.api.type.updater.fortified.shape.BodySide

/** A face of the hide or the cloth of a piece of armor, which threads can go on. */
internal class ClothFace(val model: WornModel, val index: Int) {
    /** The indexes of the corners in the [model]. */
    val points: List<Int> = listOf(model.a[index], model.b[index], model.c[index])

    val corners: List<Vec> = points.map(model::point)

    val labels: List<Int> = points.map { model.labels[it] }

    /** The direction that the face looks in. */
    val normal: Vec = ((corners[1] - corners[0]) cross (corners[2] - corners[0])).unit()

    /** Faces like the top of a hat or the sole of a boot. */
    val isLevel: Boolean
        get() = abs(normal.y) > 0.95

    /** If this is on the front or the back, and not on the left or the right. */
    val isFrontOrBack: Boolean
        get() = abs(normal.z) >= abs(normal.x) * 0.9

    val isOnArm: Boolean
        get() = labels.count { it in ARMS } >= 2

    /** The half of the body that it is on, where the right one is negative. */
    val side: Double
        get() = sign(corners.sumOf { it.x })

    companion object {
        private val ARMS = BodySide.entries.flatMap { it.arm }.toSet()

        /** Returns the faces that share edges together. Scales can touch each other at a corner. */
        fun connected(faces: List<ClothFace>): List<List<ClothFace>> {
            val parents = IntArray(faces.size) { it }
            fun find(face: Int): Int {
                var current = face
                while (parents[current] != current) {
                    current = parents[current]
                }
                return current
            }
            val edges = HashMap<Set<Vec>, Int>()
            for ((index, face) in faces.withIndex()) {
                for (corner in face.corners) {
                    val other = edges.putIfAbsent((face.corners - corner).toSet(), index)
                    if (other != null) {
                        parents[find(index)] = find(other)
                    }
                }
            }
            return faces.indices.groupBy(::find).values.map { group -> group.map(faces::get) }
        }
    }
}
