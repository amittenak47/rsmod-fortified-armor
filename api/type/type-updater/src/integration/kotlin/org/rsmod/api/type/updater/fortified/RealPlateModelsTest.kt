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
import org.rsmod.game.type.obj.UnpackedObjType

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
            val types = PlateModels(cache, shapes, ids, hasEdges = false).addTo(copies)
            assertEquals(copies.size, types.size)
        }
        println("${count.get()} shapes, ${ids.models.size} models.")
    }

    @Test
    fun `plates do not change how the client moves any part of a player`() {
        val ids = ModelIds(reserved = FortifiedOrbit.models.toSet())
        val shared = ArrayList<String>()
        val moved = ArrayList<String>()
        Cache.open(cachePath).use { cache ->
            val copies = FortifiedObjPacker.create(ObjTypeDecoder.decodeAll(cache))
            val types = PlateModels(cache, ArmorPlates, ids, hasEdges = true).addTo(copies)
            val decoded = HashMap<Int, WornModel>()
            fun models(type: UnpackedObjType): List<List<WornModel>> =
                listOf(
                        listOf(type.manwear, type.manwear2, type.manwear3),
                        listOf(type.womanwear, type.womanwear2, type.womanwear3),
                    )
                    .map { worn ->
                        worn
                            .filter { it != WornModel.NONE }
                            .map { id ->
                                decoded.getOrPut(id) {
                                    WornModelDecoder.decode(ids.models[id] ?: cache.model(id))
                                }
                            }
                    }
            val pairs =
                copies.zip(types).flatMap { (copy, type) ->
                    models(copy.armor).zip(models(type)).map { copy to it }
                }
            for ((copy, models) in pairs.distinctBy { it.second }) {
                val (before, after) = models.map(::joints)
                val name = "${copy.armor.name} (${copy.plates})"
                shared += sharedPlaces(models.second, models.first).map { "$name at $it" }
                if (before.pivots() != after.pivots()) {
                    moved += "$name: ${before.pivots() - after.pivots()}"
                }
            }
        }
        println("${ids.models.size} models for plates.")
        assertEquals(emptyList<String>(), shared.take(20)) { "${shared.size} points" }
        assertEquals(emptyList<String>(), moved.take(20)) { "${moved.size} pieces" }
        val available =
            ModelIds.FREE_RANGES.sumOf { range -> range.count { it !in FortifiedOrbit.models } }
        assertTrue(ids.models.size < available) { "${ids.models.size} of $available" }
        assertTrue(ids.models.keys.none { it in FortifiedOrbit.models })
    }

    private fun <T, R> Pair<T, T>.map(transform: (T) -> R): Pair<R, R> =
        transform(first) to transform(second)

    private data class Point(val x: Int, val y: Int, val z: Int)

    /**
     * Returns the joint of every place in the same way as the client: points at the same place
     * become one, which follows the joint of the first one that is used.
     */
    private fun joints(models: List<WornModel>): Map<Point, Int> {
        val joints = HashMap<Point, Int>()
        for (model in models) {
            val corners =
                (0 until model.faceCount).flatMap { listOf(model.a[it], model.b[it], model.c[it]) }
            for (point in corners + model.frames.flatMap { listOf(it.origin, it.right, it.down) }) {
                joints.putIfAbsent(model.place(point), model.labels[point])
            }
        }
        return joints
    }

    /** The client turns parts of the body around the middle of these points. */
    private fun Map<Point, Int>.pivots(): Set<Pair<Point, Int>> =
        entries.filter { it.value in PlateShapes.PIVOTS }.map { it.toPair() }.toSet()

    /** Returns the places of plates where a point moves with another joint. */
    private fun sharedPlaces(models: List<WornModel>, armor: List<WornModel>): Set<Point> {
        val joints = HashMap<Point, MutableSet<Int>>()
        for (model in models) {
            for (point in 0 until model.pointCount) {
                joints.getOrPut(model.place(point), ::HashSet) += model.labels[point]
            }
        }
        // Some armor already has several joints at the same place.
        val own =
            armor.flatMap { model -> (0 until model.pointCount).map { model.place(it) } }.toSet()
        val plates = models.flatMap { model -> platePoints(model).map { model.place(it) } }.toSet()
        return plates.filter { it !in own && joints.getValue(it).size > 1 }.toSet()
    }

    /** All points of faces with the texture of a plate, which armor itself never has. */
    private fun platePoints(model: WornModel): Set<Int> =
        (0 until model.faceCount)
            .filter { model.textures[it] in FortifiedTextures.ids }
            .flatMap { listOf(model.a[it], model.b[it], model.c[it]) }
            .toSet()

    private fun WornModel.place(point: Int) = Point(x[point], y[point], z[point])

    private fun Cache.model(id: Int): ByteArray =
        read(Js5Archives.MODELS, id, file = 0).use { buf ->
            ByteArray(buf.readableBytes()).also(buf::readBytes)
        }
}
