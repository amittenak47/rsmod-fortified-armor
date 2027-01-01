package org.rsmod.api.type.updater.fortified

import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled
import java.nio.file.Files
import java.nio.file.Path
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
import org.rsmod.api.cache.util.EncoderContext
import org.rsmod.api.type.updater.FortifiedObjPacker
import org.rsmod.api.type.updater.fortified.WornModel.Companion.NONE
import org.rsmod.api.type.updater.fortified.shape.ArmorPlates
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.ObjTypeBuilder
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.ParamMap

class PlateModelsTest {
    @TempDir lateinit var directory: Path

    /** A single face with one colour, and a second one with the rim of a plate. */
    private val simpleShape = PlateShapes { request ->
        PlateMesh().apply {
            val corners =
                listOf(Vec(0.0, -140.0, -20.0), Vec(9.0, -140.0, -20.0), Vec(0.0, -131.0, -20.0))
            val (a, b, c) = corners.map { point(it, label = 59) }
            val d = point(Vec(-3.0, -150.0 - request.plates, -20.0), label = 59)
            val outward = Vec(0.0, 0.0, -1.0)
            triangle(a, b, c, Paint.Metal, 5, outward)
            triangle(a, b, d, Paint.METAL_RIM, 5, outward)
            triangle(a, d, c, Paint.Hide.Body, 5, Vec(-1.0, 0.0, 0.0))
            stud(Vec(0.0, -120.0, -20.0), outward, 59, 5)
        }
    }

    private val wornModels: Map<Int, WornModel> =
        mapOf(
            10 to model(listOf(ARMOR_COLOUR, ARMOR_COLOUR, TRIM_COLOUR.toInt()), size = 20),
            // Smaller than the colour above, so that stays the main one if both are worn.
            11 to model(listOf(61, 62), size = 13),
            12 to model(listOf(63), size = 10),
            13 to model(listOf(61, 61, 61), size = 12, priorities = listOf(11, 10, 4)),
        )

    @Test
    fun `plates have a model of their own if the client has a place for one`() {
        val one = armor(1, models = listOf(10))
        val two = armor(2, models = listOf(10, 11))
        // The client does not draw the third model without a second one, and should not start to.
        val gap = armor(3, models = listOf(10, -1, 12))
        val types = pack(listOf(one, two, gap))
        for (plates in 1..3) {
            val first = types.getValue(copyId(0, plates))
            assertEquals(10, first.manwear)
            assertEquals(-1, first.manwear3)
            val second = types.getValue(copyId(1, plates))
            assertEquals(listOf(10, 11), listOf(second.manwear, second.manwear2))
            val third = types.getValue(copyId(2, plates))
            assertEquals(listOf(10, -1), listOf(third.manwear, third.manwear3))
            assertEquals(setOf(first.manwear2), setOf(second.manwear3, third.manwear2))
            assertEquals(model(first.manwear2).y.min(), -150 - plates)
        }
        val models = types.values.map { it.manwear2 }.filter { it >= FIRST_ID }.toSet()
        assertEquals((FIRST_ID..FIRST_ID + 2).toSet(), models)
    }

    @Test
    fun `plates become a part of the third model if all places are used`() {
        val armor = armor(1, models = listOf(10, 11, 12))
        val type = pack(listOf(armor)).getValue(copyId(0, plates = 1))
        assertEquals(listOf(10, 11), listOf(type.manwear, type.manwear2))
        val merged = model(type.manwear3)
        val original = model(12)
        assertEquals(original.faceCount + PLATE_FACES, merged.faceCount)
        assertEquals(original.colours.toList(), merged.colours.take(original.faceCount))
        assertEquals(original.y.toList(), merged.y.take(original.pointCount))
        assertEquals(List(original.faceCount) { NONE }, merged.textures.take(original.faceCount))
    }

