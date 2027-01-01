package org.rsmod.api.type.updater.fortified.fabric

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.JointPlaces
import org.rsmod.api.type.updater.fortified.PlateShapes
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE
import org.rsmod.api.type.updater.fortified.WornPiece
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.CHEST
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.CLOTH
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.armor
import org.rsmod.api.type.updater.fortified.fabric.TestArmor.Companion.at
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.Wearpos

class MetalFabricTest {
    /** The front of a robe. */
    private val robe = armor { panel(COLUMNS, ROWS) }

    @Test
    fun `threads are on copies of the faces of the armor`() {
        val armor = armor { panel(COLUMNS, ROWS, joint = { if (it.y < -130) CHEST else HIPS }) }
        val threads = weave(armor)
        val faces = armor.triangles()
        for (triangle in threads.triangles()) {
            assertTrue(triangle in faces) { "$triangle" }
        }
        assertEquals(setOf(FortifiedTextures.THREAD), threads.textures.toSet())
        // Every one of them has its own place for the texture.
        assertTrue(threads.textureFrames.all { it in threads.frames.indices })
        assertTrue(threads.frames.indices.all { it in threads.textureFrames })
    }

    @Test
    fun `copies look and move like the face below them, but are a little closer`() {
        val plain = armor { panel(COLUMNS, listOf(-150, -130)) }
        val armor =
            WornModel(
                x = plain.x,
                y = plain.y,
                z = plain.z,
                labels = plain.labels,
                weights = List(plain.pointCount) { listOf(it, 255) },
                a = plain.a,
                b = plain.b,
                c = plain.c,
                colours = plain.colours,
                renderTypes = IntArray(plain.faceCount) { it % 2 },
                priorities = IntArray(plain.faceCount) { it % 12 },
                alphas = IntArray(plain.faceCount) { it * 10 },
                faceLabels = IntArray(plain.faceCount) { 100 + it },
                biases = IntArray(plain.faceCount) { if (it == 0) 127 else it },
                textures = plain.textures,
                textureFrames = plain.textureFrames,
                frames = plain.frames,
            )
        val threads = weave(armor, layers = 3)
        assertTrue(threads.faceCount > 4)
        val faces = armor.triangles()
        for ((face, triangle) in threads.triangles().withIndex()) {
            val source = faces.indexOf(triangle)
            assertEquals(armor.renderTypes[source], threads.renderTypes[face])
            assertEquals(armor.priorities[source], threads.priorities[face])
            assertEquals(armor.alphas[source], threads.alphas[face])
            assertEquals(armor.faceLabels[source], threads.faceLabels[face])
            assertEquals((armor.biases[source] + 1).coerceAtMost(127), threads.biases[face])
            val weights = threads.corners(face).map { threads.weights[it] }.toSet()
            assertEquals(armor.corners(source).map { armor.weights[it] }.toSet(), weights)
        }
    }

    @Test
    fun `there is nothing on trims, on hidden faces and without any cloth`() {
        val trim = ClientColour.of(hue = 0, saturation = 7, lightness = 40)
        val armor = armor {
            panel(COLUMNS, listOf(-150, -140), colour = trim)
            panel(COLUMNS, listOf(-140, -120))
            panel(COLUMNS, listOf(-120, -100), alpha = WornPiece.FIRST_HIDDEN_ALPHA)
        }
        val threads = weave(armor)
        val heights =
            (0 until threads.faceCount).flatMap { threads.corners(it) }.map { threads.y[it] }
        assertEquals(-140..-120, heights.min()..heights.max())
        assertNull(
            MetalFabric(JointPlaces(listOf(armor))).create(request(armor, cloth = emptySet()))
        )
    }

    @Test
    fun `threads on a robe run straight from top to bottom, with more of them for more layers`() {
        // From the left to the right, where the middle of the robe is at 0.
        val expected =
            mapOf(
                1 to listOf(-13.5, 13.5),
                2 to listOf(-13.5, 0.0, 13.5),
                3 to listOf(-21.0, -7.0, 7.0, 21.0),
            )
        for ((layers, places) in expected) {
            val threads = DrawnThread.of(weave(robe, layers)).sortedBy { it.at(-130.0).x }
            assertEquals(places.size, threads.size) { "$layers" }
            for ((thread, place) in threads.zip(places)) {
                for (height in listOf(-155.0, -130.0, -105.0)) {
                    assertEquals(place, thread.at(height).x, 0.5)
                }
            }
        }
    }

