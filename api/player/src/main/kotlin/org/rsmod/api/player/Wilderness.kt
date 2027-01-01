package org.rsmod.api.player

import org.rsmod.map.CoordGrid

/** Where the Wilderness is, from the ditch in the south up to its northern edge. */
public object Wilderness {
    private val x = 2944..3391
    private val surface = 3523..3967

    /** The dungeons that are below the Wilderness, including the back of Edgeville Dungeon. */
    private val underground = 9918..10367

    public operator fun contains(coords: CoordGrid): Boolean =
        coords.x in x && (coords.z in surface || coords.z in underground)
}
