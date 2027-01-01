package org.rsmod.api.type.updater.fortified.fabric

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.JointPlaces
import org.rsmod.api.type.updater.fortified.PlateShapes
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.armor
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.at
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.Wearpos

class ShieldScaleTest {
    @Test
    fun `diamonds of two faces are scales`() {
        val scales = find(armor { row(faces = 2) })
        assertEquals(COUNT, scales.size)
        for ((index, scale) in scales.withIndex()) {
            val x = 10 * index
            assertEquals(2, scale.faces.size)
            assertEquals(at(x, -108, -10) to at(x, -92, -10), scale.ends)
            // Both faces have the line between them, so that one is not an edge of the scale.
            assertEquals(outline(x), scale.outline())
        }
    }

    @Test
    fun `diamonds of four faces around a point are scales as well`() {
        val scales = find(armor { row(faces = 4) })
        assertEquals(COUNT, scales.size)
        for ((index, scale) in scales.withIndex()) {
            val x = 10 * index
            assertEquals(4, scale.faces.size)
            assertEquals(at(x, -108, -10) to at(x, -92, -10), scale.ends)
            assertEquals(outline(x), scale.outline())
            // The point in the middle is opposite of every edge.
            assertEquals(List(4) { at(x, -100, -12) }, scale.edges.map { (_, other) -> other })
        }
    }

    @Test
    fun `a few diamonds are not enough`() {
        for (faces in listOf(2, 4)) {
            assertEquals(emptyList<ShieldScale>(), find(armor { row(faces, count = COUNT - 1) }))
            assertEquals(COUNT, find(armor { row(faces, count = COUNT) }).size)
        }
    }

    @Test
    fun `only the colour with the most scales counts, and nothing that has another size`() {
        val model = armor {
            row(faces = 2, count = COUNT + 2)
            row(faces = 4, y = -60, colour = RIM)
            // A single face, and a rim of many faces in the colour of the scales.
            face(listOf(at(0, -30, -10), at(5, -30, -10), at(0, -20, -10)))
            panel(listOf(0, 10, 20, 30), listOf(-20, -10))
        }
        val scales = find(model)
        assertEquals(COUNT + 2, scales.size)
        assertTrue(scales.all { it.ends.first.y == -108.0 })
    }

    @Test
    fun `one layer has a thread down the middle of every scale`() {
        for (faces in listOf(2, 4)) {
            val shield = shield(faces)
            val threads = weave(shield, layers = 1)
            assertEquals(COUNT, threads.frames.size)
            assertEquals(setOf(FortifiedTextures.THREAD), threads.textures.toSet())
            for ((index, thread) in DrawnThread.of(threads).withIndex()) {
                for (height in listOf(-108.0, -100.0, -92.0)) {
                    assertEquals(10.0 * index, thread.at(height).x, 0.5)
                }
            }
            assertEquals(shield.scaleFaces(), threads.faces())
        }
    }

    @Test
    fun `two layers have threads along the edges of every scale, and three have all of them`() {
        for (faces in listOf(2, 4)) {
            val shield = shield(faces)
            val outlines = (0 until COUNT).flatMap { outline(10 * it) }.toSet()
            val (two, three) = listOf(2, 3).map { weave(shield, layers = it) }
            assertEquals(0, two.frames.size)
            assertEquals(COUNT, three.frames.size)
            for (threads in listOf(two, three)) {
                assertEquals(outlines, threads.edges().toSet())
                assertEquals(outlines.size, threads.edges().size)
                assertEquals(shield.scaleFaces(), threads.faces())
            }
            val both = setOf(FortifiedTextures.EDGES, FortifiedTextures.THREAD)
            assertEquals(both, two.textures.toSet())
            assertEquals(two.faceCount + COUNT * faces, three.faceCount)
        }
    }

    @Test
    fun `shields without scales have threads on the cloth, like all other ones`() {
        val few = armor {
            row(faces = 2, count = COUNT - 1)
            panel(listOf(-40, -20, 0, 20, 40), listOf(-80, -40), colour = RIM)
        }
        assertEquals(setOf(RIM), few.coloursBelow(weave(few, layers = 1, cloth = setOf(RIM))))
        // Diamonds on something else are only a decoration.
        val scales = shield(faces = 2)
        val threads = weave(scales, layers = 1, isDragonhide = false, cloth = setOf(RIM))
        assertEquals(setOf(RIM), scales.coloursBelow(threads))
    }

    private fun find(model: WornModel): List<ShieldScale> = ShieldScale.findAll(model.clothFaces())

    /** Diamonds next to each other, which touch at their corners. */
    private fun TestArmor.row(
        faces: Int,
        count: Int = COUNT,
        y: Int = -100,
        colour: Int = TestArmor.CLOTH,
    ) {
        for (index in 0 until count) {
            diamond(10 * index, y, faces, colour)
        }
    }

    /** Scales with a rim below them, which is larger than all of them together. */
    private fun shield(faces: Int): WornModel = armor {
        row(faces)
        panel(listOf(-40, -20, 0, 20, 40), listOf(-80, -40), colour = RIM)
    }

    private fun weave(
        shield: WornModel,
        layers: Int,
        isDragonhide: Boolean = true,
        cloth: Set<Int> = setOf(TestArmor.CLOTH, RIM),
    ): WornModel {
        val request =
            MetalFabric.Request(
                models = listOf(shield),
                sex = PlateShapes.Sex.Man,
                wearpos = Wearpos.LeftHand,
                isRobe = false,
                isDragonhide = isDragonhide,
                layers = layers,
                cloth = cloth,
            )
        return checkNotNull(MetalFabric(JointPlaces(listOf(shield))).create(request))
    }

    /** The four edges of the diamond that has its middle there. */
    private fun outline(x: Int): Set<Set<Vec>> {
        val around = listOf(at(x, -108, -10), at(x + 5, -100, -10), at(x, -92, -10))
        return (around + at(x - 5, -100, -10) + around.first())
            .zipWithNext { a, b -> setOf(a, b) }
            .toSet()
    }

    private fun ShieldScale.outline(): Set<Set<Vec>> =
        edges.map { (face, other) -> (face.corners - other).toSet() }.toSet()

    /** Where the threads are that have no texture frame, from the first corner to the third one. */
    private fun WornModel.edges(): List<Set<Vec>> =
        (0 until faceCount)
            .filter { textureFrames[it] == NONE }
            .map { setOf(Vec.of(this, a[it]), Vec.of(this, c[it])) }

    private fun WornModel.faces(): Set<Set<Vec>> = clothFaces().map { it.corners.toSet() }.toSet()

    private fun WornModel.scaleFaces(): Set<Set<Vec>> =
        clothFaces()
            .filter { colours[it.index] == TestArmor.CLOTH }
            .map { it.corners.toSet() }
            .toSet()

    private fun WornModel.coloursBelow(threads: WornModel): Set<Int> {
        val covered = threads.faces()
        return clothFaces()
            .filter { it.corners.toSet() in covered }
            .map { colours[it.index] }
            .toSet()
    }

    private companion object {
        /** The smallest number of scales on a shield. */
        const val COUNT = 10

        val RIM = ClientColour.of(hue = 3, saturation = 4, lightness = 24)
    }
}
