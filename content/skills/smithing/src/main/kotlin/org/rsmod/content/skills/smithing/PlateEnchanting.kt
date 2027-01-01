package org.rsmod.content.skills.smithing

import org.rsmod.api.combat.commons.magic.MagicSpell
import org.rsmod.game.type.obj.ObjType

/** The rules for casting an enchant spell on a fortified plate or on metal fabric. */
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
        val plate = Reinforcement.of(target) ?: return Result.NotFortifiedPlate
        if (target.id == plate.blighted.id) {
            return Result.Blighted(plate)
        }
        if (target.id != plate.normal.id) {
            return Result.NotFortifiedPlate
        }
        if (plate.metal.gem != gem) {
            return Result.WrongSpell(plate)
        }
        if (studsHeld < ShardRecipe.STUDS_PER_ENCHANT) {
            return Result.NotEnoughStuds(plate, studsHeld)
        }
        return Result.Allowed(plate)
    }

    sealed class Result {
        data object NotFortifiedPlate : Result()

        data class Blighted(val plate: Reinforcement) : Result()

        data class WrongSpell(val plate: Reinforcement) : Result()

        data class NotEnoughStuds(val plate: Reinforcement, val held: Int) : Result()

        data class Allowed(val plate: Reinforcement) : Result()
    }
}
