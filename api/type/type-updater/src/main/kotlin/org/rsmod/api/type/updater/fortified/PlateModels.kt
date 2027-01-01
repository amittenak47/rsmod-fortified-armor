package org.rsmod.api.type.updater.fortified

import java.util.concurrent.ConcurrentHashMap
import org.openrs2.buffer.use
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.util.readOrNull
import org.rsmod.api.type.updater.fortified.edges.FinishedArmor
import org.rsmod.api.type.updater.fortified.edges.UniqueArmor
import org.rsmod.api.type.updater.fortified.fabric.ClothColours
import org.rsmod.api.type.updater.fortified.fabric.MetalFabric
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.ObjTypeBuilder
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos

/**
 * Creates the models for plates on armor, and decides in which place of the obj they go.
 *
 * The client puts up to three models together for everything that is worn. It only draws the third
 * one if there is a second one. Most armor uses one or two, so the plates can have a model of their
 * own. If there is no place left then they become a part of the third model. The client does not
 * draw a player at all if any of these models are missing from its cache.
 *
 * Armor with a look of its own has solid plates in another way: its metal is cut out of the armor
 * itself, and the result replaces all of its models. Without a place for metal it gets plates on
 * top like all other armor. See [UniqueArmor].
 *
 * @param hasEdges if unique armor is made like that. Otherwise it has plates on top as well.
 */
