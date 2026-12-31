package org.rsmod.api.player.protect

import org.rsmod.game.type.obj.ObjType

/** What the player picked in the "make" menu, and how many. */
public data class SkillMultiResult(val obj: ObjType, val count: Int)
