package org.rsmod.api.type.updater

import org.openrs2.cache.Cache
import org.rsmod.api.cache.types.obj.ObjTypeEncoder
import org.rsmod.api.cache.util.EncoderContext
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.util.ParamMap

/**
 * Packs the copies of armor that the client shows while there are fortified plates on it, see
 * [FortifiedObjs]. They must only be packed into the cache of the client. The server has no use for
 * them, and they could end up as real items if it knew them.
 */
public object FortifiedObjPacker {
    /** @param objs all objs by their id, including the ones that were built or edited just now. */
    public fun encodeAll(js5Cache: Cache, objs: Map<Int, UnpackedObjType>, ctx: EncoderContext) {
        ObjTypeEncoder.encodeAll(js5Cache, createNormalArmor(objs) + createCopies(objs), ctx)
        // Extra models and textures for `withPlatesOn` have to be written to `js5Cache` here.
    }

    public fun createCopies(objs: Map<Int, UnpackedObjType>): List<UnpackedObjType> {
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
            val name = FortifiedObjs.copyName(type.name, names)
            val kinds = if (FortifiedObjs.canBeWoven(type)) listOf(false, true) else listOf(false)
            kinds.flatMap { isWoven ->
                (1..FortifiedObjs.MAX_PLATES).map { plates ->
                    type
                        .copy(
                            name = name,
                            // Otherwise the client finds all copies in its item search as well.
                            stockmarket = false,
                            internalId = FortifiedObjs.copyId(index, plates, isWoven),
                            internalName = null,
                            paramMap =
                                type.paramsWith(
                                    fortify = plates < FortifiedObjs.MAX_PLATES,
                                    unfortify = true,
                                ),
                        )
                        .withPlatesOn(plates, isWoven)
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
     * The place to change how armor looks on the player while it has this number of [plates].
     * - The client only draws `manwear3` if there is a `manwear2` as well, and the same goes for
     *   `womanwear3` and `womanwear2`.
     * - It does not draw the player at all if any of these models are missing from its cache.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun UnpackedObjType.withPlatesOn(plates: Int, isWoven: Boolean): UnpackedObjType = this
}
