package org.rsmod.content.skills.smithing

import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.random.GameRandom
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos

/** The rules for putting plates on armor that is worn, and for losing them again. */
internal object ArmorFortifying {
    fun fortify(
        armor: InvObj,
        type: UnpackedObjType,
        wearpos: Wearpos,
        plate: Fortification,
    ): Result {
        if (!FortifiedArmor.isArmor(wearpos)) {
            return Result.NotArmor
        }
        if (FortifiedArmor.isDefender(type)) {
            return Result.Defender
        }
        val current = FortifiedArmor.fortifications(armor, wearpos)
        if (current.size >= FortifiedArmor.MAX_FORTIFICATIONS) {
            return Result.Full
        }
        val fortifications = current + plate
        val fortified = FortifiedArmor.withFortifications(armor, fortifications)
        return Result.Fortified(fortified, fortifications)
    }

    sealed class Result {
        data object NotArmor : Result()

        data object Defender : Result()

        /** The armor already has the highest number of plates. */
        data object Full : Result()

        data class Fortified(val armor: InvObj, val fortifications: List<Fortification>) : Result()
    }

    /**
     * Rolls the chance for an attack to break a plate off. This is one roll for everything that is
     * worn, no matter how many pieces are fortified. The plate that was added last breaks off a
     * random fortified piece. The armor itself is not damaged.
     */
    fun rollShatter(worn: Inventory, random: GameRandom): Shattered? {
        val fortified =
            Wearpos.entries.filter { FortifiedArmor.fortifications(worn[it.slot], it).isNotEmpty() }
        if (fortified.isEmpty() || !random.randomBoolean(ShardRecipe.SHATTER_CHANCE)) {
            return null
        }
        val wearpos = random.pick(fortified)
        val armor = checkNotNull(worn[wearpos.slot])
        val remaining = FortifiedArmor.fortifications(armor, wearpos).dropLast(1)
        return Shattered(
            wearpos = wearpos,
            armor = FortifiedArmor.withFortifications(armor, remaining),
            remaining = remaining,
        )
    }

    data class Shattered(
        val wearpos: Wearpos,
        val armor: InvObj,
        val remaining: List<Fortification>,
    )
}
