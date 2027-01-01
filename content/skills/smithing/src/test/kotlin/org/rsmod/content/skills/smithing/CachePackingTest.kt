package org.rsmod.content.skills.smithing

import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled
import java.nio.file.Path
import kotlin.io.path.createDirectory
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.openrs2.cache.Cache
import org.openrs2.cache.DiskStore
import org.openrs2.cache.Store
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.api.cache.types.obj.ObjTypeEncoder
import org.rsmod.api.cache.util.EncoderContext
import org.rsmod.api.testing.factory.objTypeFactory
import org.rsmod.api.type.builders.clientscript.ClientScriptCollector
import org.rsmod.api.type.builders.model.ModelCollector
import org.rsmod.api.type.builders.synth.SynthCollector
import org.rsmod.api.type.symbols.name.NameMapping
import org.rsmod.api.type.updater.FortifiedObjPacker
import org.rsmod.api.type.updater.TypeUpdaterClientResources
import org.rsmod.content.skills.smithing.configs.PlateClientScripts
import org.rsmod.content.skills.smithing.configs.PlateSounds
import org.rsmod.content.skills.smithing.configs.ShardModels
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.ParamMap

/** Packs the new things into an empty cache, the same way as the server does when it starts. */
class CachePackingTest {
    @Test
    fun `client scripts, models and synths can be read back from both caches`(
        @TempDir directory: Path
    ) {
        val paths = listOf("js5", "game").map { directory.resolve(it).createDirectory() }
        for (path in paths) {
            DiskStore.create(path).use { it.create(Store.ARCHIVESET) }
        }
        val names =
            NameMapping(
                clientscripts = TestSymbols.read("clientscript"),
                models = TestSymbols.read("model"),
                synths = TestSymbols.read("synth"),
            )
        val updater =
            TypeUpdaterClientResources(
                paths[0],
                paths[1],
                ClientScriptCollector(names),
                ModelCollector(names),
                SynthCollector(names),
            )
        // The server does this again on every start that has something new to pack.
        repeat(2) {
            updater.updateAll(listOf(PlateClientScripts), listOf(ShardModels), listOf(PlateSounds))
        }

        for (path in paths) {
            Cache.open(path).use { cache ->
                for ((name, id) in ShardModels.names) {
                    assertPacked(cache, Js5Archives.MODELS, id, "models/$name")
                }
                val burst = names.synths.getValue(PlateSounds.PLATE_BURST)
                assertPacked(cache, Js5Archives.SYNTHS, burst, "synths/${PlateSounds.PLATE_BURST}")
                for (name in scripts) {
                    val id = names.clientscripts.getValue(name)
                    assertPacked(cache, Js5Archives.CLIENTSCRIPTS, id, "cs2/$name")
                }
            }
        }
    }

    @Test
    fun `the client reads the same obj icons as the ones that are set up here`() {
        val context = EncoderContext.client(emptySet(), emptySet(), emptySet())
        val built = TestObjs.built()
        // 30 for the plates, 75 pieces of metal fabric and the mystic fabric.
        assertEquals(106, built.size)
        for (type in built) {
            val buffer = Unpooled.buffer()
            ObjTypeEncoder.encodeJs5(type, buffer, context)
            buffer.writeByte(0)
            val read = ObjTypeDecoder.decode(buffer).build(-1)
            assertEquals(type.name, read.name)
            assertEquals(type.model, read.model)
            assertEquals(type.recolS.toList(), read.recolS.toList())
            assertEquals(type.recolD.toList(), read.recolD.toList())
            assertEquals(type.stackable, read.stackable)
            assertEquals(type.ambient, read.ambient)
            val camera = listOf(type.zoom2d, type.xan2d, type.yan2d, type.zan2d, type.xof2d)
            val readCamera = listOf(read.zoom2d, read.xan2d, read.yan2d, read.zan2d, read.xof2d)
            assertEquals(camera, readCamera)
        }
    }

