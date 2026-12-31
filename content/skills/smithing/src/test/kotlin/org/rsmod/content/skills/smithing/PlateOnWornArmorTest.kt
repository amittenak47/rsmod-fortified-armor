@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.bonus.WornBonuses
import org.rsmod.api.player.hit.processor.StandardPlayerHitProcessor
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.worn.HeldEquipOp
import org.rsmod.api.player.worn.WornUnequipOp
import org.rsmod.game.hit.Hit
import org.rsmod.game.hit.HitType
import org.rsmod.game.hit.Hitmark
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.UncheckedType

/**
 * Sends the same message that the client sends when a selected inventory obj is used on a part of
 * the worn equipment tab, and lets the server's own packet handler deal with it.
 */
class PlateOnWornArmorTest {
    @Test
    fun `using a plate on worn armor fortifies it and uses up the plate`() {
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, ShardMetal.Runite.fortifiedPlate)
        game.useOnWorn(slot = 0, Wearpos.Torso)
        assertEquals(listOf(Fortification.Runite), game.plates(Wearpos.Torso))
        assertNull(game.player.inv[0])
        assertEquals(TestGame.PLATEBODY, game.player.worn[Wearpos.Torso.slot]?.id)
        assertEquals("+5" to GREEN, game.shownNumbers().last())
        assertEquals(
            "You fortify your rune_platebody. It now has 1 of 3 plates: +5 defence.",
            game.messages().last(),
        )
    }

    @Test
    fun `three plates add up and the fourth is refused and kept`() {
        val plates =
            arrayOf(
                ShardMetal.Runite.fortifiedPlate,
                ShardMetal.Steel.enchantedPlate,
                ShardMetal.Mithril.enchantedPlate,
                ShardMetal.Runite.enchantedPlate,
            )
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, *plates)
        for (slot in plates.indices) {
            game.useOnWorn(slot, Wearpos.Torso)
        }
        val expected =
            listOf(
                Fortification.Runite,
                Fortification.EnchantedSteel,
                Fortification.EnchantedMithril,
            )
        assertEquals(expected, game.plates(Wearpos.Torso))
        assertEquals(listOf(null, null, null, plates[3].id), (0..3).map { game.player.inv[it]?.id })
        assertEquals(listOf("+5" to GREEN, "+7" to CYAN, "+10" to CYAN), game.shownNumbers())
        assertEquals(
            "Your rune_platebody already has 3 plates on it. It can't hold any more.",
            game.messages().last(),
        )

        val bonuses = game.get(WornBonuses::class.java).calculate(game.player)
        assertEquals(10, bonuses.defStab)
        assertEquals(10, bonuses.defMagic)
        assertEquals(15, bonuses.offStab)
        assertEquals(15, bonuses.offSlash)
        assertEquals(15, bonuses.offCrush)
        assertEquals(5, bonuses.meleeStr)
        assertEquals(0, bonuses.offRange)
    }

    @Test
    fun `defenders, amulets and empty slots are refused and the plate is kept`() {
        val refused =
            listOf(
                Triple(Wearpos.LeftHand, TestGame.DEFENDER, "You can't fortify a defender."),
                Triple(Wearpos.Front, TestGame.AMULET, "You can only fortify armor."),
                Triple(Wearpos.Torso, null, "Nothing interesting happens."),
            )
        for ((wearpos, worn, message) in refused) {
            val plate = ShardMetal.Runite.enchantedPlate
            val game = game(wearpos to worn, plate)
            game.useOnWorn(slot = 0, wearpos)
            assertEquals(plate.id, game.player.inv[0]?.id)
            assertEquals(0, game.player.worn[wearpos.slot]?.vars ?: 0)
            assertEquals(message, game.messages().last())
        }
    }

    @Test
    fun `the plates stay on when the armor is taken off and put back on`() {
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, ShardMetal.Runite.enchantedPlate)
        game.useOnWorn(slot = 0, Wearpos.Torso)
        val player = game.player

        val torso = Wearpos.Torso.slot
        game.get(WornUnequipOp::class.java).unequip(player, torso, player.worn, player.inv)
        assertNull(player.worn[torso])
        assertEquals("" to GREEN, game.shownNumbers().last())
        assertEquals(0, game.get(WornBonuses::class.java).calculate(player).meleeStr)

        game.get(HeldEquipOp::class.java).equip(player, invSlot = 0, player.inv)
        assertNull(player.inv[0])
        assertEquals(listOf(Fortification.EnchantedRunite), game.plates(Wearpos.Torso))
        assertEquals("+5" to CYAN, game.shownNumbers().last())
        assertEquals(10, game.get(WornBonuses::class.java).calculate(player).meleeStr)
    }

    @Test
    fun `an attack breaks off the last plate and leaves the armor`() {
        val plates = arrayOf(ShardMetal.Iron.fortifiedPlate, ShardMetal.Runite.enchantedPlate)
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, *plates)
        game.useOnWorn(slot = 0, Wearpos.Torso)
        game.useOnWorn(slot = 1, Wearpos.Torso)

        game.random.next = { 1 }
        game.attack()
        assertEquals(2, game.plates(Wearpos.Torso).size)

        game.random.next = { 0 }
        game.attack()
        assertEquals(listOf(Fortification.Iron), game.plates(Wearpos.Torso))
        assertEquals("+1" to GREEN, game.shownNumbers().last())
        assertEquals(
            "A plate on your rune_platebody shatters! It has 1 of 3 plates left.",
            game.messages().last(),
        )

        game.attack()
        assertEquals(InvObj(TestGame.PLATEBODY, 1), game.player.worn[Wearpos.Torso.slot])
        assertEquals("" to GREEN, game.shownNumbers().last())

        val messages = game.messages().size
        game.attack()
        assertEquals(messages, game.messages().size)
    }

    @Test
    fun `blocked attacks can break a plate off, but poison can not`() {
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, ShardMetal.Iron.fortifiedPlate)
        game.useOnWorn(slot = 0, Wearpos.Torso)

        game.takeHit(Hitmark.fromNoSource(self = 1, source = 1, null, damage = 5, delay = 0))
        assertEquals(1, game.plates(Wearpos.Torso).size)
        assertEquals(94, game.player.hitpoints)

        game.attack(damage = 0)
        assertEquals(0, game.plates(Wearpos.Torso).size)
        assertEquals(94, game.player.hitpoints)
    }

    private fun game(worn: Pair<Wearpos, Int?>, vararg inv: ObjType): TestGame {
        val game = TestGame()
        val (wearpos, obj) = worn
        game.player.worn[wearpos.slot] = obj?.let { InvObj(it, 1) }
        inv.forEachIndexed { slot, type -> game.player.inv[slot] = InvObj(type) }
        game.client.sent.clear()
        return game
    }

    /** Lets the server's own hit code deal with an attack of an npc, also if it is blocked. */
    private fun TestGame.attack(damage: Int = 3) {
        takeHit(Hitmark.fromNpcSource(self = 1, source = 1, null, damage, delay = 0, slotId = 1))
    }

    private fun TestGame.takeHit(hitmark: Hitmark) {
        val hit = Hit(HitType.Ranged, hitmark, sourceUid = 1, righthandObj = null, null)
        access { with(StandardPlayerHitProcessor) { process(hit) } }
    }

    private fun TestGame.plates(wearpos: Wearpos): List<Fortification> =
        FortifiedArmor.fortifications(player.worn[wearpos.slot], wearpos)

    private companion object {
        private const val GREEN = 0x00ff00
        private const val CYAN = 0x00ffff
    }
}
