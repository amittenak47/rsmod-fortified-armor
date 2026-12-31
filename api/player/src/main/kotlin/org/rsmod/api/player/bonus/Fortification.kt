package org.rsmod.api.player.bonus

/**
 * One fortified plate that was put on a piece of armor, and what it adds while that armor is worn.
 *
 * @property id the number that is saved with the armor. Do not change the id of an existing entry,
 *   as that would change the armor that players already have.
 * @property defence the amount added to _each_ of the defence bonuses. Halves are kept until all
 *   plates that the player wears are added up, see [FortifiedArmor.wornDefence].
 * @property meleeAccuracy the amount added to _each_ of the stab, slash and crush attack bonuses.
 * @property meleeStrength the amount added to the melee strength bonus.
 */
public enum class Fortification(
    public val id: Int,
    public val defence: Double,
    public val meleeAccuracy: Int = 0,
    public val meleeStrength: Int = 0,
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
    EnchantedRunite(id = 10, defence = 2.5, meleeStrength = 4);

    public val isEnchanted: Boolean
        get() = meleeAccuracy > 0 || meleeStrength > 0

    public companion object {
        public operator fun get(id: Int): Fortification? = entries.firstOrNull { it.id == id }
    }
}
