package org.rsmod.content.skills.smithing

import org.rsmod.api.config.refs.params
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.random.GameRandom
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.UnpackedObjType
import org.rsmod.game.type.obj.Wearpos

/** The rules for putting plates and metal fabric on armor, and for losing them again. */
internal object ArmorFortifying {
    private val defenceParams =
        listOf(
            params.defence_stab,
            params.defence_slash,
            params.defence_crush,
            params.defence_magic,
            params.defence_ranged,
        )

    /**
     * Puts a [plate] on [armor] for the slot [wearpos], if the rules allow it.
     *
     * @param worn what the player wears if the [armor] is a part of it, or `null` if they carry it.
     *   Players can carry as many fortified pieces as they want.
     * @param material what metal fabric is made of, or `null` if the [plate] is a solid one.
     */
    fun fortify(
        worn: Inventory?,
        armor: InvObj,
        type: UnpackedObjType,
        wearpos: Wearpos,
        plate: Fortification,
        material: FabricMaterial? = null,
    ): Result {
        require(plate.isWoven == (material != null)) { "Wrong material for $plate: $material" }
        if (!FortifiedArmor.isArmor(wearpos)) {
            return Result.NotArmor
        }
        if (FortifiedArmor.isDefender(type)) {
            return Result.Defender
        }
        if (!FortifiedObjs.isArmor(type)) {
            return Result.NoBonuses
        }
        if (material != null && !material.fits(type)) {
            return Result.WrongFabric(needed = FabricMaterial.neededFor(type))
        }
        val current = FortifiedArmor.fortifications(armor, wearpos)
        if (current.size >= FortifiedArmor.MAX_FORTIFICATIONS) {
            return Result.Full(current)
        }
        if (material != null && current.any(Fortification::isWoven)) {
            val first = FabricMaterial.on(armor, type)
            if (first != material) {
                return Result.OtherFabric(first.displayName)
            }
        }
        val otherPieces = worn?.let(FortifiedArmor::fortifiedWearpos).orEmpty() - wearpos
        if (otherPieces.size >= FortifiedArmor.MAX_PIECES) {
            return Result.TooManyPieces
        }
        val fortifications = current + plate
        val fortified = FortifiedArmor.withFortifications(armor, fortifications)
        val made = if (material == null) fortified else FabricMaterial.remember(fortified, material)
        return Result.Fortified(made, fortifications)
    }

    /**
     * Returns where the player wears armor, with the best piece first. That is the one that has the
     * most defence of its own. If two have the same, it is the one that comes first in
     * [FortifiedArmor.armorWearpos].
     */
    fun bestFirst(worn: Inventory, typeOf: (InvObj) -> UnpackedObjType): List<Wearpos> {
        val types =
            FortifiedArmor.armorWearpos.mapNotNull { wearpos ->
                worn[wearpos.slot]?.let { wearpos to typeOf(it) }
            }
        return types.sortedByDescending { (_, type) -> ownDefence(type) }.map { it.first }
    }

    private fun ownDefence(type: UnpackedObjType): Int = defenceParams.sumOf { type.param(it) }

    /**
     * Takes a plate off [armor] for the slot [wearpos], or returns `null` if there is none on it.
     *
     * Armor looks like the plate or fabric that was put on first. So if there are both, the last
     * one of that kind comes off.
     */
    fun takeOff(armor: InvObj, type: UnpackedObjType, wearpos: Wearpos): TakenOff? {
        val current = FortifiedArmor.fortifications(armor, wearpos)
        val isWoven = (current.firstOrNull() ?: return null).isWoven
        val index = current.indexOfLast { it.isWoven == isWoven }
        val last = current[index]
        val remaining = current.filterIndexed { other, _ -> other != index }
        return TakenOff(
            obj = Reinforcement.objOf(last, FabricMaterial.on(armor, type)),
            plate = last,
            armor = FortifiedArmor.withFortifications(armor, remaining),
            remaining = remaining,
        )
    }

    /** @property obj what the player gets back. */
    data class TakenOff(
        val obj: ObjType,
        val plate: Fortification,
        val armor: InvObj,
        val remaining: List<Fortification>,
    )

    sealed class Result {
        data object NotArmor : Result()

        data object Defender : Result()

        /** It is only clothing, without any attack or defence bonuses. */
        data object NoBonuses : Result()

        /**
         * Metal fabric was used on armor that it does not fit on.
         *
         * @property needed the material that the fabric has to be made of, or `null` if the armor
         *   only takes solid plates.
         */
        data class WrongFabric(val needed: String?) : Result()

        /** The armor already has metal fabric on it that is made of another colour, [current]. */
        data class OtherFabric(val current: String) : Result()

        /** The armor already has the highest number of plates. */
        data class Full(val fortifications: List<Fortification>) : Result()

        /** The highest number of other worn pieces already have plates. */
        data object TooManyPieces : Result()

        data class Fortified(val armor: InvObj, val fortifications: List<Fortification>) : Result()
    }

    /**
     * Rolls the chance for an attack to break a plate off. This is one roll for everything that is
     * worn, no matter how many pieces are fortified. The plate that was added last breaks off a
     * random fortified piece. Only pieces and plates that count at the moment can lose one, so
     * blighted plates are safe outside the Wilderness. The armor itself is not damaged.
     */
    fun rollShatter(worn: Inventory, inWilderness: Boolean, random: GameRandom): Shattered? {
        val fortified = FortifiedArmor.activeWearpos(worn, inWilderness)
        if (fortified.isEmpty() || random.randomDouble() * 100 >= ShardRecipe.SHATTER_PERCENT) {
            return null
        }
        val wearpos = random.pick(fortified)
        val armor = checkNotNull(worn[wearpos.slot])
        val plates = FortifiedArmor.fortifications(armor, wearpos)
        val broken = plates.indexOfLast { inWilderness || !it.isBlighted }
        val remaining = plates.filterIndexed { index, _ -> index != broken }
        return Shattered(
            wearpos = wearpos,
            broken = plates[broken],
            armor = FortifiedArmor.withFortifications(armor, remaining),
            remaining = remaining,
        )
    }

    data class Shattered(
        val wearpos: Wearpos,
        val broken: Fortification,
        val armor: InvObj,
        val remaining: List<Fortification>,
    )
}
