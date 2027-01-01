package org.rsmod.api.type.updater.fortified.edges

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPInputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.type.updater.fortified.WornModel
import org.rsmod.api.type.updater.fortified.WornModelDecoder
import org.rsmod.api.type.updater.fortified.inParallel
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.Wearpos

/**
 * Compares armor with [ReinforcedEdges] with a file from the program that it was designed with. The
 * file is made from the real game, so it is not a part of this project, and this test is skipped
 * without it. Its place is given to Gradle with `-Dfortified.edges=<path>`.
 */
class ReferenceEdgesTest {
    private val cachePath = Path.of(".data", "cache", "vanilla")

    /** Everything that the file says about one piece with its metal. */
    private inner class Shape(
        val points: List<Int>,
        val labels: List<Int>,
        val faces: List<Int>,
        val colours: List<Int>,
        val priorities: List<Int>,
        val renderTypes: List<Int>,
        val alphas: List<Int>,
        val textures: List<Int>,
        val share: Double?,
    ) {
        fun differences(other: Shape): List<String> = buildList {
            if (triangles() != other.triangles()) add("faces")
            if (share != null && share != other.share) add("share")
        }

        /**
         * Returns all faces sorted. If two ways to divide a face are equally good, then the last
         * digit of a number decides which point comes first. That is not the same on all systems,
         * and it does not matter.
         */
        private fun triangles(): List<List<Int>> =
            colours.indices
                .map { face ->
                    val corners =
                        List(3) {
                            val point = faces[3 * face + it]
                            points.subList(3 * point, 3 * point + 3) + labels[point]
                        }
                    val first = (0..2).minWith { a, b -> order.compare(corners[a], corners[b]) }
                    val look = listOf(colours, priorities, renderTypes, alphas, textures)
                    List(3) { corners[(first + it) % 3] }.flatten() + look.map { it[face] }
                }
                .sortedWith(order)
    }

    private val order: Comparator<List<Int>> = Comparator { a, b ->
        a.indices.firstOrNull { a[it] != b[it] }?.let { a[it].compareTo(b[it]) } ?: 0
    }

    private class Difference(val name: String, val parts: List<String>)

    @Test
    fun `all armor with metal edges is exactly the same as in the reference`() {
        val reference = readReference()
        val shapes = reference["shapes"].map(::readShape)
        val pieces = reference["pieces"].toList()
        val models = readModels(pieces.flatMap { it["models"].ints() }.toSet())

        val different = pieces.inParallel { compare(it, models, shapes) }.flatten()
        val count = pieces.sumOf { it["plates"].size() }
        println("$count shapes of ${pieces.size} pieces. ${count - different.size} are equal.")
        val parts = different.flatMap { it.parts }.groupingBy { it }.eachCount()
        println("Differences: $parts")
        assertEquals(emptyList<String>(), different.take(40).map { "${it.name}: ${it.parts}" })
    }

    private fun compare(
        piece: JsonNode,
        models: Map<Int, WornModel>,
        shapes: List<Shape>,
    ): List<Difference> {
        val offset = piece["offset"].intValue()
        val armor = WornModel.merge(piece["models"].ints().map(models::getValue)).movedBy(offset)
        val edges =
            ReinforcedEdges(
                armor = armor,
                wearpos = checkNotNull(Wearpos[piece["slot"].intValue()]),
                style = ArmorStyle.valueOf(piece["style"].textValue().capitalized()),
                hint = piece["hint"].textValue()?.let { hint(it) },
            )
        return piece["plates"].ints().mapIndexedNotNull { index, number ->
            val actual = edges.create(plates = index + 1)?.toShape(armor)
            val expected = shapes.getOrNull(number)
            val parts =
                when {
                    actual == null && expected == null -> emptyList()
                    actual == null || expected == null -> listOf("everything")
                    else -> actual.differences(expected)
                }
            val name = "${piece["name"].textValue()} ${piece["sex"].textValue()} ${index + 1}"
            if (parts.isEmpty()) null else Difference("$name ${piece["models"].ints()}", parts)
        }
    }

    private fun ReinforcedEdges.Result.toShape(from: WornModel): Shape {
        val colours = ArmorFaces(from).colours
        return Shape(
            points = armor.points.flatMap { listOf(it.x, it.y, it.z) },
            labels = armor.labels,
            faces = armor.faces.flatMap { listOf(it.a, it.b, it.c) },
            colours =
                armor.faces.map {
                    when {
                        it.isSide -> SIDE
                        it.isMetal -> METAL
                        else -> colours[it.source]
                    }
                },
            priorities = armor.faces.map { it.priority },
            renderTypes = armor.faces.map { if (it.isSmooth) 0 else 1 },
            alphas = armor.faces.map { it.alpha },
            textures =
                armor.faces.map { if (it.isMetal) WornModel.NONE else from.textures[it.source] },
            share = share,
        )
    }

    private fun readReference(): JsonNode {
        val path = System.getProperty("fortified.edges").orEmpty()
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
            renderTypes = node["rt"].ints(),
            alphas = node["alpha"].ints(),
            textures = node["tex"].ints(),
            share = node["share"].doubleValue(),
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

    /** Hints have a space between their words in the file. */
    private fun hint(name: String): EdgeHint =
        EdgeHint.valueOf(name.split(' ').joinToString("") { it.capitalized() })

    private fun JsonNode.ints(): List<Int> = map(JsonNode::intValue)

    private fun String.capitalized(): String = replaceFirstChar(Char::uppercase)

    private companion object {
        /** The colours that the file has for metal. */
        const val METAL = 20672
        const val SIDE = 20704
    }
}
