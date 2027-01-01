package org.rsmod.api.type.updater.fortified

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE

/**
 * The shapes of plates were designed with a program that shows how they look in the game. These
 * tests check that the code here gives exactly the same numbers. The file `shapes.txt` was written
 * by that program. It measures a piece of armor that was made up for this and is not in the game.
 */
class PlateGeometryTest {
    private val sections = Sections(javaClass.getResource("shapes.txt")!!.readText())

    private val piece = WornPiece(listOf(sections.readModel()))

    private val circle = List(8) { it * 45.0 }

    private val arm = piece.limb(sections.all("limb")[0].title.toPlace())
    private val body = piece.limb(sections.all("limb")[1].title.toPlace())

    @Test
    fun `the basic calculations are the same`() {
        val (first, second, third, fourth, fifth) = sections.numbers("numbers")
        val rounded = PlateMath.round(-2.5).toDouble()
        val sin = PlateMath.sin(33.3)
        val cos = PlateMath.cos(-71.9)
        assertEquals(
            first,
            listOf(sin, cos, PlateMath.pow(0.37, 2.2), PlateMath.pow(1.3, 0.9), rounded),
        )

        val positions = listOf(0.0, 4.0, 9.0)
        val values = listOf(1.0, 7.0, -2.0)
        val table = listOf(-3.0, 2.5, 8.1, 99.0).map { PlateMath.table(it, positions, values) }
        val squares = listOf(1.0, 4.0, 9.0, 16.0)
        assertEquals(second, table + PlateMath.share(squares, 0.7))

        val shares = listOf(PlateMath.share(squares, 1.0), PlateMath.share(listOf(2.0, 5.0), 0.3))
        assertEquals(third, Vec(3.0, -4.0, 12.0).unit().toList() + shares)

        val a = Vec(1.5, 2.0, -3.0)
        val b = Vec(0.25, -7.0, 11.0)
        assertEquals(fourth, (a cross b).toList() + (a dot b) + piece.usedPoints.size.toDouble())

        val middle = Vec.middle(Vec(1.0, 2.0, 3.0), Vec(4.0, 5.0, 7.0), Vec(-3.0, 0.5, 0.25))
        assertEquals(fifth, middle.toList() + 0.0 + 0.0)
    }

    @Test
    fun `limbs are measured the same`() {
        assertEquals(3, sections.all("limb").size)
        for ((place, rows) in sections.all("limb").zip(sections.all("rows"))) {
            val limb = piece.limb(place.title.toPlace())
            assertEquals(75, rows.lines.size)
            for (line in rows.lines) {
                val (degrees, height, measured) = line.toDoubles()
                val distance = limb.distance(degrees, height)
                val actual =
                    listOf(degrees, height, limb.measure(degrees, height)) +
                        limb.reach(degrees, height) +
                        distance +
                        limb.distance(degrees, height, area = 1.0) +
                        limb.point(degrees, height, distance).toList()
                assertEquals(line.toDoubles(), actual) { "$degrees, $height: $measured" }
            }
        }
    }

    @Test
    fun `plates are drawn after the last large part of the armor`() {
        val lines = sections.numbers("late")
        assertEquals(4, lines.size)
        for ((base, highest, expected) in lines.map { it.map(Double::toInt) }) {
            assertEquals(expected, piece.priority(base, highest))
        }
        assertTrue(lines.any { it[2] != it[0] } && lines.any { it[2] == it[0] })
    }

    @Test
    fun `all sides are measured the same`() {
        assertEquals(Surface.View.entries.size, sections.all("surface").size)
        for (section in sections.all("surface")) {
            val surface = piece.surface(Surface.View.valueOf(section.title.first()))
            for (line in section.lines) {
                val (x, y) = line.take(2).map(String::toDouble)
                assertEquals(line[2].toDoubleOrNull(), surface.depth(x, y))
                assertEquals(line[3].toDoubleOrNull(), surface.closest(x, y, distance = 2.0))
                assertEquals(line.drop(4).map(String::toDouble), surface.point(x, y, 1.5).toList())
            }
        }
    }

    @Test
    fun `plates around a limb are the same`() {
        val angles = listOf(-70.0, -35.0, 0.0, 35.0, 70.0, 110.0)
        val bumps =
            listOf(
                Limb.Bump(0.0),
                Limb.Bump(1.0, 0.5),
                Limb.Bump(1.5, 1.0),
                Limb.Bump(1.0, 0.5),
                Limb.Bump(0.0),
                Limb.Bump(0.0),
            )
        val rows =
            listOf(Limb.Row(-146.0, 1.5), Limb.Row(-138.0, 2.5, bumps), Limb.Row(-128.0, 1.0))
        assertMesh("plate") { slab(arm.wrap(angles, rows), arm::outward, label(19), priority = 10) }
    }

    @Test
    fun `closed sleeves are the same`() {
        val rows = listOf(Limb.Row(-140.0, 1.0), Limb.Row(-131.0, 2.0), Limb.Row(-120.0, 1.0))
        assertMesh("sleeve") {
            slab(
                arm.wrap(circle, rows),
                arm::outward,
                { row, _ -> if (row == 0) 19 else 20 },
                priority = 10,
                material = Material.METAL.withThickness(1.5),
                isLoop = true,
            )
        }
    }

