package org.rsmod.api.player.bonus

import kotlin.math.ceil
import org.rsmod.api.config.refs.categories
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.player.output.mes
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * Armor can hold up to [MAX_FORTIFICATIONS] fortified plates, and up to [MAX_PIECES] worn pieces of
 * armor with plates count at a time. The plates are stored in the [InvObj.vars] of that single
 * piece of armor, so they stay with it when it is unequipped, banked or dropped.
 *
 * What counts as armor is decided by where it is worn and not by a list of objs, so unique armor
 * works as well. This also keeps weapons out, some of which use the same bits for their charges.
 * (e.g., toxic blowpipe)
 */
public object FortifiedArmor {
    /** The number of plates that fit on one piece of armor. */
    public const val MAX_FORTIFICATIONS: Int = 3

    /** The number of worn pieces that count at a time. */
    public const val MAX_PIECES: Int = 3

    private val varobjbits =
        listOf(varobjs.fortification_1, varobjs.fortification_2, varobjs.fortification_3)

    /**
     * The slots that count as armor. If too many worn pieces have plates, the ones that come first
     * in this list are the ones that count.
     */
    public val armorWearpos: List<Wearpos> =
        listOf(
            Wearpos.Torso,
            Wearpos.Legs,
            Wearpos.LeftHand,
            Wearpos.Hat,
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

    /** Returns where the player wears armor that has any plates on it. */
    public fun fortifiedWearpos(worn: Inventory): List<Wearpos> =
        armorWearpos.filter { fortifications(worn[it.slot], it).isNotEmpty() }

    /**
     * Returns the part of [fortifiedWearpos] that counts. A player can not fortify more than
     * [MAX_PIECES] worn pieces, but could still wear more of them by swapping armor.
     */
    public fun activeWearpos(worn: Inventory): List<Wearpos> =
        fortifiedWearpos(worn).take(MAX_PIECES)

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

    /**
     * Returns what all plates that count add to _each_ of the defence bonuses. Only whole numbers
     * can be added, so a half that is left over is rounded up. That way even a single iron plate
     * does something.
     */
    public fun wornDefence(worn: Inventory): Int =
        ceil(activeWearpos(worn).sumOf { defence(fortifications(worn[it.slot], it)) }).toInt()

    /** Returns the defence that [fortifications] add up to, with halves. */
    public fun defence(fortifications: List<Fortification>): Double =
        fortifications.sumOf(Fortification::defence)

    /** Returns the defence of [fortifications] as text, without a decimal if there is no half. */
    public fun defenceText(fortifications: List<Fortification>): String =
        defence(fortifications).toString().removeSuffix(".0")

    /** Describes what [fortifications] add up to. (e.g., `+2.5 defence, +4 melee strength`) */
    public fun describe(fortifications: List<Fortification>): String {
        val defence = "+${defenceText(fortifications)} defence"
        val bonuses =
            listOf(
                "melee accuracy" to fortifications.sumOf(Fortification::meleeAccuracy),
                "melee strength" to fortifications.sumOf(Fortification::meleeStrength),
            )
        val others = bonuses.filter { it.second > 0 }.map { "+${it.second} ${it.first}" }
        return (listOf(defence) + others).joinToString()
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
