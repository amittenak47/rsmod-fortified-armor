package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.JointPlaces
import org.rsmod.api.type.updater.fortified.PlateShapes
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.ObjTypeBuilder
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos

class FinishedArmorTest {
    @Test
    fun `metal is a part of the armor and grows with each plate`() {
        val cuirass = cuirass()
        val finished = checkNotNull(finish(cuirass))
        assertEquals(3, finished.size)
        val areas = finished.map { model -> model.metal().sumOf { model.area(it) } }
        assertTrue(areas[0] > 0 && areas[0] < areas[1] && areas[1] < areas[2]) { "$areas" }
        for (model in finished) {
            val own = (0 until model.faceCount) - model.metal().toSet()
            // The armor can still be given other colours, and metal has the one of its texture.
            assertEquals(
                setOf(COLOUR),
                own.filter { model.alphas[it] == 0 }.map { model.colours[it] }.toSet(),
            )
            assertEquals(setOf(NONE), own.map { model.textures[it] }.toSet())
            assertTrue(
                own.sumOf { model.area(it) } <
                    (0 until cuirass.faceCount).sumOf { cuirass.area(it) }
            )
            assertEquals(cuirass.priorities.toSet(), model.priorities.toSet())
        }
    }

    @Test
    fun `the sides of metal have a texture of their own, which enchantments change`() {
        for (model in checkNotNull(finish(cuirass()))) {
            val sides = model.withTexture(FortifiedTextures.STUDS)
            assertTrue(sides.isNotEmpty())
            assertTrue(model.withTexture(FortifiedTextures.MAIN).isNotEmpty())
            // The light is not blended on them, so that the edge looks sharp.
            assertEquals(setOf(1), sides.map { model.renderTypes[it] }.toSet())
        }
    }

    @Test
    fun `a shield has an even rim all around it`() {
        val shield = board()
        val finished = checkNotNull(finish(shield, Wearpos.LeftHand))
        for ((model, width) in finished.zip(listOf(0.07, 0.11, 0.16))) {
            val rim = width * 40
            val metal = model.withTexture(FortifiedTextures.MAIN).flatMap { model.corners(it) }
            val depths = metal.map { (_, y, z) -> minOf(y + 140, -100 - y, z + 20, 20 - z) }
            assertTrue(depths.max() <= rim + 2) { "$depths" }
            for (corner in listOf(-140 to -20, -140 to 20, -100 to -20, -100 to 20)) {
                assertTrue(metal.any { (_, y, z) -> isNear(y to z, corner) }) { "$corner" }
            }
        }
    }

    @Test
    fun `a third of a halo turns to metal with every plate`() {
        val halo = cuirass(rows = 1, height = 4)
        val finished = checkNotNull(finish(halo, Wearpos.Hat, EdgeHint.Halo))
        for ((model, end) in finished.zip(listOf(60.0, 120.0, 180.0))) {
            val turns =
                model
                    .withTexture(FortifiedTextures.MAIN)
                    .flatMap { model.corners(it) }
                    .map { (x, _, z) -> abs(Math.toDegrees(atan2(x.toDouble(), z.toDouble()))) }
            assertEquals(end, turns.max(), 6.0)
        }
    }

    @Test
    fun `the client still turns the body around the same place`() {
        val cuirass = cuirass()
        val pivots = cuirass.pivots()
        assertTrue(pivots.isNotEmpty())
        for (model in checkNotNull(finish(cuirass))) {
            assertEquals(pivots, model.pivots())
        }
    }

    @Test
    fun `there is no result for armor without a place for metal`() {
        assertNull(finish(cuirass(rows = 1, height = 2)))
        // Nothing of this one can be seen from the side.
        assertNull(finish(board(width = 0), Wearpos.LeftHand))
    }

    @Test
    fun `a shield can be as narrow as a spike`() {
        val finished = checkNotNull(finish(board(height = 80, width = 2), Wearpos.LeftHand))
        for (model in finished) assertTrue(model.metal().isNotEmpty())
    }

    @Test
    fun `plain armor and everything that mostly looks like it is not unique`() {
        val plain = obj("Rune platebody", 1, 2)
        val trimmed = obj("Studded body (t)", 5)
        val emblem = obj("Guthix platebody", 1, 2, 3)
        val own = obj("Bandos chestplate", 4)
        val mask = obj("Black mask (10)", 6)
        val mixed = obj("Rock-shell helm", 7, 1)
        val unique = UniqueArmor(listOf(plain, trimmed, emblem, own, mask, mixed))
        val large = cuirass()
        val small = cuirass(rows = 1)
        fun isUnique(vararg models: Pair<Int, WornModel>, style: ArmorStyle = ArmorStyle.Melee) =
            unique.isUnique(style, models.toMap())

        assertFalse(isUnique(1 to large, 2 to small))
        assertFalse(isUnique(5 to large, style = ArmorStyle.Ranged))
        assertFalse(isUnique(1 to large, 2 to small, 3 to small))
        assertTrue(isUnique(4 to large))
        assertTrue(isUnique(6 to large))
        assertTrue(isUnique(7 to large, 1 to small))
        assertFalse(isUnique(4 to large, style = ArmorStyle.Magic))
    }

    @Test
    fun `recoloured armor has the same hint`() {
        val body = obj("Masori body", 1)
        val unique = UniqueArmor(listOf(body, obj("Other body", 2)))
        assertEquals(EdgeHint.Mantle, unique.hint(listOf(1, 5)))
        assertNull(unique.hint(listOf(2)))
    }

