package org.rsmod.content.skills.smithing

import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.type.obj.ObjType

/**
 * A piece of the mystic set that can be cut up for its fabric.
 *
 * @property objs the piece in all colours of the set: normal, dark, light and dusk.
 * @property fabric how much mystic fabric it turns into.
 */
internal enum class MysticPiece(val objs: List<ObjType>, val fabric: Int) {
    Gloves(shard_objs.mystic_gloves, ShardRecipe.FABRIC_FROM_MYSTIC_GLOVES),
    Boots(shard_objs.mystic_boots, ShardRecipe.FABRIC_FROM_MYSTIC_BOOTS),
    Hat(shard_objs.mystic_hats, ShardRecipe.FABRIC_FROM_MYSTIC_HAT),
    RobeBottom(shard_objs.mystic_robe_bottoms, ShardRecipe.FABRIC_FROM_MYSTIC_ROBE_BOTTOM),
    RobeTop(shard_objs.mystic_robe_tops, ShardRecipe.FABRIC_FROM_MYSTIC_ROBE_TOP),
}
