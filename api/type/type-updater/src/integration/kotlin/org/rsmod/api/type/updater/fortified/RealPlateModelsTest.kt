package org.rsmod.api.type.updater.fortified

import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.openrs2.buffer.use
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.api.type.updater.FortifiedObjPacker
import org.rsmod.api.type.updater.fortified.shape.ArmorPlates
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedTextures

/** Uses the armor and the models of the real game, without changing the cache. */
class RealPlateModelsTest {
    private val cachePath = Path.of(".data", "cache", "vanilla")

    @Test
    fun `there are enough model ids for shapes that are different for every piece`() {
        // The worst case: no two pieces share a shape, unless they have the same worn models.
        val count = AtomicInteger()
        val shapes = PlateShapes { request ->
            val number = count.incrementAndGet().toDouble()
            PlateMesh().apply {
                val corners = listOf(Vec(number, 0.0, 0.0), Vec(0.0, 9.0, 0.0), Vec(0.0, 0.0, 9.0))
                val (a, b, c) = corners.map { point(it, label = 58 + request.plates) }
                triangle(a, b, c, Paint.Metal, priority = 10, Vec(1.0, 1.0, 1.0))
            }
        }
        val ids = ModelIds(reserved = FortifiedOrbit.models.toSet())
        Cache.open(cachePath).use { cache ->
            val objs = ObjTypeDecoder.decodeAll(cache)
            val copies = FortifiedObjPacker.create(objs)
            val types = PlateModels(cache, shapes, ids).addTo(copies)
            assertEquals(copies.size, types.size)
        }
        println("${count.get()} shapes, ${ids.models.size} models.")
    }

    @Test
    fun `plates never share a place with a part of the same armor that moves with another joint`() {
        val ids = ModelIds(reserved = FortifiedOrbit.models.toSet())
        Cache.open(cachePath).use { cache ->
            val copies = FortifiedObjPacker.create(ObjTypeDecoder.decodeAll(cache))
            val types = PlateModels(cache, ArmorPlates, ids).addTo(copies)
            val decoded = HashMap<Int, WornModel>()
            fun model(id: Int): WornModel =
                decoded.getOrPut(id) { WornModelDecoder.decode(ids.models[id] ?: cache.model(id)) }
            val worn =
                types.flatMap { type ->
                    listOf(
                        listOf(type.manwear, type.manwear2, type.manwear3),
                        listOf(type.womanwear, type.womanwear2, type.womanwear3),
                    )
                }
            for (models in worn.distinct()) {
                val joints = HashMap<List<Int>, Int>()
                for (model in models.filter { it != -1 }.map(::model)) {
                    val points = platePoints(model)
                    for (point in 0 until model.pointCount) {
                        val place = listOf(model.x[point], model.y[point], model.z[point])
                        val joint = joints.getOrPut(place) { model.labels[point] }
                        if (point in points) {
                            assertEquals(joint, model.labels[point]) { "$models at $place" }
                        }
                    }
                }
            }
        }
        println("${ids.models.size} models for plates.")
        val available =
            ModelIds.FREE_RANGES.sumOf { range -> range.count { it !in FortifiedOrbit.models } }
        assertTrue(ids.models.size < available) { "${ids.models.size} of $available" }
        assertTrue(ids.models.keys.none { it in FortifiedOrbit.models })
    }

    /** All points of faces with the texture of a plate, which armor itself never has. */
    private fun platePoints(model: WornModel): Set<Int> =
        (0 until model.faceCount)
            .filter { model.textures[it] in FortifiedTextures.ids }
            .flatMap { listOf(model.a[it], model.b[it], model.c[it]) }
            .toSet()

    private fun Cache.model(id: Int): ByteArray =
        read(Js5Archives.MODELS, id, file = 0).use { buf ->
            ByteArray(buf.readableBytes()).also(buf::readBytes)
        }
}