    @Test
    fun `armor is packed for the client once for every number of plates`(@TempDir directory: Path) {
        val objs =
            listOf(
                    armor(1_127, "Rune platebody"),
                    armor(27_229, "Masori body"),
                    armor(27_238, "Masori body (f)"),
                    objTypeFactory.create(100) { name = "Coins" },
                )
                .associateBy { it.id }
        DiskStore.create(directory).use { it.create(Store.ARCHIVESET) }
        val clientParams = setOf(FortifiedObjs.FORTIFY_PARAM, FortifiedObjs.UNFORTIFY_PARAM)
        val context = EncoderContext.client(clientParams, emptySet(), emptySet())
        Cache.open(directory).use { FortifiedObjPacker.encodeAll(it, objs, context) }

        val read = Cache.open(directory).use { ObjTypeDecoder.decodeAll(it) }
        val names = listOf("Rune platebody (f)", "Masori body (fortified)", "Masori body (f++)")
        val expected =
            names
                .flatMapIndexed { index, name ->
                    (1..FortifiedObjs.MAX_PLATES).map { FortifiedObjs.copyId(index, it) to name }
                }
                .toMap()
        assertEquals(listOf(45_000, 45_001, 45_002, 45_006), expected.keys.take(4))
        // The normal armor is packed again as well, because its menu has a new option.
        val normal = objs.keys - 100
        assertEquals(expected, (read - normal).mapValues { it.value.name }.toSortedMap())
        assertEquals(normal, read.keys.filter { it < FortifiedObjs.copyId(0, 1) }.toSet())
        for ((id, type) in read) {
            val plates = if (id in normal) 0 else (id - FortifiedObjs.copyId(0, 1)) % 6 + 1
            val options = type.paramMap?.primitiveMap.orEmpty()
            val fortify = if (plates < FortifiedObjs.MAX_PLATES) FortifiedObjs.FORTIFY else null
            val unfortify = if (plates > 0) FortifiedObjs.UNFORTIFY else null
            assertEquals(fortify, options[FortifiedObjs.FORTIFY_PARAM]) { "$id: $options" }
            assertEquals(unfortify, options[FortifiedObjs.UNFORTIFY_PARAM]) { "$id: $options" }
        }
        for (type in (read - normal).values) {
            assertEquals(MODEL, type.model)
            assertEquals(MODEL + 1, type.manwear)
            assertEquals(Wearpos.Torso.slot, type.wearpos1)
            assertEquals(listOf<Short>(10), type.recolS.toList())
            assertEquals(listOf<Short>(20), type.recolD.toList())
            assertEquals(listOf<Short>(30), type.retexS.toList())
            assertEquals(listOf<Short>(40), type.retexD.toList())
            assertEquals("Wear", type.iop[1])
            assertFalse(type.stockmarket)
        }
    }

    @Test
    fun `packing stops if another obj has an id that is meant for the copies`() {
        val objs = listOf(armor(1_127, "Rune platebody"), armor(51_000, "New armor"))
        val error =
            assertThrows<IllegalStateException> {
                FortifiedObjPacker.createCopies(objs.associateBy { it.id })
            }
        assertTrue("51000 (New armor)" in checkNotNull(error.message))
    }

    private fun armor(id: Int, name: String): UnpackedObjType =
        objTypeFactory.create(id) {
            this.name = name
            this.model = MODEL
            this.manwear = MODEL + 1
            this.wearpos1 = Wearpos.Torso.slot
            this.recolS[0] = 10
            this.recolD[0] = 20
            this.retexS[0] = 30
            this.retexD[0] = 40
            this.iop[1] = "Wear"
            this.stockmarket = true
            // Only armor with attack or defence bonuses can have plates.
            this.paramMap = ParamMap(mapOf(STAB_DEFENCE to 10), mapOf(STAB_DEFENCE to 10))
        }

    private fun assertPacked(cache: Cache, archive: Int, id: Int, resource: String) {
        val input = checkNotNull(ShardModels::class.java.getResourceAsStream(resource))
        val expected = input.use { it.readAllBytes() }
        val buffer = cache.read(archive, id, 0)
        assertArrayEquals(expected, ByteBufUtil.getBytes(buffer)) { resource }
        buffer.release()
    }

    private companion object {
        private const val MODEL = 300
        private const val STAB_DEFENCE = 5
        private val scripts =
            listOf(
                "[clientscript,wear_fortified_level]",
                "[clientscript,wear_remove_option]",
                "[proc,inventory_setophelds]",
                "[proc,wear_updateslot]",
                "[proc,interface_inv_draw_slot_big]",
            )
    }
}