    @Test
    fun `plates that are closed from the inside are the same`() {
        val rows = listOf(Limb.Row(-150.0, 1.0), Limb.Row(-139.0, 1.8), Limb.Row(-125.0, 1.2))
        assertMesh("back") {
            slab(
                body.wrap(listOf(-60.0, -20.0, 20.0, 60.0), rows),
                body::outward,
                label(40),
                priority = 4,
                back = 2,
                rims = Rims(bottom = false),
            )
        }
    }

    @Test
    fun `plates with a steep rim and other priorities in each column are the same`() {
        val rows = listOf(Limb.Row(-150.0, 1.0), Limb.Row(-139.0, 1.8), Limb.Row(-125.0, 1.2))
        assertMesh("columns") {
            slab(
                body.wrap(listOf(-60.0, -20.0, 20.0, 60.0), rows),
                body::outward,
                label(40),
                priority = 4,
                material = Material(Paint.Metal, Paint.METAL_RIM, rimWidth = 0.6, rimDepth = 2.4),
                back = 1,
                columnPriorities = listOf(4, 10, 7),
            )
        }
    }

    @Test
    fun `studs are the same`() {
        assertMesh("studs") {
            stud(Vec(3.2, -150.0, -14.0), Vec(0.1, -0.2, -1.0), 40, 11, width = 1.9, height = 1.5)
            stud(Vec(3.2, -160.0, 2.0), Vec(0.0, -3.0, 0.1), 41, 10)
        }
    }

    @Test
    fun `ribbons are the same`() {
        val path = listOf(-4.0 to -150.0, 3.0 to -141.5, 14.0 to -139.0, 6.0 to -120.0)
        assertMesh("ribbon") {
            slab(
                Ribbon.grid(path, width = 1.4, ::overBody),
                { Vec(0.0, 0.0, -1.0) },
                label(40),
                priority = 5,
                material = Material(Paint.Colour(1_189), Paint.Colour(1_191), thickness = 1.3),
                rims = Rims(top = false, bottom = false),
            )
        }
    }

    private fun overBody(x: Double, y: Double, lift: Double): Vec {
        val front = piece.surface(Surface.View.Front)
        return front.point(x, y, (front.closest(x, y, distance = 2.0) ?: -9.0) - lift)
    }

    private fun label(label: Int): GridLabels = { _, _ -> label }

    private fun assertMesh(name: String, build: PlateMesh.() -> Unit) {
        val section = sections.all("mesh").single { it.title.first() == name }
        val (points, faces) = section.title.drop(1).map(String::toInt)
        val mesh = PlateMesh().apply(build)
        val numbers = section.lines.map { line -> line.map(String::toInt) }
        val actualPoints =
            mesh.points.zip(mesh.labels) { point, label ->
                point.toList().map(Double::toInt) + label
            }
        assertEquals(numbers.take(points), actualPoints)
        val actualFaces = mesh.faces.map { listOf(it.a, it.b, it.c, number(it.paint), it.priority) }
        assertEquals(numbers.drop(points), actualFaces)
        assertEquals(faces, actualFaces.size)
    }

    /** The program that the shapes were designed with has colours that stand for textures. */
    private fun number(paint: Paint): Int =
        when (paint) {
            Paint.Metal -> 20_672
            Paint.Studs -> 20_704
            is Paint.Colour -> paint.hsl
            is Paint.Hide -> error("Not used here.")
        }

    private fun List<String>.toPlace(): Limb.Place {
        val (x, z, side, farthest, bare) = take(5).map(String::toDouble)
        return Limb.Place(x, z, side, farthest, bare, drop(5).map(String::toInt).toSet())
    }

    private fun List<String>.toDoubles(): List<Double> = map(String::toDouble)

    private fun Vec.toList(): List<Double> = listOf(x, y, z)

    private class Section(val name: String, val title: List<String>, val lines: List<List<String>>)

    /** The file has sections that start with a name, and then lines with numbers. */
    private class Sections(text: String) {
        private val sections = ArrayList<Section>()

        init {
            var lines = ArrayList<List<String>>()
            for (line in text.lines().filter(String::isNotEmpty)) {
                val words = line.split(' ')
                if (words.first().first().isLetter()) {
                    lines = ArrayList()
                    sections += Section(words.first(), words.drop(1), lines)
                } else {
                    lines += words
                }
            }
        }

        fun all(name: String): List<Section> = sections.filter { it.name == name }

        fun numbers(name: String): List<List<Double>> =
            all(name).single().lines.map { line -> line.map(String::toDouble) }

        fun readModel(): WornModel {
            val section = all("model").single()
            val (points, faces) = section.title.map(String::toInt)
            val numbers = section.lines.map { line -> line.map(String::toInt) }
            fun point(part: Int) = IntArray(points) { numbers[it][part] }
            fun face(part: Int) = IntArray(faces) { numbers[points + it][part] }
            return WornModel(
                x = point(0),
                y = point(1),
                z = point(2),
                labels = point(3),
                weights = emptyList(),
                a = face(0),
                b = face(1),
                c = face(2),
                colours = IntArray(faces),
                renderTypes = IntArray(faces),
                priorities = face(3),
                alphas = face(4),
                faceLabels = IntArray(faces),
                biases = IntArray(faces),
                textures = IntArray(faces) { NONE },
                textureFrames = IntArray(faces) { NONE },
                frames = emptyList(),
            )
        }
    }
}