    @Test
    fun `there are more threads on hide than on a robe`() {
        for (layers in 1..3) {
            val onRobe = weave(robe, layers, isRobe = true).frames.size
            val onHide = weave(robe, layers, isRobe = false).frames.size
            assertTrue(onHide >= 2 * onRobe - 1) { "$layers: $onRobe, $onHide" }
        }
    }

    @Test
    fun `light never runs over two threads next to each other at the same time`() {
        for (isRobe in listOf(true, false)) {
            for (layers in 1..3) {
                val threads =
                    DrawnThread.of(weave(robe, layers, isRobe)).sortedBy { it.at(-130.0).x }
                for ((first, second) in threads.zipWithNext()) {
                    assertApart(first, second)
                }
            }
        }
    }

    @Test
    fun `light never runs over two threads next to each other around a skirt`() {
        for ((isRobe, layers) in listOf(true to 1, true to 2, false to 1)) {
            assertApartAround(isRobe, layers)
        }
    }

    /**
     * The last thread around something is next to the first one, but `MetalFabric.phase` only keeps
     * numbers apart that follow each other. With 9, 14 or 19 threads the first and the last one are
     * lit together, and that is in the middle of the front.
     */
    @Test
    fun `light never runs over two threads next to each other around a skirt with many threads`() {
        for ((isRobe, layers) in listOf(true to 3, false to 2, false to 3)) {
            assertApartAround(isRobe, layers)
        }
    }

    @Test
    fun `parts that would go sideways are left out, except on hats`() {
        // The top of a shoulder, which goes back a lot more than it goes down.
        val shoulder = armor {
            panel(COLUMNS, listOf(-180, -172)) { x, y -> at(x, y, if (y == -180) 10 else -10) }
        }
        val both = armor {
            panel(COLUMNS, listOf(-180, -172)) { x, y -> at(x, y, if (y == -180) 10 else -10) }
            panel(COLUMNS, listOf(-172, -120))
        }
        for (wearpos in listOf(Wearpos.Torso, Wearpos.Legs, Wearpos.LeftHand)) {
            val fabric = MetalFabric(JointPlaces(listOf(shoulder)))
            assertNull(fabric.create(request(shoulder, wearpos = wearpos))) { "$wearpos" }
        }
        val threads = weave(both)
        assertTrue(threads.triangles().all { face -> face.none { (place, _) -> place.y < -172 } })
        assertTrue(weave(shoulder, wearpos = Wearpos.Hat).faceCount > 0)
    }

    @Test
    fun `one layer puts a thread down the middle of every scale`() {
        val armor = scales(height = 20)
        val threads = weave(armor, layers = 1, isRobe = false, isDragonhide = true)
        assertEquals(4, threads.frames.size)
        for ((index, thread) in DrawnThread.of(threads).withIndex()) {
            for (height in listOf(-150.0, -140.0, -130.0)) {
                assertEquals(12.0 * index, thread.at(height).x, 0.5)
            }
        }
        // All of a scale is under its thread.
        assertEquals(armor.triangles().toSet(), threads.triangles().toSet())
        assertEquals(armor.faceCount, threads.faceCount)
    }

    @Test
    fun `two layers put threads along both edges of a scale, and three do that and the middle`() {
        val armor = scales(height = 20)
        val two = weave(armor, layers = 2, isRobe = false, isDragonhide = true)
        val three = weave(armor, layers = 3, isRobe = false, isDragonhide = true)
        // Each side has an edge to the widest part, and another one from there to the tip.
        for (scale in Scale.findAll(armor.clothFaces())) {
            for (side in 0..1) {
                for ((from, to) in
                    listOf(scale.top[side] to scale.wide[side], scale.wide[side] to scale.tip)) {
                    assertTrue(two.hasEdge(from, to)) { "$from, $to" }
                    assertTrue(three.hasEdge(from, to)) { "$from, $to" }
                }
            }
        }
        assertEquals(two.frames.size + 4, three.frames.size)
        assertEquals(two.faceCount + armor.faceCount, three.faceCount)
    }

