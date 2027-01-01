package org.rsmod.api.type.updater.fortified

import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.openrs2.buffer.use
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.api.type.updater.FortifiedObjPacker
import org.rsmod.api.type.updater.fortified.fabric.ClothFace
import org.rsmod.api.type.updater.fortified.fabric.Crossing
import org.rsmod.api.type.updater.fortified.fabric.ThreadTextures
import org.rsmod.api.type.updater.fortified.shape.ArmorPlates
import org.rsmod.api.type.updater.fortified.shape.BodySide
import org.rsmod.api.type.updater.fortified.shape.Joints
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos

/**
 * Puts metal fabric on all ranged and magic armor of the real game, and looks at the models that
 * come out. The cache is only read.
 */
class RealMetalFabricTest {
    @Test
    fun `all ranged and magic armor gets threads, for men and for women`() {
        assertTrue(game.fabrics.size > 3_500) { "${game.fabrics.size}" }
        val without = game.fabrics.filter { it.threads.isEmpty() }
        assertEquals(emptyList<String>(), without.map(Worn::toString))
    }

    @Test
    fun `threads are on exact copies of the faces of the armor, and come after them`() {
        for (worn in game.fabrics) {
            val (same, added) =
                worn.fortified.withIndex().partition { (index, _) ->
                    index < minOf(worn.armor.size, 2)
                }
            // The models of the armor stay as they are. Only the third one has to be a new one.
            assertEquals(worn.armor.take(2), same.map { it.value }) { "$worn" }
            val merged = added.singleOrNull()?.value ?: continue
            val before = worn.armor.getOrNull(2)?.faceCount ?: 0
            if (before > 0) {
                assertEquals(worn.armor[2].faces(), merged.faces().take(before)) { "$worn" }
            }
            val isThread =
                merged.textures.map { it in FortifiedTextures.EDGES..FortifiedTextures.ids.last }
            assertTrue(isThread.drop(before).all { it } && isThread.take(before).none { it })

            val joints = worn.armor.joints()
            val faces =
                worn.armor.flatMapTo(HashSet()) { model ->
                    // The client makes one point of all at the same place, with the first joint.
                    val visible = model.alphas.indices.filter { model.alphas[it] < 200 }
                    visible.map { model.face(it).map { place -> place to joints[place] } }
                }
            for (face in worn.threads) {
                val own = merged.corners(face).map { merged.place(it) to merged.labels[it] }
                assertTrue(List(3) { own.rotated(it) }.any { it in faces }) { "$worn: $own" }
            }
        }
    }

    @Test
    fun `points for textures never share a place with something that moves with another joint`() {
        var count = 0
        for (worn in game.fabrics) {
            val joints = HashMap<Place, MutableSet<Int>>()
            for (model in worn.fortified) {
                for (point in 0 until model.pointCount) {
                    joints.getOrPut(model.place(point), ::HashSet) += model.labels[point]
                }
            }
            for ((place, joint) in worn.framePoints()) {
                assertEquals(setOf(joint), joints.getValue(place)) { "$worn at $place" }
                assertTrue(joint !in PlateShapes.PIVOTS) { "$worn at $place" }
                count++
            }
        }
        assertTrue(count > 100_000) { "$count" }
    }

    @Test
    fun `points for textures on arms and on legs never meet next to the hips`() {
        // Everybody can wear any gloves with any legs, so this is about all armor at once.
        fun Place.isNextToHips() = abs(x) in 8..36 && y in -125..-75
        val onArms = HashSet<Place>()
        val onHips = HashSet<Place>()
        for (worn in game.fabrics) {
            for ((place, joint) in worn.framePoints()) {
                val inGame = place.copy(y = place.y + worn.height)
                if (inGame.isNextToHips()) {
                    (if (joint in ARMS) onArms else onHips) += inGame
                }
            }
        }
        assertTrue(onArms.isNotEmpty() && onHips.isNotEmpty())
        assertEquals(emptySet<Place>(), onArms intersect onHips)
        for (worn in game.fabrics) {
            val points = worn.armor.flatMap { model -> List(model.pointCount) { model to it } }
            for ((model, point) in points) {
                val place = model.place(point).let { it.copy(y = it.y + worn.height) }
                val others = if (model.labels[point] in ARMS) onHips else onArms
                assertTrue(place !in others) { "$worn at $place" }
            }
        }
    }

    @Test
    fun `a player can not wear more texture frames than the client can count`() {
        for (sex in PlateShapes.Sex.entries) {
            val most =
                game.all
                    .filter { it.sex == sex }
                    .groupBy { it.wearpos }
                    .mapValues { (_, worn) -> worn.maxBy { it.frames } }
            assertEquals(FortifiedObjs.armorWearpos.toSet(), most.keys)
            val sum = most.values.sumOf { it.frames }
            println("$sex: $sum texture frames, ${most.values.map { "$it: ${it.frames}" }}")
            assertTrue(sum <= WornModelEncoder.MAX_FRAMES) { "$sex: $sum" }
        }
    }

