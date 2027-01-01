package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.PlateMesh

/** Draws the plates on one kind of armor. */
internal fun interface PieceShape {
    /** Adds all [plates] to the mesh, from 1 to 3. Nothing is added if they do not fit on it. */
    fun PlateMesh.draw(wearer: Wearer, plates: Int)
}
