package org.rsmod.api.player.bonus

/**
 * One fortified plate that was put on a piece of armor, and what it adds while that armor is worn.
 *
 * @property id the number that is saved with the armor. Do not change the id of an existing entry,
 *   as that would change the armor that players already have.
 * @property defence the amount added to _each_ of the defence bonuses.
 * @property meleeAccuracy the amount added to _each_ of the stab, slash and crush attack bonuses.
 * @property meleeStrength the amount added to the melee strength bonus.
 */
public enum class Fortification(
    public val id: Int,
    public val defence: Int,
    public val meleeAccuracy: Int = 0,
    public val meleeStrength: Int = 0,
) {
    Iron(id = 1, defence = 1),
    Steel(id = 2, defence = 2),
    Mithril(id = 3, defence = 3),
    Adamantite(id = 4, defence = 4),
    Runite(id = 5, defence = 5),
    EnchantedIron(id = 6, defence = 1, meleeAccuracy = 5),
    EnchantedSteel(id = 7, defence = 2, meleeAccuracy = 10),
    EnchantedMithril(id = 8, defence = 3, meleeAccuracy = 5, meleeStrength = 5),
    EnchantedAdamantite(id = 9, defence = 4, meleeStrength = 5),
    EnchantedRunite(id = 10, defence = 5, meleeStrength = 10);

    public val isEnchanted: Boolean
        get() = meleeAccuracy > 0 || meleeStrength > 0

    public companion object {
        public operator fun get(id: Int): Fortification? = entries.firstOrNull { it.id == id }
    }
}