internal class PlateModels(
    private val cache: Cache,
    private val shapes: PlateShapes,
    private val ids: ModelIds,
    private val hasEdges: Boolean,
) {
    /** A copy of [armor] with [plates]. */
    class Copy(
        val armor: UnpackedObjType,
        val plates: Int,
        val isWoven: Boolean,
        val type: UnpackedObjType,
    )

    /** What a man or a woman wears: the models that the client really draws. */
    private data class Worn(val sex: PlateShapes.Sex, val models: List<Int>, val height: Int)

    /** Copies of armor that only differs in its colours have the same one. */
    private data class Key(
        val worn: Worn,
        val wearpos: Wearpos,
        val style: ArmorStyle,
        val plates: Int,
    )

    /** Metal fabric also depends on the colours, because it only goes on hide and cloth. */
    private data class FabricKey(val key: Key, val isDragonhide: Boolean, val cloth: Set<Int>)

    private class Result(
        val models: Map<Int, WornModel>,
        val meshes: Map<Key, PlateMesh?>,
        val finished: Map<Key, WornModel>,
        val places: JointPlaces,
    ) {
        private val fabric = MetalFabric(places)
        private val fabrics = ConcurrentHashMap<FabricKey, List<WornModel>>()

        /** Returns the threads on a piece of armor, or `null` if there are none. */
        fun threads(copy: Copy, key: Key, colours: ArmorColours): WornModel? {
            val isRobe = key.style == ArmorStyle.Magic
            val isDragonhide = Dragonhide.isMadeOf(copy.armor)
            val hasTrims = isRobe || !isDragonhide
            val cloth =
                ClothColours.of(key.worn.models.map(models::getValue), hasTrims, colours::shown)
            return fabrics
                .computeIfAbsent(FabricKey(key, isDragonhide, cloth)) {
                    val request =
                        MetalFabric.Request(
                            models = inPlace(key.worn),
                            sex = key.worn.sex,
                            wearpos = key.wearpos,
                            isRobe = isRobe,
                            isDragonhide = isDragonhide,
                            layers = key.plates,
                            cloth = cloth,
                        )
                    listOfNotNull(fabric.create(request))
                }
                .firstOrNull()
        }

        fun inPlace(worn: Worn): List<WornModel> =
            worn.models.map { models.getValue(it).movedBy(worn.height) }
    }

    /** Returns the [copies] with the ids of their models. The models themselves are in [ids]. */
    fun addTo(copies: List<Copy>): List<UnpackedObjType> {
        val encoded = encode(copies, createMeshes(copies))
        // The ids depend on the order, so they are only given out after everything in parallel.
        return copies.mapIndexed { index, copy ->
            encoded[index].fold(copy.type) { type, places -> type.with(places) }
        }
    }

    private fun readModel(id: Int): ByteArray? =
        cache.readOrNull(Js5Archives.MODELS, id, file = 0)?.use { buf ->
            ByteArray(buf.readableBytes()).also(buf::readBytes)
        }

    private fun createMeshes(copies: List<Copy>): Result {
        val keys = copies.flatMap { copy -> worn(copy.armor).map { key(copy, it) } }.distinct()
        val solid =
            copies
                .filter { !it.isWoven }
                .flatMap { copy -> worn(copy.armor).map { key(copy, it) } }
                .toSet()
        val files =
            keys
                .flatMap { it.worn.models }
                .distinct()
                .map { id ->
                    id to checkNotNull(readModel(id)) { "Worn model is not in the cache: $id" }
                }
        val models = files.inParallel { (id, file) -> id to WornModelDecoder.decode(file) }.toMap()

        // Pieces remember what was measured, so each one stays on the same thread.
        val pieces = keys.groupBy { it.worn.models to it.worn.height }.entries.toList()
        val armor =
            pieces.associate { (worn, _) ->
                val (modelIds, height) = worn
                worn to modelIds.map { models.getValue(it).movedBy(height) }
            }
        val places = JointPlaces(armor.values.flatten())
        val finished =
            if (hasEdges) finish(copies.map { it.armor }.distinct(), solid, models, places)
            else emptyMap()
        val meshes =
            pieces.inParallel { (worn, pieceKeys) ->
                val piece = WornPiece(armor.getValue(worn))
                pieceKeys
                    .filter { it in solid && it !in finished }
                    .map { it to createMesh(it, piece) }
            }
        return Result(models, meshes.flatten().toMap(), finished, places)
    }

    /** Returns the models for all [keys] that have metal edges. */
    private fun finish(
        armor: List<UnpackedObjType>,
        keys: Set<Key>,
        models: Map<Int, WornModel>,
        places: JointPlaces,
    ): Map<Key, WornModel> {
        val unique = UniqueArmor(armor)
        val pieces = keys.groupBy { it.copy(plates = 0) }.entries.toList()
        return pieces
            .inParallel { (key, pieceKeys) ->
                val own = key.worn.models.associateWith(models::getValue)
                if (!unique.isUnique(key.style, own)) return@inParallel emptyList()
                val finished =
                    FinishedArmor.create(
                        armor = WornModel.merge(own.values.toList()).movedBy(key.worn.height),
                        wearpos = key.wearpos,
                        style = key.style,
                        hint = unique.hint(key.worn.models),
                        counts = pieceKeys.minOf { it.plates }..pieceKeys.maxOf { it.plates },
                        places = places,
                    )
                pieceKeys.sortedBy { it.plates }.zip(finished.orEmpty())
            }
            .flatten()
            .toMap()
    }

    private fun createMesh(key: Key, piece: WornPiece): PlateMesh? {
        val request =
            PlateShapes.Request(
                piece = piece,
                sex = key.worn.sex,
                wearpos = key.wearpos,
                style = key.style,
                plates = key.plates,
            )
        val mesh = shapes.create(request)?.takeIf { it.faces.isNotEmpty() } ?: return null
        val pivots = mesh.labels.filter { it in PlateShapes.PIVOTS }.distinct()
        check(pivots.isEmpty()) {
            "Plates can not use labels that the client turns parts of the body around: $pivots " +
                "(${key.wearpos}, ${key.style}, ${key.plates} plates, models ${key.worn.models})"
        }
        return mesh
    }

    /** The models of a copy for one sex, as files, where `null` is an empty place. */
    private class Places(val sex: PlateShapes.Sex, val models: List<Place?>)

    private sealed interface Place {
        /** The model that is there on normal armor as well. */
        class Existing(val id: Int) : Place

        class New(val data: ByteArray) : Place
    }

    private fun encode(copies: List<Copy>, result: Result): List<List<Places>> =
        copies
            .groupBy { it.armor.id }
            .values
            .toList()
            .inParallel { armorCopies ->
                val armor = armorCopies.first().armor
                val worn = worn(armor)
                val colours = worn.firstOrNull()?.let { colours(armor, it, result) }
                armorCopies.map { copy ->
                    worn.mapNotNull { encode(copy, it, checkNotNull(colours), result) }
                }
            }
            .flatten()

    private fun colours(armor: UnpackedObjType, worn: Worn, result: Result): ArmorColours =
        ArmorColours(
            models = worn.models.map(result.models::getValue),
            replaced = armor.recolS.map { it.toInt() and 0xFFFF },
            replacements = armor.recolD.map { it.toInt() and 0xFFFF },
        )

    private fun encode(copy: Copy, worn: Worn, colours: ArmorColours, result: Result): Places? {
        val key = key(copy, worn)
        val finished = if (copy.isWoven) null else result.finished[key]
        if (finished != null) {
            val model = Place.New(encode(finished.movedBy(-worn.height)))
            return Places(worn.sex, listOf(model) + List(LAST_PLACE) { null })
        }
        val inPlace =
            if (copy.isWoven) {
                result.threads(copy, key, colours)
            } else {
                result.meshes.getValue(key)?.let { mesh ->
                    result.places.separate(mesh.toModel(colours), result.inPlace(worn))
                }
            }
        // The client moves everything in this slot, and the plates are already in their place.
        val plates = inPlace?.movedBy(-worn.height) ?: return null
        val models = worn.models.map(result.models::getValue)
        val places = ArrayList<Place?>()
        for ((index, model) in models.withIndex()) {
            val hasRoom = index < LAST_PLACE
            val lowered = if (copy.isWoven) model else model.belowPlates(copy.armor)
            places +=
                when {
                    !hasRoom -> Place.New(encode(WornModel.merge(listOf(lowered, plates))))
                    lowered !== model -> Place.New(encode(lowered))
                    else -> Place.Existing(worn.models[index])
                }
        }
        if (places.size <= LAST_PLACE) {
            places += Place.New(encode(plates))
        }
        return Places(worn.sex, places + List(LAST_PLACE + 1 - places.size) { null })
    }

    private fun encode(model: WornModel): ByteArray = WornModelEncoder.encode(model)

    /**
     * Some shields are drawn after everything else on the player, so nothing could be on top of
     * them. This makes them a part of the group before that, which still is in front of the arms.
     */
    private fun WornModel.belowPlates(armor: UnpackedObjType): WornModel {
        val isShield = armor.wearpos1 == Wearpos.LeftHand.slot
        if (!isShield || priorities.none { it == LAST_PRIORITY }) {
            return this
        }
        return withPriorities { it.coerceAtMost(LAST_PRIORITY - 1) }
    }

    private fun UnpackedObjType.with(places: Places): UnpackedObjType {
        val (first, second, third) =
            places.models.map { place ->
                when (place) {
                    is Place.Existing -> place.id
                    is Place.New -> ids.add(place.data)
                    null -> ObjTypeBuilder.DEFAULT_MANWEAR
                }
            }
        return when (places.sex) {
            PlateShapes.Sex.Man -> copy(manwear = first, manwear2 = second, manwear3 = third)
            PlateShapes.Sex.Woman ->
                copy(womanwear = first, womanwear2 = second, womanwear3 = third)
        }
    }

    private fun worn(type: UnpackedObjType): List<Worn> =
        with(type) {
            listOfNotNull(
                worn(PlateShapes.Sex.Man, manwear, manwear2, manwear3, manwearOff),
                worn(PlateShapes.Sex.Woman, womanwear, womanwear2, womanwear3, womanwearOff),
            )
        }

    private fun worn(
        sex: PlateShapes.Sex,
        first: Int,
        second: Int,
        third: Int,
        height: Int,
    ): Worn? {
        val none = ObjTypeBuilder.DEFAULT_MANWEAR
        val models = listOf(first, second, third).takeWhile { it != none }
        return if (models.isEmpty()) null else Worn(sex, models, height)
    }

    private fun key(copy: Copy, worn: Worn): Key =
        Key(
            worn = worn,
            wearpos = checkNotNull(Wearpos[copy.armor.wearpos1]),
            style = ArmorStyle.of(copy.armor),
            plates = copy.plates,
        )

    private companion object {
        /** The index of `manwear3` and `womanwear3`. */
        const val LAST_PLACE = 2

        /** The client draws faces of a group from the first to the last one. */
        const val LAST_PRIORITY = 11
    }
}
