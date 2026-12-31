package org.rsmod.content.skills.smithing

import org.rsmod.api.combat.commons.magic.MagicSpell
import org.rsmod.game.type.obj.ObjType

/** The rules for casting an enchant spell on a fortified plate. */
internal object PlateEnchanting {
    /** Returns the same spell with the higher rune cost of [ShardRecipe.runesToEnchant]. */
    fun withPlateCost(spell: MagicSpell): MagicSpell {
        val reqs =
            spell.objReqs.map { req ->
                // Anything that has to be worn (e.g., a staff) is not used up.
                if (req.wornSlot != null) {
                    req
                } else {
                    req.copy(count = ShardRecipe.runesToEnchant(req.count))
                }
            }
        return spell.copy(objReqs = reqs)
    }

    /**
     * Checks if the spell of [gem] works on [target], for a player who has [studsHeld] studs of
     * that gem.
     */
    fun check(gem: StudGem, target: ObjType, studsHeld: Int): Result {
        val metal =
            ShardMetal.entries.firstOrNull { it.fortifiedPlate.id == target.id }
                ?: return Result.NotFortifiedPlate
        if (metal.gem != gem) {
            return Result.WrongSpell(metal)
        }
        if (studsHeld < ShardRecipe.STUDS_PER_ENCHANT) {
            return Result.NotEnoughStuds(studsHeld)
        }
        return Result.Allowed(metal)
    }

    sealed class Result {
        data object NotFortifiedPlate : Result()

        data class WrongSpell(val metal: ShardMetal) : Result()

        data class NotEnoughStuds(val held: Int) : Result()

        data class Allowed(val metal: ShardMetal) : Result()
    }
}