    @Test
    fun `there are no threads on the trims of robes`() {
        val red = 0
        val gold = 7
        val blue = 42
        // What is left out in the game, as the hue of a strong colour.
        val trims =
            mapOf(
                "Mystic hat (dark)" to red,
                "Mystic robe top (dark)" to red,
                "Mystic robe bottom (dark)" to red,
                "Mystic gloves (dark)" to red,
                "Mystic hat (light)" to gold,
                "Mystic robe top (light)" to gold,
                "Mystic robe bottom (light)" to gold,
                "Zamorak robe top" to red,
                "Zamorak robe legs" to red,
                "Saradomin robe top" to blue,
                "Saradomin robe legs" to blue,
            )
        for ((name, hue) in trims) {
            val robes = game.fabrics.filter { it.type.name == name }
            // A few robes are in the game twice. All of them are for men and women, with 1 to 3
            // layers.
            assertTrue(robes.isNotEmpty() && robes.size % 6 == 0) { "$name: ${robes.size}" }
            for (robe in robes) {
                fun isTrim(colour: Int) =
                    ClientColour.saturation(colour) >= 5 && ClientColour.hue(colour) == hue
                assertTrue(robe.armorColours().any(::isTrim)) { "$robe" }
                assertTrue(robe.threadColours().isNotEmpty()) { "$robe" }
                assertTrue(robe.threadColours().none(::isTrim)) { "$robe" }
            }
        }
    }

    @Test
    fun `threads on dragonhide shields are only on the scales, and not on the rim`() {
        val shields =
            game.fabrics.filter { it.wearpos == Wearpos.LeftHand && Dragonhide.isMadeOf(it.type) }
        val black = shields.filter { it.type.name == "Black d'hide shield" }
        assertTrue(black.isNotEmpty() && black.size % 6 == 0) { "${black.size}" }
        for (shield in black) {
            val colours = shield.armorColours()
            assertTrue(colours.containsAll(listOf(BLACK_SCALES) + BLACK_RIM)) { "$colours" }
            assertEquals(setOf(BLACK_SCALES), shield.threadColours()) { "$shield" }
        }
        // All of them look like that one, in other colours.
        assertTrue(shields.size > black.size)
        for (shield in shields) {
            assertEquals(1, shield.threadColours().size) { "$shield" }
        }
    }

    @Test
    fun `there are more threads with more layers, and fewer on robes than on hide`() {
        // Gloves are so small that they always have as few threads as possible. See the next test
        // for hats and boots.
        val growing = setOf(Wearpos.Torso, Wearpos.Legs, Wearpos.LeftHand)
        for (wearpos in FortifiedObjs.armorWearpos) {
            // Pieces have different sizes, so this is the length of all threads for the same area.
            fun average(style: ArmorStyle, layers: Int): Double {
                val worn =
                    game.fabrics.filter {
                        it.wearpos == wearpos && it.style == style && it.copy.plates == layers
                    }
                return worn.sumOf { it.threadLength } / worn.sumOf { it.area }
            }
            val robes = (1..3).map { average(ArmorStyle.Magic, it) }
            val hide = (1..3).map { average(ArmorStyle.Ranged, it) }
            println("$wearpos: length of threads on robes $robes, on hide $hide")
            if (wearpos == Wearpos.Torso || wearpos == Wearpos.Legs) {
                val pairs = robes.zip(hide)
                assertTrue(pairs.all { (onRobe, onHide) -> onRobe < onHide }) { "$wearpos" }
            }
            for (lengths in listOf(robes, hide)) {
                if (wearpos in growing) {
                    assertEquals(lengths.sorted(), lengths) { "$wearpos" }
                }
                if (wearpos != Wearpos.Hands) {
                    assertTrue(lengths[2] > 1.2 * lengths[0]) { "$wearpos: $lengths" }
                }
            }
        }
    }

    /** Some hats and gloves have so little cloth that there is no place for more. */
    @Test
    fun `three layers can be told from one on every piece`() {
        val pieces = game.fabrics.groupBy { it.type.id to it.sex }.values
        val large = pieces.filter { it[0].wearpos != Wearpos.Hat && it[0].wearpos != Wearpos.Hands }
        val wrong =
            large
                .map { piece -> piece.sortedBy { it.copy.plates }.map { it to it.threadLength } }
                .filter { (one, two, three) ->
                    two.second < 0.9 * one.second || three.second < 1.1 * one.second
                }
        val lengths = wrong.map { piece -> "${piece[0].first} ${piece.map { it.second.toInt() }}" }
        assertEquals(emptyList<String>(), lengths)
    }