    @Test
    fun `small scales have threads on their edges without a texture frame`() {
        val armor = scales(height = 12)
        val threads = weave(armor, layers = 2, isRobe = false, isDragonhide = true)
        assertEquals(0, threads.frames.size)
        assertTrue(threads.textureFrames.all { it == NONE })
        // Both textures are used, as there are only two and scales next to each other take turns.
        assertEquals(
            setOf(FortifiedTextures.EDGES, FortifiedTextures.THREAD),
            threads.textures.toSet(),
        )
        assertTrue(armor.triangles().containsAll(threads.triangles()))
        // The texture then goes from the first corner to the third one, and the thread is there. It
        // can not go down on both sides, because faces are only visible from one. So the light runs
        // around every scale in the same direction.
        val edges = threads.edgesWithoutFrame()
        val around = Scale.findAll(armor.clothFaces()).map { it.edgesAround() }
        assertEquals(edges.size, edges.toSet().size)
        assertTrue(around.flatten().containsAll(edges)) { "$edges" }
        for (scale in around) {
            val (_, _, left, right) = scale
            // At least three of them, see the test below.
            assertTrue(edges.containsAll(listOf(left, right))) { "$scale" }
            assertTrue(scale.count { it in edges } >= 3) { "$scale" }
        }
    }

    /**
     * `FabricBuilder.addEdge` only uses faces that have both of the points where the scale is the
     * widest. One of the faces at the top never does, so the edge on its side has no thread.
     */
    @Test
    fun `small scales have threads on all of their edges`() {
        val armor = scales(height = 12)
        val threads = weave(armor, layers = 2, isRobe = false, isDragonhide = true)
        val expected = Scale.findAll(armor.clothFaces()).flatMap { it.edgesAround() }
        assertEquals(expected.toSet(), threads.edgesWithoutFrame().toSet())
    }

    @Test
    fun `the front of dragonhide gets long scales of threads if it has none of its own`() {
        val plain = armor { panel(COLUMNS, ROWS) }
        val threads = weave(plain, layers = 1, isRobe = false, isDragonhide = true)
        val leans = DrawnThread.of(threads).map { it.down.unit().x }
        assertTrue(leans.any { it > 0.3 } && leans.any { it < -0.3 }) { "$leans" }
        // With scales the rest of the front stays free.
        val both = armor {
            panel(COLUMNS, listOf(-120, -100))
            for (index in 0 until 4) {
                scale(12 * index, -150)
            }
        }
        val onScales = weave(both, layers = 1, isRobe = false, isDragonhide = true)
        assertTrue(onScales.triangles().all { face -> face.all { (place, _) -> place.y < -120 } })
    }

    @Test
    fun `points for textures stay away from everything that moves with another joint`() {
        var armor = robe
        val before = DrawnThread.of(weave(armor))
        // Puts something else exactly where the points would be, again and again.
        repeat(5) {
            val threads = weave(armor)
            val used = framePoints(threads)
            val arms = armor.points().filter { (_, joint) -> joint == ARM }.map { it.first }.toSet()
            assertTrue(used.none { (place, _) -> place in arms })
            assertEquals(before.size, threads.frames.size)
            armor = withPoints(armor, used.map { (place, _) -> place to ARM })
        }
        // They are still in the same places on the robe.
        for ((old, new) in before.zip(DrawnThread.of(weave(armor)))) {
            assertEquals(old.at(-130.0).x, new.at(-130.0).x, 1.0)
        }
    }

    @Test
    fun `points for textures never move the joints that the client turns the body around`() {
        // All of the robe follows one of those, and only a single point next to it does not.
        val pivot = PlateShapes.PIVOTS.first { it > CHEST / 2 }
        val onPivot = armor { panel(COLUMNS, ROWS, joint = { pivot }) }
        val armor = withPoints(onPivot, listOf(at(0, -130, 0) to HIPS, at(0, -130, 90) to ARM))
        val threads = weave(armor)
        assertEquals(setOf(HIPS), framePoints(threads).map { it.second }.toSet())
        // The copies of the faces still move with the robe.
        val joints =
            (0 until threads.faceCount).flatMap { threads.corners(it) }.map { threads.labels[it] }
        assertEquals(setOf(pivot), joints.toSet())
    }

