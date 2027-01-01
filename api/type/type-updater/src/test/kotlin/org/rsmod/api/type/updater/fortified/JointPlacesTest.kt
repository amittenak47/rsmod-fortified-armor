package org.rsmod.api.type.updater.fortified

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JointPlacesTest {
    @Test
    fun `plates on both legs do not become one where they touch`() {
        val plates = points(Triple(0, -40, 3) to RIGHT_SHIN, Triple(0, -40, 3) to LEFT_SHIN)
        val result = JointPlaces(emptyList()).separate(plates, emptyList())
        assertEquals(listOf(Triple(0, -40, 3), Triple(1, -40, 3)), result.places())
        assertEquals(plates.labels.toList(), result.labels.toList())
    }

    @Test
    fun `points of the same joint stay together`() {
        val plates = points(Triple(5, -40, 3) to LEFT_SHIN, Triple(5, -40, 3) to LEFT_SHIN)
        val result = JointPlaces(emptyList()).separate(plates, emptyList())
        assertEquals(plates.places(), result.places())
    }

    @Test
    fun `plates make room for the armor below them`() {
        val armor = listOf(points(Triple(-9, -40, 3) to LEFT_SHIN))
        val plates = points(Triple(-9, -40, 3) to RIGHT_SHIN, Triple(-9, -41, 3) to RIGHT_SHIN)
        val result = JointPlaces(armor).separate(plates, armor)
        assertEquals(listOf(Triple(-10, -40, 3), Triple(-9, -41, 3)), result.places())
    }

    @Test
    fun `plates on arms and hips never meet, and neither do they meet other armor there`() {
        val gloves = points(Triple(24, -100, 0) to LEFT_FOREARM)
        val legs = points(Triple(21, -100, 0) to HIPS)
        val places = JointPlaces(listOf(gloves, legs))
        val near = (20..25).map { Triple(it, -100, 0) }
        val onArms = places.separate(points(near.map { it to LEFT_FOREARM }), listOf(gloves))
        val onHips = places.separate(points(near.map { it to HIPS }), listOf(legs))
        assertTrue(onArms.places().none { it in onHips.places() || it in legs.places() })
        assertTrue(onHips.places().none { it in gloves.places() })
    }

    private fun WornModel.places(): List<Triple<Int, Int, Int>> =
        (0 until pointCount).map { Triple(x[it], y[it], z[it]) }

    private fun points(vararg points: Pair<Triple<Int, Int, Int>, Int>): WornModel =
        points(points.toList())

    private fun points(points: List<Pair<Triple<Int, Int, Int>, Int>>): WornModel =
        WornModel(
            x = IntArray(points.size) { points[it].first.first },
            y = IntArray(points.size) { points[it].first.second },
            z = IntArray(points.size) { points[it].first.third },
            labels = IntArray(points.size) { points[it].second },
            weights = emptyList(),
            a = IntArray(0),
            b = IntArray(0),
            c = IntArray(0),
            colours = IntArray(0),
            renderTypes = IntArray(0),
            priorities = IntArray(0),
            alphas = IntArray(0),
            faceLabels = IntArray(0),
            biases = IntArray(0),
            textures = IntArray(0),
            textureFrames = IntArray(0),
            frames = emptyList(),
        )

    private companion object {
        const val LEFT_FOREARM = 22
        const val HIPS = 41
        const val LEFT_SHIN = 82
        const val RIGHT_SHIN = 83
    }
}
