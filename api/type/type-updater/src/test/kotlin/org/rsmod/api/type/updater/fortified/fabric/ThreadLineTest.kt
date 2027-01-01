package org.rsmod.api.type.updater.fortified.fabric

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.armor
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.at

class ThreadLineTest {
    @Test
    fun `a thread crosses a face from its upper edge to its lower one`() {
        val face = face(at(0, -150, -10), at(20, -150, -10), at(0, -130, -10))
        val crossing = checkNotNull(crossing(face, x = 5.0))
        assertEquals(Vec(5.0, -150.0, -10.0), crossing.top)
        assertEquals(Vec(5.0, -135.0, -10.0), crossing.bottom)
        assertFalse(crossing.isSideways)
    }

    @Test
    fun `half of a thread can be on the face next to it`() {
        val face = face(at(0, -150, -10), at(20, -150, -10), at(0, -130, -10))
        // This one is just outside the face, and as long as the face is at its edge.
        val crossing = checkNotNull(crossing(face, x = -0.5))
        assertEquals(Vec(-0.5, -150.0, -10.0), crossing.top)
        assertEquals(Vec(-0.5, -130.0, -10.0), crossing.bottom)
        assertNull(crossing(face, x = -1.0))
        // There it only touches the corner.
        assertNull(crossing(face, x = 20.0))
        assertNotNull(crossing(face, x = 19.0))
    }

    @Test
    fun `there is no thread on a face where nothing changes or that has no size`() {
        val face = face(at(0, -150, -10), at(20, -150, -10), at(0, -130, -10))
        assertNull(Crossing.of(face, listOf(3.0, 3.0, 3.0), 3.0))
        val line = face(at(0, -150, -10), at(5, -140, -10), at(10, -130, -10))
        assertNull(crossing(line, x = 5.0))
    }

    @Test
    fun `parts that go more to the side than down are sideways`() {
        // Like the top of a shoulder, which goes back a lot and only a little down.
        fun slope(back: Int) = face(at(0, -150, -10), at(20, -150, -10), at(10, -140, back - 10))
        assertFalse(checkNotNull(crossing(slope(back = 15), x = 10.0)).isSideways)
        assertTrue(checkNotNull(crossing(slope(back = 20), x = 10.0)).isSideways)
        assertTrue(checkNotNull(crossing(slope(back = 60), x = 10.0)).isSideways)
    }

    @Test
    fun `a straight thread is one line, whatever order its faces are in`() {
        val crossings = crossings(depths = listOf(-10, -10, -10, -10, -10))
        for (order in
            listOf(crossings, crossings.reversed(), crossings.sortedBy { it.face.index % 3 })) {
            val line = ThreadLine.split(order, tolerance = 0.35).single()
            assertEquals(8, line.crossings.size)
            assertEquals(Vec(0.0, 1.0, 0.0), line.down)
            assertEquals(Vec(0.0, 0.0, -1.0), line.outward)
            assertEquals(40.0, line.length)
            assertEquals(-150.0, line.top.y)
        }
    }

    @Test
    fun `a thread is cut where the armor bends, and less often if it can be less exact`() {
        val bent = crossings(depths = listOf(-10, -10, -10, -18, -26))
        val lines = ThreadLine.split(bent, tolerance = 0.35)
        assertEquals(2, lines.size)
        assertEquals(bent.toSet(), lines.flatMap { it.crossings }.toSet())
        assertTrue(lines.all { it.isStraight(0.35) })

        // Small bumps do not count if the thread can be less exact.
        val bumps = crossings(depths = listOf(-10, -12, -10, -12, -10))
        assertTrue(ThreadLine.split(bumps, tolerance = 0.35).size > 1)
        assertEquals(1, ThreadLine.split(bumps, tolerance = 1.0).size)
    }

    /** The thread down the middle of a strip of squares, which has these depths at their edges. */
    private fun crossings(depths: List<Int>): List<Crossing> {
        val model = armor {
            val heights = depths.indices.map { -150 + 10 * it }
            panel(listOf(-4, 4), heights) { x, y -> at(x, y, depths[heights.indexOf(y)]) }
        }
        return model.clothFaces().mapNotNull { crossing(it, x = 0.0) }
    }

    private fun crossing(face: ClothFace, x: Double): Crossing? =
        Crossing.of(face, face.corners.map { it.x }, x)

    private fun face(vararg corners: Vec): ClothFace =
        armor { face(corners.toList()) }.clothFaces().single()
}