    @Test
    fun `textures follow the joint that most of their faces have`() {
        val armor = armor { panel(COLUMNS, ROWS, joint = { if (it.y < -110) CHEST else HIPS }) }
        val labels = FrameLabels(listOf(armor), Wearpos.Torso)
        val (upper, lower) = armor.clothFaces().partition { HIPS !in it.labels }
        assertEquals(CHEST, labels.of(upper))
        assertEquals(CHEST, labels.of(upper + lower))
        assertEquals(
            HIPS,
            labels.of(lower.filter { face -> face.labels.count { it == HIPS } == 2 }),
        )
        // Without any other joint it is the one in the middle of that part of the body.
        val pivot = PlateShapes.PIVOTS.first()
        val onPivot = armor { panel(COLUMNS, ROWS, joint = { pivot }) }
        for (wearpos in
            listOf(Wearpos.Hat, Wearpos.Torso, Wearpos.Legs, Wearpos.Hands, Wearpos.Feet)) {
            val label = FrameLabels(listOf(onPivot), wearpos).of(onPivot.clothFaces())
            assertTrue(label !in PlateShapes.PIVOTS) { "$wearpos" }
        }
    }

    @Test
    fun `armor with very many folds still has a limited number of texture frames`() {
        val rows = (-160..-60 step 4).toList()
        val columns = (-40..40 step 4).toList()
        val folded = armor {
            panel(columns, rows) { x, y -> at(x, y, if ((x + y) / 4 % 2 == 0) -10 else -12) }
        }
        val most = mapOf(Wearpos.Torso to 70, Wearpos.LeftHand to 24, Wearpos.Hat to 24)
        for ((wearpos, frames) in most) {
            val threads = weave(folded, layers = 3, isRobe = false, wearpos = wearpos)
            assertTrue(threads.frames.size in 1..frames) { "$wearpos: ${threads.frames.size}" }
        }
        // All slots together leave some for the armor itself. The client breaks above 255.
        assertTrue(2 * 70 + 4 * 24 < 255)
    }

    @Test
    fun `threads come out the same every time`() {
        val armor = scales(height = 20)
        for (layers in 1..3) {
            val first = weave(armor, layers, isRobe = false)
            assertEquals(first, weave(armor, layers, isRobe = false))
            assertEquals(first, weave(scales(height = 20), layers, isRobe = false))
        }
        assertNotEquals(weave(robe, layers = 1), weave(robe, layers = 2))
    }

    private fun scales(height: Int) = armor {
        for (index in 0 until 4) {
            scale(12 * index, -150, height)
        }
    }

    private fun weave(
        armor: WornModel,
        layers: Int = 1,
        isRobe: Boolean = true,
        isDragonhide: Boolean = false,
        wearpos: Wearpos = Wearpos.Torso,
    ): WornModel {
        val request = request(armor, layers, isRobe, isDragonhide, wearpos)
        return checkNotNull(MetalFabric(JointPlaces(listOf(armor))).create(request))
    }

    private fun request(
        armor: WornModel,
        layers: Int = 1,
        isRobe: Boolean = true,
        isDragonhide: Boolean = false,
        wearpos: Wearpos = Wearpos.Torso,
        cloth: Set<Int> = setOf(CLOTH),
    ): MetalFabric.Request =
        MetalFabric.Request(
            models = listOf(armor),
            sex = PlateShapes.Sex.Man,
            wearpos = wearpos,
            isRobe = isRobe,
            isDragonhide = isDragonhide,
            layers = layers,
            cloth = cloth,
        )