    @Test
    fun `plates are not moved a second time by the client`() {
        var highest = 0.0
        val shape = PlateShapes { request ->
            highest = request.piece.usedPoints.minOf { it.y }
            simpleShape.create(request)
        }
        val armor = armor(1, models = listOf(10)).copy(manwearOff = 6)
        val type = pack(listOf(armor), shape).getValue(copyId(0, plates = 1))
        // Shapes see the armor where the player sees it.
        assertEquals(model(10).y.min() + 6.0, highest)
        assertEquals(6, type.manwearOff)
        assertEquals(-151 - 6, model(type.manwear2).y.min())
    }

    @Test
    fun `colours are not replaced by the ones of the armor`() {
        // The armor replaces the colour of the rim twice, and its own colour as well.
        val rim = Paint.METAL_RIM.hsl
        val replaced = listOf(rim, rim + 1, ARMOR_COLOUR)
        val armor =
            armor(1, models = listOf(10))
                .copy(
                    recolS = replaced.map(Int::toShort).toShortArray(),
                    recolD = listOf(rim + 1, 900, 12_729).map(Int::toShort).toShortArray(),
                )
        val type = pack(listOf(armor, armor(2, listOf(10)))).getValue(copyId(0, plates = 1))
        val plates = model(type.manwear2)
        val colours = ArmorColours(listOf(model(10)), replaced, listOf(rim + 1, 900, 12_729))
        val shown = plates.colours.filterIndexed { face, _ -> plates.textures[face] == NONE }
        assertEquals(2, shown.size)
        assertEquals(rim - 1, colours.shown(shown[0]))
        // The armor looks like this in the game, and hide on it is a little brighter.
        assertEquals(12_729 + 2, colours.shown(shown[1]))
    }

    @Test
    fun `hide has the colours that cover most of the armor`() {
        val green = ClientColour.of(hue = 20, saturation = 6, lightness = 40)
        val red = ClientColour.of(hue = 3, saturation = 4, lightness = 9)
        val small = model(listOf(green, green + 20, red), size = 10)
        val colours = ArmorColours(listOf(small), emptyList(), emptyList())
        assertEquals(ClientColour.of(20, 6, 52), colours.hide[Paint.Hide.Body])
        assertEquals(ClientColour.of(20, 4, 25), colours.hide[Paint.Hide.Flap])
        assertEquals(ClientColour.of(20, 2, 13), colours.hide[Paint.Hide.FlapRim])
        assertEquals(ClientColour.of(20, 2, 88), colours.hide[Paint.Hide.Line])
        assertEquals(ClientColour.of(20, 2, 37), colours.hide[Paint.Hide.LineRim])

        // Hide is brighter than armor that is almost black, or it could not be seen.
        val black = ArmorColours(listOf(small, model(listOf(red), size = 30)), listOf(1), listOf(2))
        assertEquals(ClientColour.of(3, 4, 19), black.hide[Paint.Hide.Flap])

        // Colours of the player and textures say nothing about the armor, and then it is leather.
        val skin = ArmorColours(listOf(model(listOf(4_550), size = 10)), emptyList(), emptyList())
        assertEquals(ClientColour.of(5, 2, 32), skin.hide[Paint.Hide.Body])
        // The client replaces this one with the colour of the skin.
        assertEquals(4_549, skin.inModel(Paint.Colour(4_550)))
    }

    @Test
    fun `shields that are in front of everything else make room for plates`() {
        val shield = armor(1, models = listOf(13, 11), wearpos = Wearpos.LeftHand)
        val type = pack(listOf(shield)).getValue(copyId(0, plates = 2))
        val lowered = model(type.manwear)
        assertEquals(listOf(10, 10, 4), lowered.priorities.toList())
        assertEquals(model(13).x.toList(), lowered.x.toList())
        assertEquals(11, type.manwear2)
        // Other armor keeps its own model.
        val body = pack(listOf(armor(1, models = listOf(13)))).getValue(copyId(0, plates = 2))
        assertEquals(13, body.manwear)
    }

