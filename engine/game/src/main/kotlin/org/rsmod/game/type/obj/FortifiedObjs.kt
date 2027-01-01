package org.rsmod.game.type.obj

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap
import org.rsmod.game.inv.InvObj
import org.rsmod.game.obj.Obj
import org.rsmod.utils.bits.getBits

/**
 * The client takes the name and the looks of an obj from its own cache, and only knows the obj by
 * its id. So for armor to be shown differently while it has fortified plates on it, the client has
 * to be given another id. The cache of the client has copies of every piece of armor for that: one
 * each for one, two and three plates, and for ranged and magic armor three more that are fortified
 * with metal fabric.
 *
 * The server does not know these copies and uses the normal ids everywhere. Ids are only translated
 * on their way to the client ([clientId]) and back ([serverId]).
 *
 * What counts as armor and what the copies are called is decided here as well, as it has to be the
 * same when the copies are packed and when they are used.
 */
public object FortifiedObjs {
    /** The number of plates that fit on one piece of armor. */
    public const val MAX_PLATES: Int = 3

    /** The number of ids for each piece of armor: first the ones for plates, then for fabric. */
    public const val COPIES: Int = 2 * MAX_PLATES

    /** The id of `categories.defender`, which can not be used in this module. */
    public const val DEFENDER_CATEGORY: Int = 494

    /**
     * The ids of `params.wear_op7` and `params.wear_op8`, which can not be used in this module. No
     * armor in the game uses these. Our versions of the client scripts show them as the eighth and
     * ninth option of an obj, no matter if it is worn or in the inventory.
     */
    public const val FORTIFY_PARAM: Int = 457
    public const val UNFORTIFY_PARAM: Int = 458

    /**
     * The option to put a plate or metal fabric on armor. Armor only has it while more fit on it.
     *
     * It is also the first option of every finished plate and metal fabric, and is what these are
     * recognised by. There it is always shown, and means the best armor that the player wears.
     */
    public const val FORTIFY: String = "Fortify"

    /** The option to take one off again, which armor only has with at least one on it. */
    public const val UNFORTIFY: String = "Unfortify"

    /**
     * The ids that are only for copies. They end below the ids of our own objs. Objs that are worn
     * can not have an id above 63,487, because the client is sent the id plus 2,048 in two bytes.
     *
     * RuneLite has a list with the bonuses of every obj in the newest version of the game. It would
     * show the bonuses of something else for a copy with an id from that list, which goes up to
     * almost 42,000 by now.
     */
    public val copyIds: IntRange = 45_000..59_999

    /** The bits of `varobjs.fortification_1` to `3`, which can not be used in this module. */
    public val plateBits: List<IntRange> = listOf(19..22, 23..26, 27..30)

    /** The bits that are set if it is metal fabric, in the order of [plateBits]. */
    public val wovenBits: List<IntRange> = listOf(16..16, 17..17, 18..18)

    /** The slots that count as armor, with the most important one first. */
    public val armorWearpos: List<Wearpos> =
        listOf(
            Wearpos.Torso,
            Wearpos.Legs,
            Wearpos.LeftHand,
            Wearpos.Hat,
            Wearpos.Hands,
            Wearpos.Feet,
        )

    /**
     * The charged tome of fire, water and earth, and the devil's element. The client only gives
     * free runes for the normal ids of these, so they keep that id while they are worn. That is why
     * these always have both options themselves, no matter what is on them.
     */
    public val freeRuneShields: Set<Int> = setOf(20_714, 25_574, 30_064, 30_371)

    private class Copies(val firstId: Int, val name: String, val hasWoven: Boolean)

    private class Table(val copies: Map<Int, Copies>, val normalIds: Map<Int, Int>)

    @Volatile private var table = Table(emptyMap(), emptyMap())

    /** The normal ids of all armor that the client has copies of. */
    public val armorIds: Set<Int>
        get() = table.copies.keys

    /** Defenders are worn in the shield slot, but they can not be fortified. */
    public fun isDefender(type: UnpackedObjType): Boolean = type.category == DEFENDER_CATEGORY

    /** Metal fabric only fits on ranged and magic armor. */
    public fun canBeWoven(type: UnpackedObjType): Boolean = ArmorStyle.of(type) != ArmorStyle.Melee

    /** Returns `true` if there should be copies of [type]. Clothing without bonuses has none. */
    public fun isArmor(type: UnpackedObjType): Boolean {
        val hasName = type.name.isNotBlank() && type.name != ObjTypeBuilder.DEFAULT_NAME
        val isWorn = Wearpos[type.wearpos1] in armorWearpos
        return hasName && isWorn && !isDefender(type) && ArmorStyle.hasCombatBonus(type)
    }

