package org.rsmod.content.skills.smithing

/** The amounts used to make fortified plates. Change them here and run Test-Mod.cmd. */
internal object ShardRecipe {
    /** Shards made from one bar at a furnace. */
    const val SHARDS_PER_BAR = 5

    /** Shards combined into one armor plate. */
    const val SHARDS_PER_PLATE = 140

    /** Studs cut from one gem. */
    const val STUDS_PER_GEM = 4

    /** Studs used up when one fortified plate is enchanted. */
    const val STUDS_PER_ENCHANT = 4

    /** Game cycles (0.6 seconds each) it takes to turn one bar into shards. */
    const val CYCLES_PER_BAR = 3

    /** Game cycles (0.6 seconds each) it takes to shape one plate on an anvil. */
    const val CYCLES_PER_PLATE = 4

    /** Game cycles (0.6 seconds each) it takes to cut one gem into studs. */
    const val CYCLES_PER_GEM = 2

    /** The chance that an attack breaks a plate off, as `1 in N`. A chance of 1 in 8 is 12.5%. */
    const val SHATTER_CHANCE = 8

    /**
     * The runes needed to enchant a plate, based on the [count] that the normal spell needs of the
     * same rune: a fifth more, and always at least one more.
     */
    fun runesToEnchant(count: Int): Int = count + maxOf(1, count / 5)
}
