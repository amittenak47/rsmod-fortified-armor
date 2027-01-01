package org.rsmod.api.type.updater.orbit

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.cache.types.anim.AnimFrame
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedOrbit.Pace
import org.rsmod.game.type.obj.Wearpos

/** Plays all animations of every ring with all of its plates, the same way as the client does. */
class OrbitMotionTest {
    @Test
    fun `the last frame of a loop runs into the first one without a jump`() {
        for ((wearpos, paces) in rings) {
            for (pace in listOf(Pace.Calm, Pace.Running)) {
                val loop = paces.getValue(pace)
                val steps = loop.indices.map { step(loop[it], loop[(it + 1) % loop.size]) }
                val longest = steps.dropLast(1).max()
                assertTrue(steps.last() <= longest) { "$wearpos, $pace: ${steps.last()}" }
                // A tile is 128 units, and the client shows 50 frames per second.
                val limit = if (pace == Pace.Calm) 6 else 17
                assertTrue(longest < limit) { "$wearpos, $pace: $longest" }
                assertTrue(steps.min() > 0.05) { "$wearpos stands still: ${steps.min()}" }
            }
        }
    }

    @Test
    fun `nothing jumps when the player starts or stops running`() {
        for ((wearpos, ring) in OrbitRing.all) {
            val frames = Pace.entries.associateWith { OrbitMotion.frames(ring, it) }
            for (pace in listOf(Pace.SpeedingUp, Pace.SlowingDown)) {
                val before = if (pace == Pace.SpeedingUp) Pace.Calm else Pace.Running
                for (tick in 0 until FortifiedOrbit.LOOP_TICKS) {
                    val first = FortifiedOrbit.firstFrame(pace, tick)
                    // It starts with exactly what would have been shown without it.
                    val expected = frames.getValue(before)[FortifiedOrbit.firstFrame(before, tick)]
                    assertEquals(expected, frames.getValue(pace)[first]) { "$wearpos, $pace" }

                    val own = rings.getValue(wearpos).getValue(pace)
                    val after = rings.getValue(wearpos).getValue(pace.next)
                    val then = FortifiedOrbit.nextPhase(pace, tick)
                    val shown =
                        own.subList(first, first + FortifiedOrbit.TICK_FRAMES) +
                            listOf(after[FortifiedOrbit.firstFrame(pace.next, then)])
                    val longest = shown.zipWithNext(::step).max()
                    assertTrue(longest < 17) { "$wearpos, $pace, $tick: $longest" }
                }
            }
        }
    }

    @Test
    fun `all pieces are where they are meant to be, also after the client has rounded them`() {
        forEachFrame(every = 5) { wearpos, pace, frame, model ->
            val ring = OrbitRing.all.getValue(wearpos)
            val plates = allPlates.getValue(wearpos)
            val (phase, rush) = OrbitMotion.moments(pace)[frame]
            for ((index, joint) in plates.joints.withIndex()) {
                val pose = ring.pose(index, phase, rush)
                val axes = PlateAxes.of(pose.facing, pose.lean, pose.roll)
                for ((number, point) in plates.mesh.points.withIndex()) {
                    if (point.label != index) {
                        continue
                    }
                    val from = Vector(point.x / GRID, point.y / GRID, point.z / GRID)
                    val offset = from - joint.middle * (1 / GRID)
                    val expected =
                        pose.middle +
                            axes.across * (joint.axes.across dot offset) +
                            axes.down * (joint.axes.down dot offset) +
                            axes.out * (joint.axes.out dot offset)
                    val error = (model[number].position - expected).length
                    assertTrue(error < 0.75) { "$wearpos, $pace, $frame, $index: $error" }
                }
            }
        }
    }

    @Test
    fun `pieces stay around the player and above the ground`() {
        forEachFrame(every = 1) { wearpos, pace, frame, model ->
            val ring = OrbitRing.all.getValue(wearpos)
            for (point in model) {
                val (x, y, z) = point.position
                val description = "$wearpos, $pace, $frame, ${point.label}: ${point.position}"
                val distance = hypot(x, z)
                val length = ring.pieces[point.label].path.length
                // Players lean forward while they run.
                val limit = if (pace == Pace.Calm) length * 1.4 else length * 1.6 + 40
                assertTrue(distance < limit) { description }
                assertTrue(y < 3) { "In the ground: $description" }
                assertTrue(y > -285) { "Too high: $description" }
            }
        }
    }

    @Test
    fun `no piece goes through a player who stands still`() {
        for ((wearpos, paces) in rings) {
            for ((frame, model) in paces.getValue(Pace.Calm).withIndex()) {
                for ((index, piece) in model.groupBy { it.label }) {
                    val positions = piece.map { it.position }
                    val middle = positions.reduce(Vector::plus) * (1.0 / positions.size)
                    val inside = positions + positions.map { (it + middle) * 0.5 } + middle
                    for ((name, box) in body) {
                        val gap = inside.minOf(box::distanceTo)
                        assertTrue(gap > 2) { "$wearpos, $frame, $index, $name: $gap" }
                    }
                }
            }
        }
    }