    @Test
    fun `some helmets have another hint on women`() {
        val helmet = obj("Dragon full helm", 1).copy(womanwear = 2)
        val unique = UniqueArmor(listOf(helmet, obj("Black slayer helmet (i)", 3)))
        assertNull(unique.hint(listOf(1)))
        assertEquals(EdgeHint.Beast, unique.hint(listOf(2)))
        assertEquals(EdgeHint.Beast, unique.hint(listOf(3)))
    }

    private fun finish(
        armor: WornModel,
        wearpos: Wearpos = Wearpos.Torso,
        hint: EdgeHint? = null,
    ): List<WornModel>? =
        FinishedArmor.create(
            armor = armor,
            wearpos = wearpos,
            style = ArmorStyle.Melee,
            hint = hint,
            counts = 1..3,
            places = JointPlaces(listOf(armor)),
        )

    private fun obj(name: String, vararg models: Int): UnpackedObjType =
        ObjTypeBuilder("test_obj")
            .apply {
                this.name = name
                manwear = models.getOrNull(0)
                manwear2 = models.getOrNull(1)
                manwear3 = models.getOrNull(2)
            }
            .build(id = 1)

    /** A simple breastplate all around the body. */
    private fun cuirass(rows: Int = 5, height: Int = 50): WornModel {
        val columns = 16
        val x = ArrayList<Int>()
        val y = ArrayList<Int>()
        val z = ArrayList<Int>()
        val labels = ArrayList<Int>()
        for (row in 0..rows) {
            for (column in 0 until columns) {
                val turn = 2 * PI * column / columns
                x += (20 * sin(turn)).roundToInt()
                y += -165 + height * row / rows
                z += (-11 * cos(turn)).roundToInt()
                // One of these is in the middle of every row, so metal covers some of them.
                labels += if (column % 4 == 0) 86 else 59
            }
        }
        val faces = ArrayList<List<Int>>()
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val next = (column + 1) % columns
                val (a, b) = row * columns + column to row * columns + next
                faces += listOf(a, a + columns, b)
                faces += listOf(b, a + columns, b + columns)
            }
        }
        return model(x, y, z, labels, faces)
    }

    /**
     * A board on the left arm. It looks to the side, or to the front if it has no [width] there.
     */
    private fun board(height: Int = 40, width: Int = 40): WornModel {
        val steps = (0..4).toList()
        val places =
            steps.flatMap { down ->
                steps.map { across -> -140 + height * down / 4 to (across - 2) * width / 4 }
            }
        val faces =
            steps.dropLast(1).flatMap { down ->
                steps.dropLast(1).flatMap { across ->
                    val corner = 5 * down + across
                    listOf(
                        listOf(corner, corner + 5, corner + 1),
                        listOf(corner + 1, corner + 5, corner + 6),
                    )
                }
            }
        return model(
            x = List(places.size) { if (width == 0) 10 * (it % 5) else 20 },
            y = places.map { it.first },
            z = places.map { it.second },
            labels = List(places.size) { 27 },
            faces = faces,
        )
    }

    private fun model(
        x: List<Int>,
        y: List<Int>,
        z: List<Int>,
        labels: List<Int>,
        faces: List<List<Int>>,
    ): WornModel =
        WornModel(
            x = x.toIntArray(),
            y = y.toIntArray(),
            z = z.toIntArray(),
            labels = labels.toIntArray(),
            weights = emptyList(),
            a = faces.map { it[0] }.toIntArray(),
            b = faces.map { it[1] }.toIntArray(),
            c = faces.map { it[2] }.toIntArray(),
            colours = IntArray(faces.size) { COLOUR },
            renderTypes = IntArray(faces.size),
            priorities = IntArray(faces.size) { 4 },
            alphas = IntArray(faces.size),
            faceLabels = IntArray(faces.size),
            biases = IntArray(faces.size),
            textures = IntArray(faces.size) { NONE },
            textureFrames = IntArray(faces.size) { NONE },
            frames = emptyList(),
        )

    private fun WornModel.metal(): List<Int> =
        withTexture(FortifiedTextures.MAIN) + withTexture(FortifiedTextures.STUDS)

    private fun WornModel.withTexture(texture: Int): List<Int> =
        (0 until faceCount).filter { textures[it] == texture }

    private fun WornModel.corners(face: Int): List<List<Int>> =
        listOf(a[face], b[face], c[face]).map { listOf(x[it], y[it], z[it]) }

    private fun isNear(place: Pair<Int, Int>, other: Pair<Int, Int>): Boolean =
        abs(place.first - other.first) <= 3 && abs(place.second - other.second) <= 3

    private fun WornModel.area(face: Int): Double {
        val (a, b, c) = listOf(a[face], b[face], c[face]).map { listOf(x[it], y[it], z[it]) }
        val (u, v) = listOf(b, c).map { end -> end.zip(a) { to, from -> (to - from).toDouble() } }
        val normal =
            listOf(u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
        return Math.sqrt(normal.sumOf { it * it }) / 2
    }

    private fun WornModel.pivots(): Set<List<Int>> =
        (0 until faceCount)
            .flatMap { listOf(a[it], b[it], c[it]) }
            .filter { labels[it] in PlateShapes.PIVOTS }
            .map { listOf(x[it], y[it], z[it], labels[it]) }
            .toSet()

    private companion object {
        const val COLOUR = 5_000
    }
}