    @Test
    fun `men and women can have other models, or none`() {
        val both = armor(1, models = listOf(10)).copy(womanwear = 10, womanwear2 = 12)
        val type = pack(listOf(both, armor(2, models = emptyList())))
        val copy = type.getValue(copyId(0, plates = 1))
        assertEquals(listOf(10, 12), listOf(copy.womanwear, copy.womanwear2))
        // The shape and the main colour are the same, so they can share the model.
        assertEquals(copy.manwear2, copy.womanwear3)
        val without = type.getValue(copyId(1, plates = 1))
        assertEquals(
            listOf(-1, -1, -1),
            listOf(without.manwear, without.manwear2, without.womanwear),
        )
    }

    @Test
    fun `armor looks normal if there is nothing to draw on it`() {
        val types = pack(listOf(armor(1, models = listOf(10))), shapes = { null })
        assertEquals(setOf(1) + (1..3).map { copyId(0, it) }, types.keys)
        for (plates in 1..3) {
            val solid = types.getValue(copyId(0, plates))
            assertEquals(listOf(10, -1, -1), listOf(solid.manwear, solid.manwear2, solid.manwear3))
            assertEquals(listOf(FortifiedTextures.MAIN, FortifiedTextures.STUDS), solid.textures())
        }
    }

    @Test
    fun `metal fabric has models and textures of its own, next to the ones for plates`() {
        val hide = armor(1, models = listOf(10), param = RANGED_ATTACK)
        val types = pack(listOf(hide))
        val copies = (1..3).flatMap { listOf(copyId(0, it), copyId(0, it) + 3) }
        assertEquals(copies.toSet() + 1, types.keys)
        for (layers in 1..3) {
            val solid = types.getValue(copyId(0, layers))
            val woven = types.getValue(copyId(0, layers) + 3)
            val plates = listOf(FortifiedTextures.MAIN, FortifiedTextures.STUDS)
            val threads = listOf(FortifiedTextures.EDGES, FortifiedTextures.THREAD)
            assertEquals(plates, solid.textures())
            assertEquals(threads, woven.textures())
            assertEquals(10, woven.manwear)
            // Plates also have other parts, and fabric has nothing but threads.
            assertEquals(plates.toSet() + NONE, model(solid.manwear2).textures.toSet())
            val model = model(woven.manwear2)
            assertTrue(threads.containsAll(model.textures.toSet()))
            assertTrue(model.frames.isNotEmpty())
        }
    }

    @Test
    fun `threads are copies of faces that come after the armor, in every place`() {
        val one = robe(1, models = listOf(10)).copy(manwearOff = 6)
        val two = robe(2, models = listOf(11, 10))
        val three = robe(3, models = listOf(11, 12, 10))
        val types = pack(listOf(one, two, three))
        val armor = model(10)
        for ((index, models) in listOf(listOf(10), listOf(11, 10)).withIndex()) {
            val type = types.getValue(copyId(index, plates = 3) + 3)
            val worn = listOf(type.manwear, type.manwear2, type.manwear3).filter { it != -1 }
            assertEquals(models, worn.dropLast(1))
            val threads = model(worn.last())
            val faces = threads.faces()
            assertTrue(faces.isNotEmpty())
            // The client moves the whole obj, so they have to be in the same place before that.
            assertTrue(models.flatMap { model(it).faces() }.containsAll(faces)) { "$models" }
        }

        val type = types.getValue(copyId(2, plates = 3) + 3)
        assertEquals(listOf(11, 12), listOf(type.manwear, type.manwear2))
        val merged = model(type.manwear3)
        assertEquals(armor.faces(), merged.faces().take(armor.faceCount))
        assertEquals(List(armor.faceCount) { NONE }, merged.textures.take(armor.faceCount))
        val threads = merged.textures.drop(armor.faceCount)
        assertEquals(setOf(FortifiedTextures.THREAD), threads.toSet())
    }