    /** Returns the objs that have copies, in the order that the ids of the copies depend on. */
    public fun armor(types: Iterable<UnpackedObjType>): List<UnpackedObjType> =
        types.filter { it.id !in copyIds && isArmor(it) }.sortedBy { it.id }

    /** Returns the id of the copy with [plates] for the obj at [index] in the list of [armor]. */
    public fun copyId(index: Int, plates: Int, isWoven: Boolean = false): Int {
        require(plates in 1..MAX_PLATES) { "Armor has 1 to $MAX_PLATES plates: $plates" }
        return copyIds.first + index * COPIES + (plates - 1) + if (isWoven) MAX_PLATES else 0
    }

    /**
     * Returns what the copies of an obj with this [name] are called. Some other objs in the game
     * already end in `(f)` (e.g., `Masori body (f)`), and those should not be mixed up with plates.
     * They end in `(f++)` with plates on them. The normal `Masori body` can not use `(f)` either,
     * as that would look like the other obj.
     *
     * @param normalNames the names of all objs that are not copies.
     */
    public fun copyName(name: String, normalNames: Set<String>): String {
        val short = "$name (f)"
        return when {
            name.endsWith("(f)") -> name.removeSuffix("(f)") + "(f++)"
            short in normalNames -> "$name (fortified)"
            else -> short
        }
    }

    /**
     * Sets which copies can be used. The client does not draw a player at all if it does not know
     * something that the player wears, so this has to be given all objs in the cache of the
     * _client_. Armor without the right copies in there keeps its normal id, and so does all armor
     * until this is called.
     */
    public fun load(clientTypes: Iterable<UnpackedObjType>) {
        val types = clientTypes.associateBy { it.id }
        val normalNames = types.values.filter { it.id !in copyIds }.mapTo(HashSet()) { it.name }
        val copies = Int2ObjectOpenHashMap<Copies>()
        val normalIds = Int2IntOpenHashMap()
        armor(types.values).forEachIndexed { index, type ->
            val name = copyName(type.name, normalNames)
            val woven = canBeWoven(type)
            val last = copyId(index, MAX_PLATES, woven)
            val ids = copyId(index, plates = 1)..last
            if (ids.all { types[it]?.isCopyOf(type, name) == true }) {
                copies.put(type.id, Copies(ids.first, name, woven))
                ids.forEach { normalIds.put(it, type.id) }
            }
        }
        table = Table(copies, normalIds)
    }

    /** The cache can be older than the code, and then an id can belong to other armor. */
    private fun UnpackedObjType.isCopyOf(type: UnpackedObjType, name: String): Boolean =
        this.name == name && model == type.model && wearpos1 == type.wearpos1

    /**
     * Returns the number of plates in the [vars] of an obj. This only means anything for armor, as
     * some weapons use the same bits for their charges. (e.g., toxic blowpipe)
     */
    public fun plates(vars: Int): Int = plateBits.count { vars.getBits(it) != 0 }

    public fun clientId(obj: InvObj): Int = clientId(obj.id, obj.vars)

    public fun clientId(obj: Obj): Int = clientId(obj.type, obj.vars)

    /** Returns the id that the client has to be sent for the obj with this [id] and [vars]. */
    public fun clientId(id: Int, vars: Int): Int {
        val copies = (if (vars == 0) null else table.copies[id]) ?: return id
        val look = copies.look(vars) ?: return id
        val woven = if (look.isWoven) MAX_PLATES else 0
        return copies.firstId + look.plates - 1 + woven
    }

    /**
     * Returns what the plates on the [obj] look like, or `null` if the client shows it as a normal
     * obj. This only has a result if [clientId] returns the id of a copy.
     */
    public fun clientLook(obj: InvObj): FortifiedLook? =
        if (obj.vars == 0) null else table.copies[obj.id]?.look(obj.vars)

    /** Armor without copies for metal fabric is shown with solid plates. */
    private fun Copies.look(vars: Int): FortifiedLook? {
        val look = FortifiedLook.of(vars) ?: return null
        return look.copy(isWoven = look.isWoven && hasWoven)
    }

    /**
     * Returns the normal id for an [id] that the client sent. This can be given anything, also `-1`
     * for no obj, and returns everything that is not the id of a copy as it is.
     */
    public fun serverId(id: Int): Int = table.normalIds[id] ?: id

    /** Returns what the client calls the [obj], where [type] is its normal type. */
    public fun name(obj: InvObj, type: UnpackedObjType): String {
        val copies = if (clientId(obj) == obj.id) null else table.copies[obj.id]
        return copies?.name ?: type.name
    }
}
