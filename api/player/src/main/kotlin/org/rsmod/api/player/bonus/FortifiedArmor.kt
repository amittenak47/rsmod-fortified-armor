package org.rsmod.api.player.bonus

import kotlin.math.ceil
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.player.output.mes
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.utils.bits.getBits
import org.rsmod.utils.bits.withBits

/**
 * Armor can hold up to [MAX_FORTIFICATIONS] fortified plates, and up to [MAX_PIECES] worn pieces of
 * armor with plates count at a time. The plates are stored in the [InvObj.vars] of that single
 * piece of armor, so they stay with it when it is unequipped, banked or dropped.
 *
 * Metal fabric takes the place of a plate on ranged and magic armor, and both can be on the same
 * piece. Everything that is said about plates here goes for fabric as well.
 *
 * What counts as armor is decided by where it is worn and not by a list of objs, so unique armor
 * works as well. This also keeps weapons out, some of which use the same bits for their charges.
 * (e.g., toxic blowpipe)
 *
 * See [FortifiedObjs] for how the client is told that a piece of armor has plates on it.
 */
public object FortifiedArmor {
    /** The number of plates that fit on one piece of armor. */
    public const val MAX_FORTIFICATIONS: Int = FortifiedObjs.MAX_PLATES

    /** The number of worn pieces that count at a time. */
    public const val MAX_PIECES: Int = 3

    private val varobjbits =
        listOf(varobjs.fortification_1, varobjs.fortification_2, varobjs.fortification_3)

    /** Set if the plate in the same place of [varobjbits] is metal fabric. */
    private val wovenVarobjbits =
        listOf(
            varobjs.fortification_woven_1,
            varobjs.fortification_woven_2,
            varobjs.fortification_woven_3,
        )

    private val leather = varobjs.fortification_leather

    /**
     * The slots that count as armor. If too many worn pieces have plates, the ones that come first
     * in this list are the ones that count.
     */
    public val armorWearpos: List<Wearpos> = FortifiedObjs.armorWearpos

    public fun isArmor(wearpos: Wearpos?): Boolean = wearpos in armorWearpos

    /** Defenders are worn in the shield slot, but they can not be fortified. */
    public fun isDefender(type: UnpackedObjType): Boolean = FortifiedObjs.isDefender(type)

    /** Returns the plates on an [obj] worn in [wearpos], with the oldest one first. */
    public fun fortifications(obj: InvObj?, wearpos: Wearpos?): List<Fortification> {
        if (obj == null || !isArmor(wearpos)) {
            return emptyList()
        }
        return varobjbits.zip(wovenVarobjbits).mapNotNull { (plate, woven) ->
            Fortification[obj.vars.getBits(plate.bits), obj.vars.getBits(woven.bits) != 0]
        }
    }

    /** Returns where the player wears armor that has any plates on it. */
    public fun fortifiedWearpos(worn: Inventory): List<Wearpos> =
        armorWearpos.filter { fortifications(worn[it.slot], it).isNotEmpty() }

    /** Returns the part of [fortifications] that does something. Blighted plates often do not. */
    public fun workingFortifications(
        obj: InvObj?,
        wearpos: Wearpos?,
        inWilderness: Boolean,
    ): List<Fortification> = fortifications(obj, wearpos).filter { inWilderness || !it.isBlighted }

    /** Returns where the player wears armor that has any [workingFortifications] on it. */
    public fun workingWearpos(worn: Inventory, inWilderness: Boolean): List<Wearpos> =
        armorWearpos.filter { workingFortifications(worn[it.slot], it, inWilderness).isNotEmpty() }

    /**
     * Returns the part of [workingWearpos] that counts. A player can not fortify more than
     * [MAX_PIECES] worn pieces, but could still wear more of them by swapping armor.
     */
    public fun activeWearpos(worn: Inventory, inWilderness: Boolean): List<Wearpos> =
        workingWearpos(worn, inWilderness).take(MAX_PIECES)

    /** Returns all plates that count for the player at the moment. */
    public fun activeFortifications(worn: Inventory, inWilderness: Boolean): List<Fortification> =
        activeWearpos(worn, inWilderness).flatMap {
            workingFortifications(worn[it.slot], it, inWilderness)
        }

    /** Returns a copy of [obj] that has exactly the given [fortifications] on it. */
    public fun withFortifications(obj: InvObj, fortifications: List<Fortification>): InvObj {
        require(fortifications.size <= MAX_FORTIFICATIONS) {
            "Can only have up to $MAX_FORTIFICATIONS fortifications: $fortifications"
        }
        val vars =
            varobjbits.zip(wovenVarobjbits).foldIndexed(obj.vars) { index, vars, (plate, woven) ->
                val fortification = fortifications.getOrNull(index)
                vars
                    .withBits(plate.bits, fortification?.id ?: 0)
                    .withBits(woven.bits, if (fortification?.isWoven == true) 1 else 0)
            }
        val hasFabric = fortifications.any(Fortification::isWoven)
        return obj.copy(vars = if (hasFabric) vars else vars.withBits(leather.bits, 0))
    }

    /** Returns the number that [withLeather] saved, or `0` if that was never done. */
    public fun leather(obj: InvObj): Int = obj.vars.getBits(leather.bits)

    /**
     * Returns a copy of [obj] that remembers what leather the metal fabric on it is made of, as a
     * number from 0 to 3. It is forgotten when the last piece of fabric comes off.
     */
    public fun withLeather(obj: InvObj, leather: Int): InvObj =
        obj.copy(vars = obj.vars.withBits(this.leather.bits, leather))

    /**
     * Returns what all [active] plates together add to _each_ of the defence bonuses. Only whole
     * numbers can be added, so a half that is left over is rounded up. That way even a single iron
     * plate does something.
     */
    public fun wornDefence(active: List<Fortification>): Int = ceil(defence(active)).toInt()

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

    /** Returns what [fortifications] are called together. (e.g., `layers of fabric`) */
    public fun pluralName(fortifications: List<Fortification>): String =
        when {
            fortifications.none(Fortification::isWoven) -> "plates"
            fortifications.all(Fortification::isWoven) -> "layers of fabric"
            else -> "plates and layers"
        }

    /** Returns how many [fortifications] there are on a piece of armor. (e.g., `2 of 3 plates`) */
    public fun countText(fortifications: List<Fortification>): String =
        "${fortifications.size} of $MAX_FORTIFICATIONS ${pluralName(fortifications)}"

    /** Tells the player what the plates on [obj] add when they examine it. */
    internal fun examine(player: Player, obj: InvObj, type: UnpackedObjType) {
        val fortifications = fortifications(obj, Wearpos[type.wearpos1])
        if (fortifications.isNotEmpty()) {
            player.mes("Fortified with ${countText(fortifications)}: ${describe(fortifications)}.")
            val blighted = fortifications.filter(Fortification::isBlighted)
            if (blighted.isNotEmpty()) {
                player.mes(
                    "Blighted ${pluralName(blighted)} on it: ${blighted.size}. " +
                        "Those only work in the Wilderness."
                )
            }
        }
    }
}
