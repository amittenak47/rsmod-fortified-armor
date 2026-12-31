package org.rsmod.content.skills.smithing

import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled
import java.nio.file.Path
import kotlin.io.path.createDirectory
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.openrs2.cache.Cache
import org.openrs2.cache.DiskStore
import org.openrs2.cache.Store
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.api.cache.types.obj.ObjTypeEncoder
import org.rsmod.api.cache.util.EncoderContext
import org.rsmod.api.type.builders.clientscript.ClientScriptCollector
import org.rsmod.api.type.builders.model.ModelCollector
import org.rsmod.api.type.symbols.name.NameMapping
import org.rsmod.api.type.updater.TypeUpdaterClientResources
import org.rsmod.content.skills.smithing.configs.PlateClientScripts
import org.rsmod.content.skills.smithing.configs.ShardModels

/** Packs the new things into an empty cache, the same way as the server does when it starts. */
class CachePackingTest {
    @Test
    fun `client scripts and models can be read back from both caches`(@TempDir directory: Path) {
        val paths = listOf("js5", "game").map { directory.resolve(it).createDirectory() }
        for (path in paths) {
            DiskStore.create(path).use { it.create(Store.ARCHIVESET) }
        }
        val names =
            NameMapping(
                clientscripts = TestSymbols.read("clientscript"),
                models = TestSymbols.read("model"),
            )
        val updater =
            TypeUpdaterClientResources(
                paths[0],
                paths[1],
                ClientScriptCollector(names),
                ModelCollector(names),
            )
        // The server does this again on every start that has something new to pack.
        repeat(2) { updater.updateAll(listOf(PlateClientScripts), listOf(ShardModels)) }

        for (path in paths) {
            Cache.open(path).use { cache ->
                for ((name, id) in ShardModels.names) {
                    assertPacked(cache, Js5Archives.MODELS, id, "models/$name")
                }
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
        assertEquals(25, built.size)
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
            val camera = listOf(type.zoom2d, type.xan2d, type.yan2d, type.zan2d, type.xof2d)
            val readCamera = listOf(read.zoom2d, read.xan2d, read.yan2d, read.zan2d, read.xof2d)
            assertEquals(camera, readCamera)
        }
    }

    private fun assertPacked(cache: Cache, archive: Int, id: Int, resource: String) {
        val input = checkNotNull(ShardModels::class.java.getResourceAsStream(resource))
        val expected = input.use { it.readAllBytes() }
        val buffer = cache.read(archive, id, 0)
        assertArrayEquals(expected, ByteBufUtil.getBytes(buffer)) { resource }
        buffer.release()
    }

    private companion object {
        private val scripts =
            listOf("[clientscript,wear_fortified_level]", "[clientscript,cc_outline_swapper]")
    }
}
