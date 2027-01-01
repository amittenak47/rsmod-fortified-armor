package org.rsmod.api.type.updater.fortified.shape

import org.rsmod.api.type.updater.fortified.PlateMesh
import org.rsmod.api.type.updater.fortified.PlateShapes
import org.rsmod.api.type.updater.fortified.edges.UniqueArmor
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.Wearpos

/**
 * The plates on plain armor, and the ones that float around robes. They are made from the worn
 * models themselves, so they fit on every piece without a list of armor. Armor with a look of its
 * own only gets these if there is no place for metal in it. See [UniqueArmor].
 */
internal object ArmorPlates : PlateShapes {
    private val melee =
        mapOf(
            Wearpos.Hat to MeleeHead,
            Wearpos.Torso to MeleeTorso,
            Wearpos.LeftHand to ShieldPlates,
            Wearpos.Legs to MeleeLegs,
            Wearpos.Hands to MeleeHands,
            Wearpos.Feet to MeleeFeet,
        )

    private val ranged =
        mapOf(
            Wearpos.Hat to RangedHead,
            Wearpos.Torso to RangedTorso,
            Wearpos.LeftHand to ShieldPlates,
            Wearpos.Legs to RangedLegs,
            Wearpos.Hands to RangedHands,
            Wearpos.Feet to RangedFeet,
        )

    override fun create(request: PlateShapes.Request): PlateMesh? {
        val shapes =
            when (request.style) {
                ArmorStyle.Melee -> melee
                ArmorStyle.Ranged -> ranged
                // Solid plates orbit the player, so nothing is drawn on the armor.
                ArmorStyle.Magic -> return null
            }
        val shape = shapes[request.wearpos] ?: return null
        val mesh = PlateMesh()
        val wearer = Wearer(request.piece, request.sex)
        with(shape) { mesh.draw(wearer, request.plates) }
        return mesh
    }
}