    private fun assertApartAround(isRobe: Boolean, layers: Int) {
        // A wide skirt that is straight, so that every thread has a single texture.
        val skirt = armor {
            val corners = List(36) { Math.toRadians(it * 10.0) }
            fun place(corner: Int, y: Int): Vec {
                val angle = corners[corner % corners.size]
                return at((40 * sin(angle)).roundToInt(), y, 2 - (30 * cos(angle)).roundToInt())
            }
            for (corner in corners.indices) {
                val middle = (place(corner, 0) + place(corner + 1, 0)) * 0.5
                val outward = Vec(middle.x, 0.0, middle.z)
                val columns = listOf(corner, corner + 1)
                panel(columns, listOf(-100, -20), outward, joint = { HIPS }, place = ::place)
            }
        }
        val threads =
            DrawnThread.of(weave(skirt, layers, isRobe, wearpos = Wearpos.Legs)).sortedBy { thread
                ->
                val place = thread.at(-60.0)
                kotlin.math.atan2(place.x, place.z)
            }
        assertTrue(threads.size >= 5)
        for ((index, thread) in threads.withIndex()) {
            assertApart(thread, threads[(index + 1) % threads.size])
        }
    }

    /** Checks two threads at the same height, because the light runs down on both of them. */
    private fun assertApart(first: DrawnThread, second: DrawnThread) {
        val delay = DrawnThread.delay(first.light(-60.0), second.light(-60.0))
        assertTrue(delay > SHORTEST_DELAY) {
            "${first.at(-60.0)} and ${second.at(-60.0)} are lit together: $delay"
        }
    }

    /** If one of the textures goes from one place to the other, next to its left side. */
    private fun WornModel.hasEdge(from: Vec, to: Vec): Boolean {
        val edge = (to - from).unit()
        val inFrames =
            frames.any { frame ->
                val origin = Vec.of(this, frame.origin)
                val down = (Vec.of(this, frame.down) - origin).unit()
                val sideways = (from - origin) - down * ((from - origin) dot down)
                (down dot edge) > 0.999 && (sideways dot sideways) < 0.01
            }
        return inFrames ||
            (0 until faceCount).any { face ->
                val (first, _, third) = corners(face).map { Vec.of(this, it) }
                textureFrames[face] == NONE && first == from && third == to
            }
    }

    /** Where the threads are on faces that have no texture frame. */
    private fun WornModel.edgesWithoutFrame(): List<Pair<Vec, Vec>> =
        (0 until faceCount)
            .filter { textureFrames[it] == NONE }
            .map { face ->
                val (first, _, third) = corners(face).map { Vec.of(this, it) }
                first to third
            }

    /** The two edges at the top and then the two at the bottom, as the light runs around them. */
    private fun Scale.edgesAround(): List<Pair<Vec, Vec>> {
        val (left, right) = top.sortedBy { it.x }
        val (wideLeft, wideRight) = wide.sortedBy { it.x }
        return listOf(wideLeft to left, right to wideRight, tip to wideLeft, wideRight to tip)
    }

    private fun WornModel.corners(face: Int): List<Int> = listOf(a[face], b[face], c[face])

    private fun WornModel.points(): List<Pair<Vec, Int>> =
        (0 until pointCount).map { Vec.of(this, it) to labels[it] }

    /** The places and the joints of every face. They can start at any corner. */
    private fun WornModel.triangles(): List<List<Pair<Vec, Int>>> {
        val points = points()
        return (0 until faceCount).map { face ->
            val corners = corners(face).map(points::get)
            val first =
                corners.indices.minWith(compareBy({ corners[it].first.x }, { corners[it].first.y }))
            List(3) { corners[(first + it) % 3] }
        }
    }

    private fun framePoints(model: WornModel): List<Pair<Vec, Int>> {
        val points = model.points()
        return model.frames.flatMap { listOf(it.origin, it.right, it.down) }.map(points::get)
    }

    /** Returns the same armor with points that no face uses. */
    private fun withPoints(armor: WornModel, points: List<Pair<Vec, Int>>): WornModel =
        WornModel.merge(
            listOf(armor, armor { points.forEach { (place, joint) -> point(place, joint) } })
        )

    private companion object {
        val COLUMNS = listOf(-26, -12, 0, 12, 26)
        val ROWS = listOf(-160, -145, -130, -115, -100)
        const val HIPS = 41
        const val ARM = 20

        /** With less than this, two threads are at least half as bright as possible together. */
        const val SHORTEST_DELAY = 0.2
    }
}