    @Test
    fun `robes share their threads if only the colours are different, but not with other trims`() {
        fun dyed(id: Int, colour: Int) =
            robe(id, models = listOf(10))
                .copy(recolS = shortArrayOf(TRIM_COLOUR), recolD = shortArrayOf(colour.toShort()))
        val red = ClientColour.of(hue = 0, saturation = 7, lightness = 40)
        val grey = ClientColour.of(hue = 0, saturation = 1, lightness = 30)
        val robes = listOf(robe(1, listOf(10)), dyed(2, grey), dyed(3, red))
        val types = pack(robes)
        val (normal, other, trimmed) =
            robes.indices.map { types.getValue(copyId(it, plates = 3) + 3).manwear2 }
        assertEquals(normal, other)
        // The last face of this model is the red trim.
        val trim = model(10).faces().last()
        assertTrue(trim in model(normal).faces())
        assertTrue(trim !in model(trimmed).faces())
        assertTrue(model(trimmed).faceCount > 0)
    }

    @Test
    fun `shapes are never asked for metal fabric, as it is made from the armor itself`() {
        val requests = ArrayList<PlateShapes.Request>()
        val shape = PlateShapes { request ->
            synchronized(requests) { requests += request }
            null
        }
        val types = pack(listOf(robe(1, models = listOf(10))), shape)
        assertEquals(listOf(1, 2, 3), requests.map { it.plates }.sorted())
        assertEquals(-1, types.getValue(copyId(0, plates = 1)).manwear2)
        assertTrue(types.getValue(copyId(0, plates = 1) + 3).manwear2 >= FIRST_ID)
    }

    @Test
    fun `shapes are only asked for once for armor that only has other colours`() {
        val requests = ArrayList<PlateShapes.Request>()
        val shape = PlateShapes { request ->
            synchronized(requests) { requests += request }
            simpleShape.create(request)
        }
        val armor =
            (1..5).map {
                armor(it, listOf(10))
                    .copy(recolS = shortArrayOf(1), recolD = shortArrayOf(it.toShort()))
            }
        pack(armor, shape)
        assertEquals(listOf(1, 2, 3), requests.map { it.plates }.sorted())
        assertTrue(requests.all { it.style == ArmorStyle.Melee && it.wearpos == Wearpos.Torso })
        assertEquals(1, requests.map { it.piece }.distinct().size)
    }

    @Test
    fun `ids are the same every time, leave out other models and can run out`() {
        fun data(number: Int) = byteArrayOf(number.toByte())
        val ids = ModelIds(reserved = setOf(3), ranges = listOf(2..4, 8..8))
        assertEquals(listOf(2, 4, 2, 8, 4), listOf(1, 2, 1, 3, 2).map { ids.add(data(it)) })
        assertEquals(listOf(2, 4, 8), ids.models.keys.toList())
        val error = assertThrows<IllegalStateException> { ids.add(data(4)) }
        assertTrue("only enough model ids for 3" in checkNotNull(error.message))

        val armor = (1..40).map { armor(it, listOf(10 + it % 3)) }
        assertEquals(
            pack(armor).mapValues { it.value.manwear2 },
            pack(armor).mapValues { it.value.manwear2 },
        )
        for (range in ModelIds.FREE_RANGES) {
            assertFalse(
                range.any { it <= LAST_VANILLA_MODEL || it in 64_000..64_009 || it == 65_535 }
            )
        }
    }

    @Test
    fun `model ids skip the orbit range and named models`() {
        val named = setOf(65_018)
        val ids =
            ModelIds(reserved = named + FortifiedOrbit.models, ranges = listOf(64_999..65_019))
        assertEquals(64_999, ids.add(byteArrayOf(1)))
        assertEquals(65_019, ids.add(byteArrayOf(2)))
        assertEquals(setOf(64_999, 65_019), ids.models.keys)
        assertThrows<IllegalStateException> { ids.add(byteArrayOf(3)) }
    }

