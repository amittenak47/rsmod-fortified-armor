package org.rsmod.api.type.updater.fortified.fabric

import org.rsmod.api.type.updater.fortified.Vec

/**
 * A scale on dragonhide. It has two points at the top, two where it is the widest, and a tip at the
 * bottom. On blessed dragonhide the tip has another colour than the part above it.
 */
internal class Scale
private constructor(
    val faces: List<ClothFace>,
    val top: List<Vec>,
    val wide: List<Vec>,
    val tip: Vec,
) {
    /** Only threads on large scales can be seen well enough to have their own texture frames. */
    val isLarge: Boolean
        get() = tip.y - top[0].y >= 14

    val isInFront: Boolean
        get() = faces[0].isFrontOrBack && faces[0].normal.z < 0

    companion object {
        /** The hide of an animal without real scales can have a few faces that look like one. */
        const val SMALLEST_COUNT = 4

        /** Returns the scales in the one colour that has the most of them. */
        fun findAll(cloth: List<ClothFace>): List<Scale> {
            val tips = cloth.groupBy { face -> face.corners.maxBy { it.y } }
            return cloth
                .groupBy { ClothColours.code(it.model, it.index) }
                .values
                .map { faces ->
                    ClothFace.connected(faces).mapNotNull { create(withTip(it, tips)) }
                }
                .maxByOrNull { it.size }
                ?.takeIf { it.size >= SMALLEST_COUNT }
                .orEmpty()
        }

        /** Adds the tip below the widest part of a scale if that is all there is. */
        private fun withTip(
            faces: List<ClothFace>,
            tips: Map<Vec, List<ClothFace>>,
        ): List<ClothFace> {
            val points = faces.flatMap { it.corners }.distinct().sortedBy { it.y }
            if (faces.size != 2 || points.size != 4) {
                return faces
            }
            val wide = points.takeLast(2)
            val tip =
                tips.values.flatten().firstOrNull { face ->
                    face !in faces &&
                        face.corners.containsAll(wide) &&
                        face.corners.all { it in wide || it.y > wide.last().y }
                }
            return faces + listOfNotNull(tip)
        }

        private fun create(faces: List<ClothFace>): Scale? {
            val points =
                faces.flatMap { it.corners }.distinct().sortedWith(compareBy({ it.y }, { it.x }))
            if (faces.size != 3 || points.size != 5) {
                return null
            }
            val (first, second, third, fourth, tip) = points
            val isScale =
                second.y - first.y <= 1.5 &&
                    third.y - second.y > 0.5 &&
                    fourth.y - third.y <= 2.5 &&
                    tip.y - fourth.y >= 2
            if (!isScale) {
                return null
            }
            val wide = listOf(third, fourth)
            val across = fourth - third
            val top = listOf(first, second).sortedBy { it dot across }
            return Scale(faces, top, wide, tip)
        }
    }
}
