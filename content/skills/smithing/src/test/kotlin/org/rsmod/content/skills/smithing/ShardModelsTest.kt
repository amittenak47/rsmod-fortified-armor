package org.rsmod.content.skills.smithing

import java.nio.ByteBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.content.skills.smithing.configs.ShardModels

/** Checks the model files that the inventory icons are drawn from. */
class ShardModelsTest {
    @Test
    fun `every model file can be read to the end`() {
        for (name in ShardModels.names.keys) {
            val model = load(name)
            assertTrue(model.vertices in 1..2_000) { name }
            assertTrue(model.faceColours.isNotEmpty()) { name }
        }
    }

    @Test
    fun `models only use the colours that are replaced, and black for the pins and gaps`() {
        val metal =
            setOf(
                ShardModels.METAL,
                ShardModels.METAL_LIGHT,
                ShardModels.METAL_DARK,
                ShardModels.METAL_SHINE,
            )
        val gem = setOf(ShardModels.GEM, ShardModels.GEM_LIGHT, ShardModels.GEM_DARK)
        assertColours("metal_shards_model", metal)
        assertColours("armor_plate_model", metal)
        assertColours("fortified_plate_model", metal)
        assertColours("enchanted_fortified_plate_model", metal + gem)
        assertColours("gem_studs_model", gem)
    }

    @Test
    fun `replacing one colour after the other ends up with the right colours`() {
        for (type in TestObjs.built()) {
            val sources = type.recolS.map { it.toInt() and 0xffff }
            val wanted = type.recolD.map { it.toInt() and 0xffff }
            val recolours = sources.zip(wanted)
            for ((source, colour) in recolours) {
                // The client goes through the list once and changes all faces of a colour, also
                // the ones that got that colour from an earlier entry.
                val shown = recolours.fold(source) { c, (from, to) -> if (c == from) to else c }
                assertEquals(colour, shown) { type.name }
            }
            val model = ShardModels.names.entries.first { it.value == type.model }.key
            val greys = load(model).faceColours.toSet() - sources.toSet()
            assertTrue(greys.all { it in 0..127 }) { type.name }
        }
    }

    private fun assertColours(name: String, replaced: Set<Int>) {
        val colours = load(name).faceColours.toSet()
        val fixed = colours - replaced
        // Everything else has no hue or saturation. (i.e., grey or black)
        assertTrue(fixed.all { it in 0..127 }) { "$name: $fixed" }
        assertTrue(colours.any { it in replaced }) { name }
    }

    private class Model(val vertices: Int, val faceColours: List<Int>)

    /** Reads the parts of the client's "old" model format that are needed here. */
    private fun load(name: String): Model {
        val input = checkNotNull(ShardModels::class.java.getResourceAsStream("models/$name"))
        val bytes = input.use { it.readAllBytes() }
        val footer = ByteBuffer.wrap(bytes, bytes.size - FOOTER, FOOTER)
        val vertices = footer.getShort().toInt()
        val faces = footer.getShort().toInt()
        val textures = footer.get().toInt()
        val hasRenderTypes = footer.get().toInt() == 1
        val hasPriorities = footer.get().toInt() == -1
        val otherOptions = List(3) { footer.get().toInt() }
        val coords = List(3) { footer.getShort().toInt() }
        val indices = footer.getShort().toInt()
        assertEquals(0, textures)
        assertEquals(listOf(0, 0, 0), otherOptions)

        var colours = vertices + faces + indices
        if (hasRenderTypes) colours += faces
        if (hasPriorities) colours += faces
        assertEquals(bytes.size - FOOTER, colours + faces * 2 + coords.sum())
        val buffer = ByteBuffer.wrap(bytes, colours, faces * 2)
        return Model(vertices, List(faces) { buffer.getShort().toInt() and 0xffff })
    }

    private companion object {
        private const val FOOTER = 18
    }
}
