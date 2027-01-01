package org.rsmod.api.type.updater.fortified

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPInputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.api.type.updater.fortified.shape.ArmorPlates
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.Wearpos

/**
 * Compares the plates on all armor with a file from the program that they were designed with. The
 * file is made from the real game, so it is not a part of this project, and these tests are skipped
 * without it. Its place is given to Gradle with `-Dfortified.reference=<path>`.
 */
class ReferenceShapesTest {
    private val cachePath = Path.of(".data", "cache", "vanilla")

    /** Everything that the file says about one shape. */
    private data class Shape(
        val points: List<Int>,
        val labels: List<Int>,
        val faces: List<Int>,
        val colours: List<Int>,
        val priorities: List<Int>,
        val smooth: List<Int>,
    ) {
        fun differences(other: Shape): List<String> = buildList {
            if (points != other.points) add("points")
            if (labels != other.labels) add("labels")
            if (faces != other.faces) add("faces")
            if (colours != other.colours) add("colours")
            if (priorities != other.priorities) add("priorities")
            if (smooth != other.smooth) add("smooth")
        }
    }

    @Test
    fun `all shapes are exactly the same as in the reference`() {
        val reference = readReference()
        val colours = reference["colours"].properties().associate { it.key to it.value.intValue() }
        val shapes = reference["shapes"].map(::readShape)
        val pieces = reference["pieces"].filter { it["kind"].textValue() == SOLID }
        val models = readModels(pieces.flatMap { it["models"].ints() }.toSet())

        val results = pieces.inParallel { piece -> compare(piece, models, shapes, colours) }
        val compared = results.flatMap { it.keys }.toSet() - NOTHING
        val different = results.flatMap { it.entries }.filter { it.value.isNotEmpty() }
        val differentShapes = different.map { it.key }.toSet()
        // Some were only for metal fabric, which is not made from shapes anymore.
        val expected = pieces.flatMap { it["plates"].ints() }.toSet() - NOTHING
        println(
            "${pieces.size} pieces. ${compared.size} of ${expected.size} shapes compared, " +
                "${compared.size - differentShapes.size} are equal."
        )
        println("Differences: ${different.flatMap { it.value }.groupingBy { it }.eachCount()}")
        assertEquals(emptyList<String>(), different.take(20).map { "${it.key}: ${it.value}" })
        assertEquals(expected, compared)
        assertTrue(compared.size > 2_500)
    }

    @Test
    fun `the hide on all ranged armor has the same colours as in the reference`() {
        val reference = readReference()
        val expected =
            reference["hide"].properties().associate { it.key.toInt() to it.value.ints() }
        val objs = Cache.open(cachePath).use { ObjTypeDecoder.decodeAll(it) }
        val armor = expected.keys.map(objs::getValue)
        fun wornModels(id: Int) =
            with(objs.getValue(id)) { listOf(manwear, manwear2, manwear3).takeWhile { it != -1 } }
        val models = readModels(expected.keys.flatMap(::wornModels).toSet())
        val actual =
            armor.associate { type ->
                val colours =
                    ArmorColours(
                        models = wornModels(type.id).map(models::getValue),
                        replaced = type.recolS.map { it.toInt() and 0xFFFF },
                        replacements = type.recolD.map { it.toInt() and 0xFFFF },
                    )
                type.id to HIDE.map(colours.hide::getValue)
            }
        println("${actual.size} pieces of ranged armor, ${actual.values.toSet().size} colours.")
        assertEquals(expected, actual)
        assertTrue(actual.size > 200)
    }

    /** Returns the differences for the numbers of all shapes of this piece. */
    private fun compare(
        piece: JsonNode,
        models: Map<Int, WornModel>,
        shapes: List<Shape>,
        colours: Map<String, Int>,
    ): Map<Int, List<String>> {
        val offset = piece["offset"].intValue()
        val worn = WornPiece(piece["models"].ints().map { models.getValue(it).movedBy(offset) })
        return piece["plates"]
            .ints()
            .mapIndexed { index, number ->
                val request =
                    PlateShapes.Request(
                        piece = worn,
                        sex = PlateShapes.Sex.valueOf(piece["sex"].capitalized()),
                        wearpos = checkNotNull(Wearpos[piece["slot"].intValue()]),
                        style = ArmorStyle.valueOf(piece["style"].capitalized()),
                        plates = index + 1,
                    )
                val mesh = ArmorPlates.create(request)?.takeIf { it.faces.isNotEmpty() }
                val expected = shapes.getOrNull(number)
                number to
                    when {
                        mesh == null && expected == null -> emptyList()
                        mesh == null || expected == null -> listOf("everything")
                        else -> mesh.toShape(colours).differences(expected)
                    }
            }
            .toMap()
    }

    private fun PlateMesh.toShape(colours: Map<String, Int>): Shape =
        Shape(
            points = points.flatMap { listOf(it.x.toInt(), it.y.toInt(), it.z.toInt()) },
            labels = labels,
            faces = faces.flatMap { listOf(it.a, it.b, it.c) },
            colours = faces.map { colour(it.paint, colours) },
            priorities = faces.map { it.priority },
            smooth = faces.map { if (it.paint.isSmooth) 1 else 0 },
        )

    /** The file has made up colours for everything that depends on the plate or on the armor. */
    private fun colour(paint: Paint, colours: Map<String, Int>): Int =
        when (paint) {
            Paint.Metal -> colours.getValue("METAL")
            Paint.Studs -> colours.getValue("RIVET")
            is Paint.Hide -> colours.getValue(HIDE_NAMES[HIDE.indexOf(paint)])
            is Paint.Colour -> paint.hsl
        }

    private fun readReference(): JsonNode {
        val path = System.getProperty("fortified.reference").orEmpty()
        assumeTrue(path.isNotEmpty()) { "There is no reference to compare with." }
        return GZIPInputStream(Files.newInputStream(Path.of(path))).use(ObjectMapper()::readTree)
    }

    private fun readShape(node: JsonNode): Shape =
        Shape(
            points = node["v"].ints(),
            labels = node["lab"].ints(),
            faces = node["f"].ints(),
            colours = node["col"].ints(),
            priorities = node["pri"].ints(),
            smooth = node["smooth"].ints(),
        )

    private fun readModels(ids: Set<Int>): Map<Int, WornModel> =
        Cache.open(cachePath).use { cache ->
            ids.associateWith { id ->
                val buf = cache.read(Js5Archives.MODELS, id, file = 0)
                val data = ByteArray(buf.readableBytes()).also(buf::readBytes)
                buf.release()
                WornModelDecoder.decode(data)
            }
        }

    private fun JsonNode.ints(): List<Int> = map(JsonNode::intValue)

    private fun JsonNode.capitalized(): String = textValue().replaceFirstChar(Char::uppercase)

    private companion object {
        /** The other kind in the file is an older look of metal fabric. */
        const val SOLID = "solid"

        /** The number for pieces that no plates fit on. */
        const val NOTHING = -1

        /** In the order of the file. */
        val HIDE =
            listOf(
                Paint.Hide.Flap,
                Paint.Hide.FlapRim,
                Paint.Hide.Line,
                Paint.Hide.LineRim,
                Paint.Hide.Body,
            )
        val HIDE_NAMES = listOf("CLOTH", "CLOTH2", "FAB", "FAB2", "BODY")
    }
}
