package org.rsmod.game.type.obj

import org.rsmod.utils.bits.getBits

/**
 * Decides how plates look on a piece of armor: thick joints on melee armor, plates on hide on
 * ranged armor, and plates that orbit the player on magic armor.
 */
public enum class ArmorStyle {
    Melee,
    Ranged,
    Magic;

    public companion object {
        // The ids of the params, which can not be used by name in this module.
        private val MELEE_ATTACK = 0..2
        private const val MAGIC_ATTACK = 3
        private const val RANGED_ATTACK = 4
        private val DEFENCE = 5..9

        private fun UnpackedObjType.bonus(param: Int): Int =
            paramMap?.primitiveMap?.get(param) as? Int ?: 0

        /** Returns `true` if [type] has any attack or defence bonus, so it is not only clothing. */
        public fun hasCombatBonus(type: UnpackedObjType): Boolean =
            (MELEE_ATTACK.first..DEFENCE.last).any { type.bonus(it) != 0 }

        /** The highest attack bonus decides. Armor that does not help any attack is for melee. */
        public fun of(type: UnpackedObjType): ArmorStyle {
            val melee = MELEE_ATTACK.maxOf { type.bonus(it) }
            val magic = type.bonus(MAGIC_ATTACK)
            val ranged = type.bonus(RANGED_ATTACK)
            return when {
                magic > 0 && magic >= melee && magic >= ranged -> Magic
                ranged > 0 && ranged > melee && ranged > magic -> Ranged
                else -> Melee
            }
        }
    }
}

/**
 * What the plates on one piece of armor look like. A piece can hold different ones, but it only has
 * one look, which is the one of the plate that was put on first.
 *
 * @property plates the number of plates on the piece.
 * @property metal `0` for iron, up to `4` for runite.
 * @property isWoven if it is a metal fabric and not a solid plate.
 */
public data class FortifiedLook(
    val plates: Int,
    val metal: Int,
    val isEnchanted: Boolean,
    val isBlighted: Boolean,
    val isWoven: Boolean,
) {
    public companion object {
        public const val METALS: Int = 5

        /**
         * Returns the look for the [vars] of an obj, or `null` without plates. The numbers that are
         * stored for a plate are 1 to 5 for normal, 6 to 10 for enchanted and 11 to 15 for blighted
         * ones, each from iron to runite.
         */
        public fun of(vars: Int): FortifiedLook? {
            val first = FortifiedObjs.plateBits.indexOfFirst { vars.getBits(it) != 0 }
            if (first == -1) {
                return null
            }
            val plate = vars.getBits(FortifiedObjs.plateBits[first]) - 1
            return FortifiedLook(
                plates = FortifiedObjs.plates(vars),
                metal = plate % METALS,
                isEnchanted = plate / METALS == 1,
                isBlighted = plate / METALS == 2,
                isWoven = vars.getBits(FortifiedObjs.wovenBits[first]) != 0,
            )
        }
    }
}

/**
 * The textures of our own for plates on worn armor. The client can only give a worn obj other
 * colours per player if it has exactly two of them, and much of the armor already uses those for
 * something else. Textures do not have that problem, so every metal is a small plain texture.
 *
 * Models with plates always use [MAIN] and [STUDS]. Models with metal fabric use [EDGES] and
 * [THREAD], which move, so that light runs along the threads. Those are then replaced by the ones
 * that [first] and [second] return.
 */
public object FortifiedTextures {
    private const val METALS = FortifiedLook.METALS
    private const val FABRICS = 3

    private const val FIRST = 140
    private const val FIRST_METAL = FIRST
    private const val FIRST_STUDS = FIRST_METAL + 2 * METALS
    private const val FIRST_GEM = FIRST_STUDS + 2 * METALS
    private const val FIRST_EDGES = FIRST_GEM + METALS
    private const val FIRST_THREAD = FIRST_EDGES + FABRICS * METALS

    /**
     * All ids, in the order: metals, studs (5 normal and 5 blighted each), 5 gems, edges, threads
     * (5 normal, 5 enchanted and 5 blighted each). RuneLite can not move textures with an id
     * above 255.
     */
    public val ids: IntRange = FIRST until FIRST_THREAD + FABRICS * METALS

    public const val MAIN: Int = FIRST_METAL
    public const val STUDS: Int = FIRST_STUDS
    public const val EDGES: Int = FIRST_EDGES
    public const val THREAD: Int = FIRST_THREAD

    /** What metal fabric can be, which decides the colour of the light in its threads. */
    public enum class Fabric {
        Normal,
        /** The light has the colour of the gem. */
        Enchanted,
        Blighted,
    }

    public fun metal(metal: Int, isBlighted: Boolean): Int = id(FIRST_METAL, metal, isBlighted)

    public fun metalStuds(metal: Int, isBlighted: Boolean): Int = id(FIRST_STUDS, metal, isBlighted)

    /** The colour of the gem that a plate of this [metal] is enchanted with. */
    public fun gemStuds(metal: Int): Int = id(FIRST_GEM, metal, isBlighted = false)

    /** A short thread along the edge of a scale on dragonhide. */
    public fun edge(metal: Int, fabric: Fabric): Int = id(FIRST_EDGES, metal, fabric)

    /** A long thread of metal fabric. */
    public fun thread(metal: Int, fabric: Fabric): Int = id(FIRST_THREAD, metal, fabric)

    /** The texture that replaces [MAIN] or [EDGES]. */
    public fun first(look: FortifiedLook): Int =
        if (look.isWoven) edge(look.metal, look.fabric) else metal(look.metal, look.isBlighted)

    /** The texture that replaces [STUDS] or [THREAD]. */
    public fun second(look: FortifiedLook): Int =
        when {
            look.isWoven -> thread(look.metal, look.fabric)
            look.isEnchanted -> gemStuds(look.metal)
            else -> metalStuds(look.metal, look.isBlighted)
        }

    private val FortifiedLook.fabric: Fabric
        get() =
            when {
                isBlighted -> Fabric.Blighted
                isEnchanted -> Fabric.Enchanted
                else -> Fabric.Normal
            }

    private fun id(first: Int, metal: Int, fabric: Fabric): Int =
        id(first + fabric.ordinal * METALS, metal, isBlighted = false)

    private fun id(first: Int, metal: Int, isBlighted: Boolean): Int {
        require(metal in 0 until METALS) { "Unknown metal: $metal" }
        return first + metal + if (isBlighted) METALS else 0
    }
}