    @Test
    fun `packing stops if a worn model is missing or an id is used by another model`() {
        val missing = armor(1, models = listOf(10, 99))
        val error = assertThrows<Throwable> { pack(listOf(missing)) }
        assertTrue(generateSequence(error, Throwable::cause).any { "99" in it.message.orEmpty() })

        val armor = listOf(armor(1, models = listOf(10)))
        val taken = mapOf(FIRST_ID + 1 to model(listOf(8), size = 3))
        val conflict = assertThrows<IllegalStateException> { pack(armor, others = taken) }
        assertTrue("${FIRST_ID + 1}" in checkNotNull(conflict.message))
        // Packing the same thing again is fine.
        pack(armor)
        encode(armor, simpleShape)
    }

    @Test
    fun `models are stored in the same way as the cache library does it`() {
        val models =
            (100..120).associateWith { WornModelEncoder.encode(wornModels.getValue(10 + it % 4)) }
        val stored =
            listOf("library", "parallel").map { name ->
                val path = Files.createDirectory(directory.resolve(name))
                DiskStore.create(path).use { it.create(Store.ARCHIVESET) }
                fun write(all: Map<Int, ByteArray>) =
                    Cache.open(path).use { cache ->
                        for ((id, data) in all) {
                            val buf = Unpooled.wrappedBuffer(data)
                            cache.write(Js5Archives.MODELS, id, file = 0, buf)
                        }
                    }
                // Both start with a model that was there before, and then replace nothing of it.
                write(mapOf(1 to models.getValue(100)))
                if (name == "library") {
                    write(models)
                } else {
                    Store.open(path).use { PlateModelWriter.write(it, models) }
                }
                Store.open(path).use { store ->
                    val groups = (listOf(1) + models.keys).map { Js5Archives.MODELS to it }
                    (groups + (Store.ARCHIVESET to Js5Archives.MODELS)).map { (archive, group) ->
                        val buf = store.read(archive, group)
                        ByteBufUtil.hexDump(buf).also { buf.release() }
                    }
                }
            }
        assertEquals(stored[0], stored[1])
    }

    @Test
    fun `packing stops if plates would move the joints of the player`() {
        val shape = PlateShapes {
            PlateMesh().apply { stud(Vec(0.0, -120.0, -20.0), Vec(0.0, 0.0, -1.0), 27, 5) }
        }
        val error = assertThrows<Throwable> { pack(listOf(armor(1, listOf(10))), shape) }
        assertTrue(generateSequence(error, Throwable::cause).any { "[27]" in it.message.orEmpty() })
    }

    @Test
    fun `solid plates are not drawn on magic armor itself, because they orbit the player`() {
        val robe = armor(1, models = listOf(10), param = MAGIC_ATTACK)
        val types = pack(listOf(robe, armor(2, models = listOf(11))), ArmorPlates)
        for (plates in 1..3) {
            val solid = types.getValue(copyId(0, plates))
            assertEquals(listOf(10, -1, -1), listOf(solid.manwear, solid.manwear2, solid.manwear3))
            assertEquals("Armor 1 (f)", solid.name)
            val woven = model(types.getValue(copyId(0, plates) + 3).manwear2)
            assertTrue(woven.frames.isNotEmpty())
            assertEquals(setOf(FortifiedTextures.THREAD), woven.textures.toSet())
            val melee = model(types.getValue(copyId(1, plates)).manwear2)
            assertTrue(melee.textures.any { it == FortifiedTextures.MAIN })
            assertTrue(melee.textures.any { it == FortifiedTextures.STUDS })
            assertEquals(emptyList<TextureFrame>(), melee.frames)
        }
    }

