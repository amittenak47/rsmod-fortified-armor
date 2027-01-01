package org.rsmod.api.type.updater

import java.nio.file.Path
import org.openrs2.cache.Cache
import org.openrs2.cache.Store
import org.rsmod.api.cache.types.obj.ObjTypeEncoder
import org.rsmod.api.cache.util.EncoderContext
import org.rsmod.api.type.updater.fortified.ModelIds
import org.rsmod.api.type.updater.fortified.PlateModelWriter
import org.rsmod.api.type.updater.fortified.PlateModels
import org.rsmod.api.type.updater.fortified.PlateShapes
import org.rsmod.api.type.updater.fortified.PlateTextures
import org.rsmod.api.type.updater.fortified.shape.ArmorPlates
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.FortifiedTextures
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.util.ParamMap

/**
 * Packs the copies of armor that the client shows while there are fortified plates on it, see
 * [FortifiedObjs]. They must only be packed into the cache of the client. The server has no use for
 * them, and they could end up as real items if it knew them.
 */
public object FortifiedObjPacker {
    /**
     * Writes the copies together with the models and textures of the plates on them.
     *
     * @param js5CachePath the cache of the client, which must not be open anywhere else.
     * @param objs all objs by their id, including the ones that were built or edited just now.
     * @param reservedModels the ids of models that are added to the cache by something else.
     */
    public fun encodeAll(
        js5CachePath: Path,
        objs: Map<Int, UnpackedObjType>,
        ctx: EncoderContext,
        reservedModels: Set<Int> = emptySet(),
    ) {
        encodeAll(js5CachePath, objs, ctx, reservedModels, ArmorPlates, hasEdges = true)
    }

    internal fun encodeAll(
        js5CachePath: Path,
        objs: Map<Int, UnpackedObjType>,
        ctx: EncoderContext,
        reservedModels: Set<Int>,
        shapes: PlateShapes,
        hasEdges: Boolean,
    ) {
        val ids = ModelIds(reservedModels)
        Cache.open(js5CachePath).use { cache ->
            val copies = PlateModels(cache, shapes, ids, hasEdges).addTo(create(objs))
            ObjTypeEncoder.encodeAll(cache, createNormalArmor(objs) + copies, ctx)
            PlateTextures.encodeAll(cache)
        }
        Store.open(js5CachePath).use { PlateModelWriter.write(it, ids.models) }
    }

    /** Returns the copies without the models of their plates, for which the cache is needed. */
    public fun createCopies(objs: Map<Int, UnpackedObjType>): List<UnpackedObjType> =
        create(objs).map { it.type }

    internal fun create(objs: Map<Int, UnpackedObjType>): List<PlateModels.Copy> {
        val taken = objs.values.filter { it.id in FortifiedObjs.copyIds }
        check(taken.isEmpty()) {
            "Obj ids ${FortifiedObjs.copyIds} are only for copies of fortified armor, but these " +
                "are used by other objs: ${taken.joinToString { "${it.id} (${it.name})" }}"
        }

        val armor = FortifiedObjs.armor(objs.values)
        val space = FortifiedObjs.copyIds.count() / FortifiedObjs.COPIES
        check(armor.size <= space) {
            "There are only enough obj ids for copies of $space pieces of armor: ${armor.size}"
        }

        val names = objs.values.mapTo(HashSet()) { it.name }
        return armor.flatMapIndexed { index, type ->
            check(type.retexS.isEmpty()) {
                "The client can only give armor other textures for each player if there are " +
                    "exactly two of them, and this has its own: ${type.id} (${type.name})"
            }
            val name = FortifiedObjs.copyName(type.name, names)
            val kinds = if (FortifiedObjs.canBeWoven(type)) listOf(false, true) else listOf(false)
            kinds.flatMap { isWoven ->
                (1..FortifiedObjs.MAX_PLATES).map { plates ->
                    val copy =
                        type.copy(
                            name = name,
                            // Otherwise the client finds all copies in its item search as well.
                            stockmarket = false,
                            retexS = textures(isWoven),
                            retexD = textures(isWoven),
                            internalId = FortifiedObjs.copyId(index, plates, isWoven),
                            internalName = null,
                            paramMap =
                                type.paramsWith(
                                    fortify = plates < FortifiedObjs.MAX_PLATES,
                                    unfortify = true,
                                ),
                        )
                    PlateModels.Copy(type, plates, isWoven, copy)
                }
            }
        }
    }

    /** Armor without anything on it, which the client shows the option to fortify it on. */
    public fun createNormalArmor(objs: Map<Int, UnpackedObjType>): List<UnpackedObjType> =
        FortifiedObjs.armor(objs.values).map {
            // These are sent with their normal id while they are worn, so that one needs both.
            val isFreeRuneShield = it.id in FortifiedObjs.freeRuneShields
            it.copy(paramMap = it.paramsWith(fortify = true, unfortify = isFreeRuneShield))
        }

    private fun UnpackedObjType.paramsWith(fortify: Boolean, unfortify: Boolean): ParamMap {
        val params = paramMap ?: ParamMap(emptyMap(), emptyMap())
        val used = listOf(FortifiedObjs.FORTIFY_PARAM, FortifiedObjs.UNFORTIFY_PARAM)
        check(used.none { it in params.primitiveMap }) {
            "This armor already uses the options for fortifying it: $id ($name)"
        }
        val options = buildMap {
            if (fortify) {
                put(FortifiedObjs.FORTIFY_PARAM, FortifiedObjs.FORTIFY)
            }
            if (unfortify) {
                put(FortifiedObjs.UNFORTIFY_PARAM, FortifiedObjs.UNFORTIFY)
            }
        }
        return params + ParamMap(options, options)
    }

    /**
     * The textures of the plates that are different for each player. They are replaced by the same
     * ones here, which makes the client ready to be sent other ones, see [FortifiedTextures].
     */
    private fun textures(isWoven: Boolean): ShortArray =
        if (isWoven) {
            shortArrayOf(FortifiedTextures.EDGES.toShort(), FortifiedTextures.THREAD.toShort())
        } else {
            shortArrayOf(FortifiedTextures.MAIN.toShort(), FortifiedTextures.STUDS.toShort())
        }
}
