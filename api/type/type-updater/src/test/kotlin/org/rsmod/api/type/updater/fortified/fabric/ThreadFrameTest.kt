package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.armor
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.at

class ThreadFrameTest {
    @Test
    fun `threads are almost exactly on their line, although points are whole numbers`() {
        for (lean in -12..12 step 3) {
            for (depth in -6..6 step 3) {
                val line = line(lean, depth)
                val frame = checkNotNull(ThreadFrame.on(line, WIDTH, phase = 0.3) { true })
                val numbers = frame.points.flatMap { listOf(it.x, it.y, it.z) }
                assertTrue(numbers.all { it == Math.rint(it) }) { "$numbers" }
                for (end in line.ends) {
                    assertTrue(distance(frame, end) < 0.5) { "$lean, $depth: $end" }
                }
                // The thread is about as wide as it should be, although that is not exact.
                val across = sideways(frame, frame.right)
                assertEquals(WIDTH, across * ThreadTextures.WIDTH, 0.4)
            }
        }
    }

    @Test
    fun `the light comes at the time that it should`() {
        val line = line(lean = 5, depth = 2)
        fun light(phase: Double): Double {
            val frame = checkNotNull(ThreadFrame.on(line, WIDTH, phase) { true })
            val model = armor { frame.points.forEach { point(it, TestArmor.CHEST) } }
            val start =
                Vec.of(model, 0) + (Vec.of(model, 1) - Vec.of(model, 0)) * ThreadTextures.MIDDLE
            return DrawnThread(start, Vec.of(model, 2) - Vec.of(model, 0)).light(height = -140.0)
        }
        // The same place is lit later if the texture starts further down.
        for (phase in listOf(0.0, 0.25, 0.5, 0.75)) {
            val expected = -140.0 / ThreadTextures.LENGTH - phase
            assertTrue(DrawnThread.delay(expected, light(phase)) < 0.06) { "$phase" }
        }
    }

    @Test
    fun `the texture never uses a place that is taken`() {
        val line = line(lean = 3, depth = 0)
        val taken = HashSet<Vec>()
        repeat(10) {
            val frame = checkNotNull(ThreadFrame.on(line, WIDTH, phase = 0.6) { it !in taken })
            assertEquals(3, frame.points.toSet().size)
            assertTrue(frame.points.none { it in taken })
            for (end in line.ends) {
                assertTrue(distance(frame, end) < 1.0)
            }
            taken += frame.points
        }
        assertNull(ThreadFrame.on(line, WIDTH, phase = 0.6) { false })
    }

    @Test
    fun `textures on something level are shorter, and go along with it`() {
        // The top of a boot, which goes from the leg to the toes.
        val model = armor {
            face(listOf(at(-4, -10, 0), at(4, -10, 0), at(0, -8, -20)), outward = at(0, -1, 0))
        }
        val face = model.clothFaces().single()
        val crossing = checkNotNull(Crossing.of(face, face.corners.map { it.x }, 0.0))
        val line = ThreadLine.through(listOf(crossing))
        val frame = checkNotNull(ThreadFrame.on(line, WIDTH, phase = 0.5) { true })
        val down = frame.down - frame.origin
        assertEquals(ThreadTextures.LENGTH / 2.0, sqrt(down dot down), 4.0)
        assertTrue(abs(down.unit() dot line.down) > 0.99)
        assertNotEquals(0.0, down.z)
    }

    /** A part of a robe, where the lower end is this far to the side and to the back. */
    private fun line(lean: Int, depth: Int): ThreadLine {
        val model = armor {
            face(listOf(at(-3, -150, -10), at(3, -150, -10), at(lean, -120, depth - 10)))
        }
        val face = model.clothFaces().single()
        return ThreadLine.through(
            listOf(Crossing(face, Vec(0.0, -150.0, -10.0), Vec(1.0 * lean, -120.0, depth - 10.0)))
        )
    }

    /** Returns how far the middle of the thread is away from this [place]. */
    private fun distance(frame: ThreadFrame, place: Vec): Double =
        abs(sideways(frame, place) - sideways(frame, frame.right) * ThreadTextures.MIDDLE)

    /** Returns how far a [place] is away from the left side of the texture. */
    private fun sideways(frame: ThreadFrame, place: Vec): Double {
        val right = frame.right - frame.origin
        val down = (frame.down - frame.origin).unit()
        val across = (right - down * (right dot down)).unit()
        return (place - frame.origin) dot across
    }

    private companion object {
        const val WIDTH = 1.3
    }
}
