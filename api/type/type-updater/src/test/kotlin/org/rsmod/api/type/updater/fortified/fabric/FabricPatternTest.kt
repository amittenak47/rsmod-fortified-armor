package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.BACK
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.armor
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.at
import org.rsmod.game.type.obj.Wearpos

class FabricPatternTest {
    private val front = faceOf(at(-10, -150, -10), at(10, -150, -10), at(0, -130, -10))
    private val back = faceOf(at(-10, -150, 10), at(10, -150, 10), at(0, -130, 10), outward = BACK)
    private val side = faceOf(at(18, -150, -5), at(18, -150, 5), at(18, -130, 0), at(1, 0, 0))

    @Test
    fun `there are more threads with more layers, and fewer on robes`() {
        fun counts(isRobe: Boolean) =
            (1..3).map { layers ->
                val threads = pattern(Wearpos.Torso, layers, isRobe).threads(front).single()
                // The front of most armor is about this wide.
                (-50..50).count { abs(threads.first + it * threads.gap) <= 25 }
            }
        assertEquals(listOf(4, 5, 8), counts(isRobe = false))
        assertEquals(listOf(2, 3, 4), counts(isRobe = true))
    }

    @Test
    fun `every layer adds a thread around heads, legs and wrists`() {
        for (wearpos in listOf(Wearpos.Hat, Wearpos.Legs, Wearpos.Hands)) {
            for (isRobe in listOf(true, false)) {
                val counts =
                    (1..3).map { layers ->
                        val threads = pattern(wearpos, layers, isRobe).threads(front)
                        checkNotNull(threads.single().around)
                    }
                assertEquals(counts.toSet().sorted(), counts) { "$wearpos: $counts" }
            }
        }
    }

    @Test
    fun `threads on a robe go straight down on all sides`() {
        val robe = pattern(Wearpos.Torso, layers = 2, isRobe = true)
        // The values only change from one side to the other, so there is nothing that bends them.
        assertEquals(front.corners.map { it.x }, robe.threads(front).single().values)
        assertEquals(back.corners.map { it.x }, robe.threads(back).single().values)
        assertEquals(side.corners.map { it.z }, robe.threads(side).single().values)
        // They only go on from one face to another on the same side.
        val surfaces = listOf(front, back, side).map { robe.threads(it).single().surface }
        assertEquals(3, surfaces.toSet().size)
    }

    @Test
    fun `dragonhide without scales has lines that cross each other`() {
        val hide = pattern(Wearpos.Torso, layers = 1, isDragonhide = true, hasScalesInFront = true)
        val (left, right) = hide.threads(back)
        assertTrue(left.surface != right.surface)
        // One goes to the left while the other one goes to the right, and both go down.
        fun lean(threads: Threads): Double {
            val changes = back.corners.zip(threads.values) { corner, value -> corner to value }
            val top = changes.first { (corner, _) -> corner.y == -150.0 }
            val bottom = changes.first { (corner, _) -> corner.y == -130.0 }
            val across = bottom.first.x - top.first.x
            return (bottom.second - top.second - across) / 20
        }
        assertEquals(0.0, lean(left) + lean(right), 1e-9)
        assertTrue(lean(left) != 0.0)

        // The front has real scales, and it only gets the same lines without them.
        assertEquals(emptyList<Threads>(), hide.threads(front))
        val plain = pattern(Wearpos.Torso, 1, isDragonhide = true, hasScalesInFront = false)
        val surfaces = plain.threads(front).map { it.surface }
        assertEquals(2, surfaces.size)
        assertTrue(surfaces.none { it == left.surface || it == right.surface })
    }

    @Test
    fun `there are whole threads around a skirt, and the last one is next to the first`() {
        for (isRobe in listOf(true, false)) {
            for (layers in 1..3) {
                val threads =
                    pattern(Wearpos.Legs, layers, isRobe, isSkirt = true).threads(front).single()
                val count = checkNotNull(threads.around)
                assertEquals(360.0, count * threads.gap, 1e-9)
            }
        }
    }

    @Test
    fun `a face across the back of a skirt is not taken for one around the front`() {
        // The angles jump from 180 to -180 degrees there.
        val skirt = pattern(Wearpos.Legs, layers = 1, isRobe = true, isSkirt = true)
        val face = faceOf(at(-6, -100, 20), at(6, -100, 20), at(0, -60, 20), outward = BACK)
        val values = skirt.threads(face).single().values
        assertTrue(values.max() - values.min() < 60) { "$values" }
    }

    @Test
    fun `there are no threads on level faces`() {
        val level = faceOf(at(0, -150, -10), at(10, -150, -10), at(0, -150, 0), at(0, -1, 0))
        for (wearpos in listOf(Wearpos.Hat, Wearpos.Torso, Wearpos.Legs, Wearpos.Feet)) {
            for (isRobe in listOf(true, false)) {
                assertEquals(emptyList<Threads>(), pattern(wearpos, 3, isRobe).threads(level))
            }
        }
    }

    private fun pattern(
        wearpos: Wearpos,
        layers: Int,
        isRobe: Boolean = false,
        isDragonhide: Boolean = false,
        hasScalesInFront: Boolean = false,
        isSkirt: Boolean = false,
    ): FabricPattern =
        FabricPattern(
            wearpos = wearpos,
            layers = layers,
            isRobe = isRobe,
            isDragonhide = isDragonhide,
            hasScalesInFront = hasScalesInFront,
            armsIn = 0.0,
            isSkirt = isSkirt,
            middle = Vec.ZERO,
        )

    private fun faceOf(a: Vec, b: Vec, c: Vec, outward: Vec = TestArmor.FRONT): ClothFace =
        armor { face(listOf(a, b, c), outward) }.clothFaces().single()
}