    @Test
    fun `every piece has a path of its own`() {
        for (ring in OrbitRing.all.values) {
            val paths = ring.pieces.map { it.path }
            assertEquals(paths.size, paths.map { it.tilt to it.tiltTo }.toSet().size)
            // They neither all go the same way around nor all at the same speed.
            assertTrue(paths.any { it.turns > 0 } && paths.any { it.turns < 0 })
            assertTrue(paths.map { abs(it.turns) }.toSet().size > 1)
        }
    }

    @Test
    fun `all pieces of fewer plates are on the same paths`() {
        for ((wearpos, ring) in OrbitRing.all) {
            val all = ring.model(FortifiedObjs.MAX_PLATES)
            for (plates in 1 until FortifiedObjs.MAX_PLATES) {
                val some = ring.model(plates)
                assertTrue(some.points.size < all.points.size) { "$wearpos, $plates" }
                for ((index, point) in some.points.withIndex()) {
                    assertEquals(all.points[index].toList(), point.toList())
                    assertEquals(all.labels[index], some.labels[index])
                }
                // The client has to get along with joints that are not in the model.
                val frame = OrbitMotion.frames(ring, Pace.Running)[100]
                val moved = some.animate(OrbitMotion.base, frame)
                val expected =
                    rings.getValue(wearpos).getValue(Pace.Running)[100].take(some.points.size)
                assertEquals(expected.map { it.position }, moved.toPoints().map { it.position })
            }
        }
    }

    @Test
    fun `the client can draw all rings at the same time`() {
        // The client has space for 2000 faces of this priority. It only counts the ones that face
        // the
        // camera, so this leaves enough of them for the armor and the weapon.
        val faces = OrbitRing.all.values.sumOf { it.model(FortifiedObjs.MAX_PLATES).faces.size }
        assertEquals(1992, faces)
        for (ring in OrbitRing.all.values) {
            assertEquals(10, ring.model(FortifiedObjs.MAX_PLATES).priority)
        }
    }

    @Test
    fun `the numbers in the frames are small`() {
        for (ring in OrbitRing.all.values) {
            val frames = Pace.entries.flatMap { OrbitMotion.frames(ring, it) }
            assertEquals(2100, frames.size)
            val numbers = frames.flatMap(AnimFrame::changes).flatMap { listOf(it.x, it.y, it.z) }
            assertTrue(numbers.filterNotNull().all { it in -16_384..16_383 })
        }
    }

    private class Point(val label: Int, val position: Vector)

    private class Box(val from: Vector, val to: Vector) {
        fun distanceTo(point: Vector): Double =
            Vector(
                    point.x - point.x.coerceIn(from.x, to.x),
                    point.y - point.y.coerceIn(from.y, to.y),
                    point.z - point.z.coerceIn(from.z, to.z),
                )
                .length
    }

    private companion object {
        private const val GRID = OrbitMesh.GRID.toDouble()

        /** How much space the bare head and body of the player take up in the game. */
        private val body =
            mapOf(
                "head" to Box(Vector(-11.0, -196.0, -20.0), Vector(11.0, -164.0, 4.0)),
                "chest" to Box(Vector(-18.0, -165.0, -13.0), Vector(18.0, -114.0, 11.0)),
                "legs" to Box(Vector(-17.0, -114.0, -9.0), Vector(17.0, -18.0, 12.0)),
            )

        private val allPlates: Map<Wearpos, OrbitPlates> by lazy {
            OrbitRing.all.mapValues { OrbitPlates.create(it.value, FortifiedObjs.MAX_PLATES) }
        }

        private val rings: Map<Wearpos, Map<Pace, List<List<Point>>>> by lazy {
            OrbitRing.all.mapValues { (_, ring) ->
                val model = ring.model(FortifiedObjs.MAX_PLATES)
                Pace.entries.associateWith { pace ->
                    OrbitMotion.frames(ring, pace).map {
                        model.animate(OrbitMotion.base, it).toPoints()
                    }
                }
            }
        }

        private fun forEachFrame(
            every: Int,
            check: (Wearpos, Pace, frame: Int, List<Point>) -> Unit,
        ) {
            for ((wearpos, paces) in rings) {
                for ((pace, frames) in paces) {
                    for (frame in frames.indices step every) {
                        check(wearpos, pace, frame, frames[frame])
                    }
                }
            }
        }

        private fun OrbitRing.model(plates: Int): ClientModel =
            ClientModel.decode(OrbitPlates.create(this, plates).mesh.encode())

        private fun ClientModel.toPoints(): List<Point> =
            points.zip(labels) { (x, y, z), label ->
                Point(label, Vector(x / GRID, y / GRID, z / GRID))
            }

        /** How far the point that moves the most goes. */
        private fun step(from: List<Point>, to: List<Point>): Double =
            from.zip(to) { a, b -> (a.position - b.position).length }.max()
    }
}