    /** Packs the copies of [armor] into an empty cache and returns what the client reads. */
    private fun pack(
        armor: List<UnpackedObjType>,
        shapes: PlateShapes = simpleShape,
        others: Map<Int, WornModel> = emptyMap(),
    ): Map<Int, UnpackedObjType> {
        directory.toFile().listFiles()?.forEach { it.deleteRecursively() }
        DiskStore.create(directory).use { it.create(Store.ARCHIVESET) }
        Cache.open(directory).use { cache ->
            for ((id, model) in wornModels + others) {
                val data = Unpooled.wrappedBuffer(WornModelEncoder.encode(model))
                cache.write(Js5Archives.MODELS, id, file = 0, data)
            }
        }
        encode(armor, shapes)
        return Cache.open(directory).use { ObjTypeDecoder.decodeAll(it) }
    }

    private fun encode(armor: List<UnpackedObjType>, shapes: PlateShapes) {
        val context = EncoderContext.client(emptySet(), emptySet(), emptySet())
        val objs = armor.associateBy { it.id }
        FortifiedObjPacker.encodeAll(directory, objs, context, emptySet(), shapes, hasEdges = false)
    }

    private fun model(id: Int): WornModel =
        Cache.open(directory).use { cache ->
            val buf = cache.read(Js5Archives.MODELS, id, file = 0)
            val data = ByteBufUtil.getBytes(buf)
            buf.release()
            WornModelDecoder.decode(data)
        }

    private fun UnpackedObjType.textures(): List<Int> {
        assertEquals(retexS.toList(), retexD.toList())
        return retexS.map(Short::toInt)
    }

    private fun copyId(index: Int, plates: Int): Int = 45_000 + index * 6 + plates - 1

    private fun armor(
        id: Int,
        models: List<Int>,
        wearpos: Wearpos = Wearpos.Torso,
        param: Int = STAB_DEFENCE,
    ): UnpackedObjType =
        ObjTypeBuilder("test_obj_$id")
            .apply {
                val bonuses = mapOf(param to 10)
                name = "Armor $id"
                wearpos1 = wearpos.slot
                paramMap = ParamMap(bonuses, bonuses)
                manwear = models.getOrNull(0)
                manwear2 = models.getOrNull(1)
                manwear3 = models.getOrNull(2)
            }
            .build(id)

    private fun robe(id: Int, models: List<Int>): UnpackedObjType =
        armor(id, models, param = MAGIC_ATTACK)

    /** The places of the corners of every face, in any order. */
    private fun WornModel.faces(): List<Set<Vec>> =
        (0 until faceCount).map { face ->
            setOf(a[face], b[face], c[face]).map { Vec.of(this, it) }.toSet()
        }

    /** A row of triangles next to each other on the front of the body. */
    private fun model(
        colours: List<Int>,
        size: Int,
        priorities: List<Int> = colours.map { 4 },
    ): WornModel {
        val faces = colours.size
        return WornModel(
            x = IntArray(faces * 3) { it / 3 * size + if (it % 3 == 1) size else 0 },
            y = IntArray(faces * 3) { -150 + if (it % 3 == 2) size else 0 },
            z = IntArray(faces * 3) { -10 },
            labels = IntArray(faces * 3) { 59 },
            weights = emptyList(),
            a = IntArray(faces) { it * 3 },
            b = IntArray(faces) { it * 3 + 1 },
            c = IntArray(faces) { it * 3 + 2 },
            colours = colours.toIntArray(),
            renderTypes = IntArray(faces),
            priorities = priorities.toIntArray(),
            alphas = IntArray(faces),
            faceLabels = IntArray(faces),
            biases = IntArray(faces),
            textures = IntArray(faces) { NONE },
            textureFrames = IntArray(faces) { NONE },
            frames = emptyList(),
        )
    }

    private companion object {
        const val STAB_DEFENCE = 5
        const val MAGIC_ATTACK = 3
        const val RANGED_ATTACK = 4
        const val ARMOR_COLOUR = 5_000
        const val TRIM_COLOUR: Short = 61
        const val FIRST_ID = 57_360
        const val LAST_VANILLA_MODEL = 57_359

        /** The faces of `simpleShape`, where four are the stud. */
        const val PLATE_FACES = 7
    }
}
