package org.rsmod.content.skills.smithing

import java.nio.ByteBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.content.skills.smithing.configs.ShardModels
import org.rsmod.game.type.obj.UnpackedObjType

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
        val material =
            setOf(ShardModels.MATERIAL, ShardModels.MATERIAL_LIGHT, ShardModels.MATERIAL_DARK)
        assertColours("metal_shards_model", metal)
        assertColours("armor_plate_model", metal)
        assertColours("fortified_plate_model", metal)
        assertColours("blighted_fortified_plate_model", metal)
        assertColours("enchanted_fortified_plate_model", metal + gem)
        assertColours("gem_studs_model", gem)
        assertColours("metal_fabric_model", metal + material)
        assertColours("blighted_metal_fabric_model", metal + material)
        assertColours("enchanted_metal_fabric_model", metal + material + gem)
        assertColours("mystic_fabric_model", material)
    }

    @Test
    fun `blighted plates are darker and have no rivets`() {
        // Only the rivets have the colour of the shine.
        val rivet = ShardModels.METAL_SHINE
        assertTrue(rivet in load("fortified_plate_model").faceColours)
        assertTrue(rivet !in load("blighted_fortified_plate_model").faceColours)

        val objs = TestObjs.built().associateBy { it.internalNameValue }
        for (metal in ShardMetal.entries) {
            val normal = objs.getValue(metal.fortifiedPlate.internalNameValue)
            val blighted = objs.getValue(metal.blightedPlate.internalNameValue)
            assertEquals(ShardModels.BLIGHTED_FORTIFIED_PLATE, blighted.model) { blighted.name }
            assertEquals(normal.ambient, blighted.ambient) { blighted.name }
            assertDarker(normal, blighted)
        }
    }

    @Test
    fun `blighted fabric is darker, and only enchanted fabric has the studs of its gem`() {
        val gem = setOf(ShardModels.GEM, ShardModels.GEM_LIGHT, ShardModels.GEM_DARK)
        assertEquals(gem, load("enchanted_metal_fabric_model").faceColours.toSet() intersect gem)
        for (name in listOf("metal_fabric_model", "blighted_metal_fabric_model")) {
            assertTrue(load(name).faceColours.none { it in gem }) { name }
        }

        val objs = TestObjs.built().associateBy { it.internalNameValue }
        for (fabric in Reinforcement.fabrics) {
            val normal = objs.getValue(fabric.normal.internalNameValue)
            val blighted = objs.getValue(fabric.blighted.internalNameValue)
            val enchanted = objs.getValue(fabric.enchanted.internalNameValue)
            assertDarker(normal, blighted)
            assertEquals(normal.recolD.toList(), enchanted.recolD.toList().dropLast(3))
            val plate = objs.getValue(fabric.metal.enchantedPlate.internalNameValue)
            assertEquals(plate.recolD.toList().takeLast(3), enchanted.recolD.toList().takeLast(3))
        }
    }

    @Test
    fun `metal fabric is called after its metal and material`() {
        val objs = TestObjs.built().associateBy { it.internalNameValue }
        fun names(metal: ShardMetal, material: FabricMaterial): List<String> {
            val fabric = Reinforcement.fabric(metal, material)
            return listOf(fabric.normal, fabric.blighted, fabric.enchanted).map {
                objs.getValue(it.internalNameValue).name
            }
        }
        assertEquals(
            listOf(
                "Runite fabric (black)",
                "Blighted runite fabric (black)",
                "Runite fabric (black) (e)",
            ),
            names(ShardMetal.Runite, FabricMaterial.Black),
        )
        assertEquals(
            listOf(
                "Iron fabric (mystic)",
                "Blighted iron fabric (mystic)",
                "Iron fabric (mystic) (e)",
            ),
            names(ShardMetal.Iron, FabricMaterial.Mystic),
        )
        val mystic = objs.getValue("mystic_fabric")
        assertEquals("Mystic fabric", mystic.name)
        assertTrue(mystic.stackable)
        assertEquals(106, objs.values.map { it.name }.toSet().size)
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

    /** Checks that the colours are the same ones, only with much less light. */
    private fun assertDarker(normal: UnpackedObjType, blighted: UnpackedObjType) {
        assertEquals(normal.recolS.toList(), blighted.recolS.toList()) { blighted.name }
        for ((light, dark) in normal.recolD.zip(blighted.recolD)) {
            assertEquals(light.toInt() shr 7, dark.toInt() shr 7) { blighted.name }
            val before = light.toInt() and 0x7f
            val after = dark.toInt() and 0x7f
            // Half a step more, because there are only whole numbers.
            val darkest = maxOf(2.0, 0.6 * before + 0.5)
            assertTrue(after in 2..darkest.toInt()) { "${blighted.name}: $before, $after" }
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
