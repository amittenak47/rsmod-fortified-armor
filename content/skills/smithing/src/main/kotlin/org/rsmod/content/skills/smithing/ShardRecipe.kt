package org.rsmod.content.skills.smithing

/**
 * The amounts used to make fortified plates and metal fabric. Change them here and run
 * Test-Mod.cmd.
 */
internal object ShardRecipe {
    /** Shards made from one bar. */
    const val SHARDS_PER_BAR = 5

    /** Shards hammered into one unfinished plate, to make a fortified plate. */
    const val SHARDS_PER_PLATE = 10

    /** Shards hammered into one unfinished plate, to make the cheaper blighted plate. */
    const val SHARDS_PER_BLIGHTED_PLATE = 5

    /** Shards sewn onto the material of one piece of metal fabric. */
    const val SHARDS_PER_FABRIC = 10

    /** Shards sewn onto the material of one piece of the cheaper blighted fabric. */
    const val SHARDS_PER_BLIGHTED_FABRIC = 5

    /** Dragon leather of one colour used for one piece of metal fabric, blighted or not. */
    const val LEATHER_PER_FABRIC = 3

    /** Mystic fabric used for one piece of metal fabric, blighted or not. */
    const val MYSTIC_PER_FABRIC = 2

    /** Thread used up for one piece of metal fabric. The needle is not used up. */
    const val THREAD_PER_FABRIC = 1

    /** Mystic fabric from cutting up one piece of the mystic set. */
    const val FABRIC_FROM_MYSTIC_GLOVES = 1
    const val FABRIC_FROM_MYSTIC_BOOTS = 1
    const val FABRIC_FROM_MYSTIC_HAT = 2
    const val FABRIC_FROM_MYSTIC_ROBE_BOTTOM = 8
    const val FABRIC_FROM_MYSTIC_ROBE_TOP = 12

    /** Studs cut from one gem. */
    const val STUDS_PER_GEM = 4

    /** Studs used up when one fortified plate or piece of metal fabric is enchanted. */
    const val STUDS_PER_ENCHANT = 4

    /** Game cycles (0.6 seconds each) it takes to break one bar into shards. */
    const val CYCLES_PER_BAR = 3

    /** Game cycles (0.6 seconds each) it takes to smith one bar into an unfinished plate. */
    const val CYCLES_PER_UNFINISHED_PLATE = 4

    /** Game cycles (0.6 seconds each) it takes to hammer the shards into one plate. */
    const val CYCLES_PER_PLATE = 4

    /** Game cycles (0.6 seconds each) it takes to sew one piece of metal fabric. */
    const val CYCLES_PER_FABRIC = 4

    /** Game cycles (0.6 seconds each) it takes to cut one gem into studs. */
    const val CYCLES_PER_GEM = 2

    /**
     * Game cycles (0.6 seconds each) after a plate was put on or taken off before the next one. It
     * does not hold up the next attack.
     */
    const val CYCLES_PER_FITTING = 2

    /** The chance that an attack breaks a plate off, out of 100. */
    const val SHATTER_PERCENT = 12.5

    /**
     * The runes needed to enchant a plate, based on the [count] that the normal spell needs of the
     * same rune: a fifth more, and always at least one more.
     */
    fun runesToEnchant(count: Int): Int = count + maxOf(1, count / 5)
}
