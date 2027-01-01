package org.rsmod.api.player.bonus

/**
 * One fortified plate that was put on a piece of armor, and what it adds while that armor is worn.
 * Metal fabric is used in the same way as a plate, and adds the same as the plate of its metal.
 *
 * @property id the number that is saved with the armor. Do not change the id of an existing entry,
 *   as that would change the armor that players already have. Metal fabric has the id of the plate
 *   that it is equal to, and [isWoven] is saved next to it.
 * @property defence the amount added to _each_ of the defence bonuses. Halves are kept until all
 *   plates that the player wears are added up, see [FortifiedArmor.wornDefence].
 * @property meleeAccuracy the amount added to _each_ of the stab, slash and crush attack bonuses.
 * @property meleeStrength the amount added to the melee strength bonus.
 * @property isBlighted if the plate only counts in the Wilderness.
 * @property isWoven if this is metal fabric and not a solid plate.
 */
public enum class Fortification(
    public val id: Int,
    public val defence: Double,
    public val meleeAccuracy: Int = 0,
    public val meleeStrength: Int = 0,
    public val isBlighted: Boolean = false,
    public val isWoven: Boolean = false,
) {
    Iron(id = 1, defence = 0.5),
    Steel(id = 2, defence = 1.0),
    Mithril(id = 3, defence = 1.5),
    Adamantite(id = 4, defence = 2.0),
    Runite(id = 5, defence = 2.5),
    EnchantedIron(id = 6, defence = 0.5, meleeAccuracy = 2),
    EnchantedSteel(id = 7, defence = 1.0, meleeAccuracy = 4),
    EnchantedMithril(id = 8, defence = 1.5, meleeAccuracy = 2, meleeStrength = 2),
    EnchantedAdamantite(id = 9, defence = 2.0, meleeStrength = 2),
    EnchantedRunite(id = 10, defence = 2.5, meleeStrength = 4),
    BlightedIron(id = 11, defence = 0.5, isBlighted = true),
    BlightedSteel(id = 12, defence = 1.0, isBlighted = true),
    BlightedMithril(id = 13, defence = 1.5, isBlighted = true),
    BlightedAdamantite(id = 14, defence = 2.0, isBlighted = true),
    BlightedRunite(id = 15, defence = 2.5, isBlighted = true),
    IronFabric(Iron),
    SteelFabric(Steel),
    MithrilFabric(Mithril),
    AdamantiteFabric(Adamantite),
    RuniteFabric(Runite),
    EnchantedIronFabric(EnchantedIron),
    EnchantedSteelFabric(EnchantedSteel),
    EnchantedMithrilFabric(EnchantedMithril),
    EnchantedAdamantiteFabric(EnchantedAdamantite),
    EnchantedRuniteFabric(EnchantedRunite),
    BlightedIronFabric(BlightedIron),
    BlightedSteelFabric(BlightedSteel),
    BlightedMithrilFabric(BlightedMithril),
    BlightedAdamantiteFabric(BlightedAdamantite),
    BlightedRuniteFabric(BlightedRunite);

    /** Metal fabric that is equal to a [plate]. */
    constructor(
        plate: Fortification
    ) : this(
        id = plate.id,
        defence = plate.defence,
        meleeAccuracy = plate.meleeAccuracy,
        meleeStrength = plate.meleeStrength,
        isBlighted = plate.isBlighted,
        isWoven = true,
    )

    public val isEnchanted: Boolean
        get() = meleeAccuracy > 0 || meleeStrength > 0

    public companion object {
        /** Returns the plate with this [id], or the metal fabric that is equal to it. */
        public operator fun get(id: Int, isWoven: Boolean = false): Fortification? =
            entries.firstOrNull { it.id == id && it.isWoven == isWoven }
    }
}
