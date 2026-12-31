package org.rsmod.api.player.bonus

import org.rsmod.api.config.refs.categories
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.player.output.mes
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * Armor can hold up to [MAX_FORTIFICATIONS] fortified plates. They are stored in the [InvObj.vars]
 * of that single piece of armor, so they stay with it when it is unequipped, banked or dropped.
 *
 * What counts as armor is decided by where it is worn and not by a list of objs, so unique armor
 * works as well. This also keeps weapons out, some of which use the same bits for their charges.
 * (e.g., toxic blowpipe)
 */
public object FortifiedArmor {
    /** The number of plates that fit on one piece of armor. */
    public const val MAX_FORTIFICATIONS: Int = 3

    private val varobjbits =
        listOf(varobjs.fortification_1, varobjs.fortification_2, varobjs.fortification_3)

    private val armorWearpos: Set<Wearpos> =
        setOf(
            Wearpos.Hat,
            Wearpos.Torso,
            Wearpos.LeftHand,
            Wearpos.Legs,
            Wearpos.Hands,
            Wearpos.Feet,
        )

    public fun isArmor(wearpos: Wearpos?): Boolean = wearpos in armorWearpos

    /** Defenders are worn in the shield slot, but they can not be fortified. */
    public fun isDefender(type: UnpackedObjType): Boolean = type.isCategoryType(categories.defender)

    /** Returns the plates on an [obj] worn in [wearpos], with the oldest one first. */
    public fun fortifications(obj: InvObj?, wearpos: Wearpos?): List<Fortification> {
        if (obj == null || !isArmor(wearpos)) {
            return emptyList()
        }
        return varobjbits.mapNotNull { Fortification[obj.vars.getBits(it.bits)] }
    }

    /** Returns a copy of [obj] that has exactly the given [fortifications] on it. */
    public fun withFortifications(obj: InvObj, fortifications: List<Fortification>): InvObj {
        require(fortifications.size <= MAX_FORTIFICATIONS) {
            "Can only have up to $MAX_FORTIFICATIONS fortifications: $fortifications"
        }
        val vars =
            varobjbits.foldIndexed(obj.vars) { index, vars, varobjbit ->
                vars.withBits(varobjbit.bits, fortifications.getOrNull(index)?.id ?: 0)
            }
        return obj.copy(vars = vars)
    }

    /** Describes what [fortifications] add up to. (e.g., `+6 defence, +10 melee accuracy`) */
    public fun describe(fortifications: List<Fortification>): String {
        val bonuses =
            listOf(
                "defence" to fortifications.sumOf(Fortification::defence),
                "melee accuracy" to fortifications.sumOf(Fortification::meleeAccuracy),
                "melee strength" to fortifications.sumOf(Fortification::meleeStrength),
            )
        return bonuses.filter { it.second > 0 }.joinToString { "+${it.second} ${it.first}" }
    }

    /** Tells the player what the plates on [obj] add when they examine it. */
    internal fun examine(player: Player, obj: InvObj, type: UnpackedObjType) {
        val fortifications = fortifications(obj, Wearpos[type.wearpos1])
        if (fortifications.isNotEmpty()) {
            val count = "${fortifications.size} of $MAX_FORTIFICATIONS"
            player.mes("Fortified with $count plates: ${describe(fortifications)}.")
        }
    }
}
