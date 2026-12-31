@file:OptIn(UncheckedType::class)

package org.rsmod.api.player.bonus

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.varps
import org.rsmod.api.player.bonus.Fortification.EnchantedAdamantite
import org.rsmod.api.player.bonus.Fortification.EnchantedIron
import org.rsmod.api.player.bonus.Fortification.EnchantedMithril
import org.rsmod.api.player.bonus.Fortification.EnchantedRunite
import org.rsmod.api.player.bonus.Fortification.EnchantedSteel
import org.rsmod.api.player.bonus.Fortification.Iron
import org.rsmod.api.player.bonus.Fortification.Mithril
import org.rsmod.api.player.bonus.Fortification.Runite
import org.rsmod.api.testing.factory.invFactory
import org.rsmod.api.testing.factory.objTypeFactory
import org.rsmod.api.testing.factory.playerFactory
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.TypeResolver
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.param.ParamType
import org.rsmod.game.type.util.UncheckedType

class FortifiedArmorTest {
    @Test
    fun `the defence of every plate on every piece is added to all five defences`() {
        val bonuses =
            calculate(
                Wearpos.LeftHand to fortified(Runite, Runite, Runite),
                Wearpos.Feet to fortified(Iron, Mithril),
                Wearpos.Front to InvObj(OBJ, 1),
            )
        // The shield adds 7.5 and the boots add 2.
        assertEquals(List(5) { 10 }, bonuses.defences())
        assertEquals(List(9) { 0 }, bonuses.offences())
    }

    @Test
    fun `enchanted plates add melee accuracy and strength on top of their defence`() {
        val expected =
            mapOf(
                EnchantedIron to Triple(1, 2, 0),
                EnchantedSteel to Triple(1, 4, 0),
                EnchantedMithril to Triple(2, 2, 2),
                EnchantedAdamantite to Triple(2, 0, 2),
                EnchantedRunite to Triple(3, 0, 4),
            )
        for ((plate, amounts) in expected) {
            val (defence, accuracy, strength) = amounts
            val bonuses = calculate(Wearpos.Torso to fortified(plate))
            assertEquals(List(5) { defence }, bonuses.defences())
            val offences = List(3) { accuracy } + listOf(0, 0, strength, 0, 0, 0)
            assertEquals(offences, bonuses.offences())
        }
    }

    @Test
    fun `halves are added up over all pieces before they are rounded up`() {
        val iron = fortified(Iron)
        assertEquals(1, calculate(Wearpos.Torso to iron).defStab)
        assertEquals(1, calculate(Wearpos.Torso to iron, Wearpos.Legs to iron).defStab)
        val three = calculate(Wearpos.Torso to iron, Wearpos.Legs to iron, Wearpos.Hat to iron)
        assertEquals(2, three.defStab)
    }

    @Test
    fun `three of the same enchanted plate count three times`() {
        val plates = fortified(EnchantedRunite, EnchantedRunite, EnchantedRunite)
        val bonuses = calculate(Wearpos.Legs to plates)
        assertEquals(12, bonuses.meleeStr)
        assertEquals(8, bonuses.defStab)
    }

    @Test
    fun `only three pieces count, starting with the body, legs and shield`() {
        val full = fortified(EnchantedRunite, EnchantedRunite, EnchantedRunite)
        val all = FortifiedArmor.armorWearpos.map { it to full }.toTypedArray()
        val bonuses = calculate(*all)
        assertEquals(6, all.size)
        assertEquals(36, bonuses.meleeStr)
        assertEquals(List(5) { 23 }, bonuses.defences())

        // Iron on the first three, so the runite on the others would show if it did count.
        val body = listOf(Wearpos.Torso, Wearpos.Legs, Wearpos.LeftHand)
        val mixed = all.map { (pos, obj) -> pos to if (pos in body) fortified(Iron) else obj }
        assertEquals(List(5) { 2 }, calculate(*mixed.toTypedArray()).defences())
        assertEquals(36, calculate(*all.takeLast(3).toTypedArray()).meleeStr)
    }

    @Test
    fun `a fourth plate can not be stored`() {
        assertThrows<IllegalArgumentException> { fortified(Iron, Iron, Iron, Iron) }
    }

    @Test
    fun `charges of things that are not armor do not count as plates`() {
        val charged = InvObj(OBJ, 1, vars = -1)
        val bonuses = calculate(Wearpos.Front to charged, Wearpos.Ring to charged)
        assertEquals(List(5) { 0 }, bonuses.defences())
        assertEquals(List(9) { 0 }, bonuses.offences())
        assertEquals(
            emptyList<Fortification>(),
            FortifiedArmor.fortifications(charged, Wearpos.RightHand),
        )
    }

    @Test
    fun `the description leaves out what is not added`() {
        assertEquals("+2.5 defence", FortifiedArmor.describe(listOf(Runite)))
        assertEquals(
            "+4 defence, +6 melee accuracy, +2 melee strength",
            FortifiedArmor.describe(listOf(EnchantedSteel, EnchantedMithril, Mithril)),
        )
    }

    private fun WornBonuses.Bonuses.defences(): List<Int> =
        listOf(defStab, defSlash, defCrush, defRange, defMagic)

    private fun WornBonuses.Bonuses.offences(): List<Int> =
        listOf(
            offStab,
            offSlash,
            offCrush,
            offMagic,
            offRange,
            meleeStr,
            rangedStr,
            magicDmg,
            prayer,
        )

    private fun calculate(vararg worn: Pair<Wearpos, InvObj>): WornBonuses.Bonuses {
        val player = playerFactory.create { this.worn = invFactory.createWorn() }
        for ((wearpos, obj) in worn) {
            player.worn[wearpos.slot] = obj
        }
        val objTypes = ObjTypeList(mutableMapOf(OBJ to objTypeFactory.create(OBJ)))
        return WornBonuses(objTypes).calculate(player)
    }

    private fun fortified(vararg plates: Fortification): InvObj =
        FortifiedArmor.withFortifications(InvObj(OBJ, 1), plates.toList())

    private companion object {
        private const val OBJ = 1201

        /** These are usually loaded from the game cache, which is not available in unit tests. */
        @JvmStatic
        @BeforeAll
        fun setUp() {
            TypeResolver[varps.com_mode] = 43
            val numbers: List<ParamType<Int>> =
                listOf(
                    params.attack_stab,
                    params.attack_slash,
                    params.attack_crush,
                    params.attack_magic,
                    params.attack_ranged,
                    params.defence_stab,
                    params.defence_slash,
                    params.defence_crush,
                    params.defence_ranged,
                    params.defence_magic,
                    params.melee_strength,
                    params.ranged_strength,
                    params.additive_ranged_strength,
                    params.magic_damage,
                    params.item_prayer_bonus,
                    params.bonus_undead_buff,
                    params.bonus_slayer_buff,
                )
            numbers.forEach { TypeResolver.setDefault(it, 0) }
            TypeResolver.setDefault(params.bonus_undead_meleeonly, false)
            TypeResolver.setDefault(params.bonus_slayer_meleeonly, false)
        }
    }
}
