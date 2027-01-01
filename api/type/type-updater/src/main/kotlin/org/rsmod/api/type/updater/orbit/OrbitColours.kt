package org.rsmod.api.type.updater.orbit

import org.rsmod.game.type.obj.FortifiedLook

/**
 * The colours of the plates and their studs: hue (6 bits), saturation (3 bits) and lightness (7
 * bits). They have to be the same as `MetalColours` and `GemColours` of the plates as items, which
 * can not be used here.
 */
public object OrbitColours {
    /** From iron to runite. */
    private val metals = listOf(40, 74, 43_304, 21_669, 36_141)
    private val shines = listOf(53, 99, 43_317, 21_681, 36_156)

    /** The gem that each metal is enchanted with, from sapphire to dragonstone. */
    private val gems = listOf(42_964, 21_460, 954, 127, 50_752)

    private const val BLIGHTED_LIGHTNESS = 0.34

    public fun metal(look: FortifiedLook): Int = metals[look.metal].darkenedIf(look.isBlighted)

    public fun studs(look: FortifiedLook): Int =
        if (look.isEnchanted) gems[look.metal] else shines[look.metal].darkenedIf(look.isBlighted)

    private fun Int.darkenedIf(isBlighted: Boolean): Int {
        if (!isBlighted) {
            return this
        }
        val lightness = (this and 0x7F) * BLIGHTED_LIGHTNESS
        // The client does not go below this lightness either.
        return (this and 0x7F.inv()) or lightness.toInt().coerceAtLeast(2)
    }
}