    @Test
    fun `threads on robes run down the cloth`() {
        for (wearpos in listOf(Wearpos.Torso, Wearpos.Legs)) {
            val robes =
                game.fabrics.filter { it.wearpos == wearpos && it.style == ArmorStyle.Magic }
            val leans = robes.flatMap { it.steepness() }.sorted()
            assertTrue(leans.size > 10_000) { "${leans.size}" }
            // The folds of a skirt spread out, so a few of them lean to the side.
            assertTrue(leans[leans.size / 20] > 0.85) { "$wearpos: ${leans[leans.size / 20]}" }
            assertTrue(leans[leans.size / 2] > 0.97) { "$wearpos: ${leans[leans.size / 2]}" }
        }
    }

    @Test
    fun `everything comes out the same every time`() {
        val again = Game()
        assertEquals(game.ids.models.keys, again.ids.models.keys)
        for ((id, data) in game.ids.models) {
            assertArrayEquals(data, again.ids.models.getValue(id)) { "$id" }
        }
        assertEquals(game.all.map(Worn::toString), again.all.map(Worn::toString))
    }

    @Test
    fun `our textures and their sprites do not replace any of the game`() {
        Cache.open(cachePath).use { cache ->
            val textures = cache.list(Js5Archives.TEXTURES, 0).asSequence().map { it.id }.toSet()
            assertTrue(textures.isNotEmpty())
            assertEquals(emptySet<Int>(), textures intersect FortifiedTextures.ids.toSet())
            val sprites =
                PlateTextures.createAll().filter { cache.exists(Js5Archives.SPRITES, it.sprite) }
            assertEquals(emptyList<Int>(), sprites.map { it.sprite })
        }
    }

    private data class Place(val x: Int, val y: Int, val z: Int)

    /**
     * A copy of armor on a man or a woman.
     *
     * @property armor the models without any threads, and [fortified] the ones with them.
     * @property frames the texture frames in the files. The client also counts the ones that are
     *   not used.
     */
    private class Worn(
        val copy: PlateModels.Copy,
        val sex: PlateShapes.Sex,
        val height: Int,
        val armor: List<WornModel>,
        val fortified: List<WornModel>,
        val frames: Int,
    ) {
        val type: UnpackedObjType = copy.armor
        val wearpos: Wearpos = checkNotNull(Wearpos[type.wearpos1])
        val style: ArmorStyle = ArmorStyle.of(type)

        /** The model that has the threads. */
        val last: WornModel = fortified.last()

        /** The faces of the [last] model that threads are on. */
        val threads: List<Int> =
            if (copy.isWoven) {
                last.textures.indices.filter { last.textures[it] >= FortifiedTextures.EDGES }
            } else {
                emptyList()
            }

        private val colours =
            ArmorColours(
                armor,
                type.recolS.map { it.toInt() and 0xFFFF },
                type.recolD.map { it.toInt() and 0xFFFF },
            )

        /** How long all threads are together, and [area] is the size of the armor below them. */
        val threadLength: Double by lazy { threads.sumOf(::lengthOn) }

        val area: Double by lazy {
            armor.sumOf { model ->
                val visible = model.alphas.indices.filter { model.alphas[it] < 200 }
                visible.sumOf { face ->
                    val (a, b, c) = model.corners(face).map(model::point)
                    length((b - a) cross (c - a)) / 2
                }
            }
        }

        /** The points that are only there to put a texture on faces. */
        fun framePoints(): List<Pair<Place, Int>> =
            threads
                .map { last.textureFrames[it] }
                .filter { it != WornModel.NONE }
                .distinct()
                .map { last.frames[it] }
                .flatMap { listOf(it.origin, it.right, it.down) }
                .map { last.place(it) to last.labels[it] }

        fun armorColours(): Set<Int> = coloursOf { true }

        /** The colours that are below the threads in the game. */
        fun threadColours(): Set<Int> {
            val covered = threads.map { last.face(it).toSet() }.toSet()
            return coloursOf { it.toSet() in covered }
        }

        private fun coloursOf(filter: (List<Place>) -> Boolean): Set<Int> =
            armor
                .flatMap { model ->
                    (0 until model.faceCount)
                        .filter { model.textures[it] == WornModel.NONE && filter(model.face(it)) }
                        .map { colours.shown(model.colours[it]) }
                }
                .toSet()

        private fun lengthOn(face: Int): Double {
            val corners = last.corners(face).map(last::point)
            if (last.textureFrames[face] == WornModel.NONE) {
                // These are next to the edge from the first corner to the last one.
                return length(corners[2] - corners[0])
            }
            val frame = last.frames[last.textureFrames[face]]
            val origin = last.point(frame.origin)
            val right = last.point(frame.right) - origin
            val down = (last.point(frame.down) - origin).unit()
            val across = right - down * (right dot down)
            val sideways = corners.map { (it - origin) dot across.unit() }
            val middle = length(across) * ThreadTextures.MIDDLE
            val crossing = Crossing.of(ClothFace(last, face), sideways, middle) ?: return 0.0
            return length(crossing.bottom - crossing.top)
        }

        private fun length(vec: Vec): Double = sqrt(vec dot vec)

        /** How close every thread is to the way that water would run down its face, up to `1`. */
        fun steepness(): List<Double> =
            threads
                .filter { last.textureFrames[it] != WornModel.NONE }
                .map { face ->
                    val (a, b, c) = last.corners(face).map(last::point)
                    val normal = ((b - a) cross (c - a)).unit()
                    val steepest = (Vec(0.0, 1.0, 0.0) - normal * normal.y).unit()
                    val frame = last.frames[last.textureFrames[face]]
                    (last.point(frame.down) - last.point(frame.origin)).unit() dot steepest
                }

        override fun toString(): String = "${type.name} (${type.id}), $sex, ${copy.plates}"
    }

    /** All copies of armor in the game, with plates and with metal fabric. */
    private class Game {
        val ids = ModelIds(reserved = FortifiedOrbit.models.toSet())
        private val decoded = HashMap<Int, WornModel>()
        private val frames = HashMap<Int, Int>()

        val all: List<Worn> =
            Cache.open(cachePath).use { cache ->
                val copies = FortifiedObjPacker.create(ObjTypeDecoder.decodeAll(cache))
                val types = PlateModels(cache, ArmorPlates, ids, hasEdges = true).addTo(copies)
                copies.zip(types).flatMap { (copy, type) ->
                    listOfNotNull(
                        worn(
                            cache,
                            copy,
                            PlateShapes.Sex.Man,
                            type.manwearOff,
                            men(copy.armor),
                            men(type),
                        ),
                        worn(
                            cache,
                            copy,
                            PlateShapes.Sex.Woman,
                            type.womanwearOff,
                            women(copy.armor),
                            women(type),
                        ),
                    )
                }
            }

        val fabrics: List<Worn> = all.filter { it.copy.isWoven }

        private fun men(type: UnpackedObjType) = listOf(type.manwear, type.manwear2, type.manwear3)

        private fun women(type: UnpackedObjType) =
            listOf(type.womanwear, type.womanwear2, type.womanwear3)

        private fun worn(
            cache: Cache,
            copy: PlateModels.Copy,
            sex: PlateShapes.Sex,
            height: Int,
            armor: List<Int>,
            fortified: List<Int>,
        ): Worn? {
            val (before, after) = listOf(armor, fortified).map { ids -> ids.takeWhile { it != -1 } }
            if (before.isEmpty()) {
                return null
            }
            val models = after.map { model(cache, it) }
            val frameCount = after.sumOf(frames::getValue)
            return Worn(copy, sex, height, before.map { model(cache, it) }, models, frameCount)
        }

        private fun model(cache: Cache, id: Int): WornModel =
            decoded.getOrPut(id) {
                val data = ids.models[id] ?: cache.model(id)
                val end = data.size - if (data.last().toInt() == WornModelEncoder.FORMAT) 26 else 23
                frames[id] = data[end + 4].toInt() and 0xFF
                WornModelDecoder.decode(data)
            }

        private fun Cache.model(id: Int): ByteArray =
            read(Js5Archives.MODELS, id, file = 0).use { buf ->
                ByteArray(buf.readableBytes()).also(buf::readBytes)
            }
    }

    private companion object {

        /** What the black dragonhide shield looks like in the game. */
        const val BLACK_SCALES = 16
        val BLACK_RIM = listOf(3_992, 3_988)

        val cachePath: Path = Path.of(".data", "cache", "vanilla")

        /** It takes a few seconds to make, so all tests share it. */
        val game by lazy { Game() }

        val ARMS = BodySide.entries.flatMap { it.arm }.toSet() + Joints.SHIELD + Joints.LARGE_SHIELD

        fun WornModel.place(point: Int): Place = Place(x[point], y[point], z[point])

        fun WornModel.corners(face: Int): List<Int> = listOf(a[face], b[face], c[face])

        fun WornModel.face(face: Int): List<Place> = corners(face).map { place(it) }

        fun WornModel.faces(): List<List<Place>> = (0 until faceCount).map { face(it) }

        /** The joint that the client moves every place with. */
        fun List<WornModel>.joints(): Map<Place, Int> {
            val joints = HashMap<Place, Int>()
            for (model in this) {
                for (point in 0 until model.pointCount) {
                    joints.putIfAbsent(model.place(point), model.labels[point])
                }
            }
            return joints
        }

        fun <T> List<T>.rotated(by: Int): List<T> = drop(by) + take(by)
    }
}
