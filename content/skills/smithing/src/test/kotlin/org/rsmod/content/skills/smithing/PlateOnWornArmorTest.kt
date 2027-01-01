@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import net.rsprot.protocol.game.outgoing.sound.SynthSound
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.bonus.WornBonuses
import org.rsmod.api.player.hit.processor.StandardPlayerHitProcessor
import org.rsmod.api.player.stat.hitpoints
import org.rsmod.api.player.worn.HeldEquipOp
import org.rsmod.api.player.worn.WornUnequipOp
import org.rsmod.content.skills.smithing.configs.SmithingSynths
import org.rsmod.game.hit.Hit
import org.rsmod.game.hit.HitType
import org.rsmod.game.hit.Hitmark
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.UncheckedType
import org.rsmod.map.CoordGrid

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
        assertEquals("+2.5" to GREEN, game.shownNumbers().last())
        assertEquals(
            "You fortify your rune_platebody. It now has 1 of 3 plates: +2.5 defence.",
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
        assertEquals(listOf("+2.5" to GREEN, "+3.5" to CYAN, "+5" to CYAN), game.shownNumbers())
        assertEquals(
            "Your rune_platebody (f) already has 3 plates on it. It can't hold any more.",
            game.messages().last(),
        )

        val bonuses = game.get(WornBonuses::class.java).calculate(game.player)
        assertEquals(5, bonuses.defStab)
        assertEquals(5, bonuses.defMagic)
        assertEquals(6, bonuses.offStab)
        assertEquals(6, bonuses.offSlash)
        assertEquals(6, bonuses.offCrush)
        assertEquals(2, bonuses.meleeStr)
        assertEquals(0, bonuses.offRange)
    }

    @Test
    fun `spare plates can not be put on all at once, and each one holds up the next attack`() {
        val plate = ShardMetal.Runite.fortifiedPlate
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, plate, plate, plate)
        val player = game.player
        game.useOnWorn(slot = 0, Wearpos.Torso)
        assertEquals(player.currentMapClock + 2, player.attackHoldDelay)

        for (wait in 0..1) {
            game.useOnWorn(slot = 1, Wearpos.Torso, wait = wait)
            assertEquals(1, game.plates(Wearpos.Torso).size)
            assertEquals(plate.id, player.inv[1]?.id)
            assertEquals("You're still busy with the last one.", game.messages().last())
        }
        game.useOnWorn(slot = 1, Wearpos.Torso, wait = 1)
        assertEquals(2, game.plates(Wearpos.Torso).size)
        assertEquals(player.currentMapClock + 2, player.attackHoldDelay)

        // Someone who just attacked with a slow weapon waits for that, and for the plate as well.
        game.cycle(2)
        player.actionDelay = player.currentMapClock + 5
        game.useOnWorn(slot = 2, Wearpos.Torso, wait = 0)
        assertEquals(3, game.plates(Wearpos.Torso).size)
        assertEquals(player.currentMapClock + 7, player.attackHoldDelay)
        // Skills wait for this one. (e.g., woodcutting)
        assertEquals(player.currentMapClock + 5, player.actionDelay)
    }

    @Test
    fun `a player who can't do anything for a moment keeps the plate`() {
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, ShardMetal.Runite.fortifiedPlate)
        game.cycle()
        game.player.delay(3)
        game.useOnWorn(slot = 0, Wearpos.Torso, wait = 0)
        assertEquals(emptyList<Fortification>(), game.plates(Wearpos.Torso))
        assertEquals(ShardMetal.Runite.fortifiedPlate.id, game.player.inv[0]?.id)

        game.useOnWorn(slot = 0, Wearpos.Torso, wait = 4)
        assertEquals(1, game.plates(Wearpos.Torso).size)
    }

    @Test
    fun `a plate that is refused does not hold anything up`() {
        val plate = ShardMetal.Runite.fortifiedPlate
        val game = game(Wearpos.LeftHand to TestGame.DEFENDER, plate)
        game.player.worn[Wearpos.Torso.slot] = InvObj(TestGame.PLATEBODY, 1)
        game.useOnWorn(slot = 0, Wearpos.LeftHand)
        assertEquals(-1, game.player.attackHoldDelay)
        game.useOnWorn(slot = 0, Wearpos.Torso, wait = 0)
        assertEquals(1, game.plates(Wearpos.Torso).size)
    }

    @Test
    fun `plates can be taken off again, the last one first, and are the same as before`() {
        val plates =
            arrayOf(
                ShardMetal.Runite.fortifiedPlate,
                ShardMetal.Steel.enchantedPlate,
                ShardMetal.Iron.blightedPlate,
            )
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, *plates)
        plates.indices.forEach { game.useOnWorn(it, Wearpos.Torso) }

        game.takeOffWorn(Wearpos.Torso)
        assertEquals(ShardMetal.Iron.blightedPlate.id, game.player.inv[0]?.id)
        assertEquals(
            "You take a plate off your rune_platebody (f). It has 2 of 3 plates left.",
            game.messages().last(),
        )
        assertEquals("+3.5" to CYAN, game.shownNumbers().last())

        // This takes as long as putting one on.
        game.takeOffWorn(Wearpos.Torso, wait = 1)
        assertEquals("You're still busy with the last one.", game.messages().last())
        assertEquals(2, game.plates(Wearpos.Torso).size)
        assertEquals(game.player.currentMapClock + 1, game.player.attackHoldDelay)

        game.takeOffWorn(Wearpos.Torso)
        game.takeOffWorn(Wearpos.Torso)
        val held = (0..3).map { game.player.inv[it]?.id }
        assertEquals(plates.reversed().map { it.id } + null, held)
        assertEquals(InvObj(TestGame.PLATEBODY, 1), game.player.worn[Wearpos.Torso.slot])
        assertEquals(
            "You take a plate off your rune_platebody. It has none left.",
            game.messages().last(),
        )
        assertEquals("", game.shownNumbers().last().first)

        // Armor without plates does not have the option, so clicking it does nothing.
        game.takeOffWorn(Wearpos.Torso)
        assertEquals(3, game.player.inv.filterNotNull().size)
        assertEquals(InvObj(TestGame.PLATEBODY, 1), game.player.worn[Wearpos.Torso.slot])
    }

    @Test
    fun `a plate stays on if there is no space for it`() {
        val game = game(Wearpos.Torso to null)
        game.wearFortified(Wearpos.Torso)
        for (slot in game.player.inv.indices) {
            game.player.inv[slot] = InvObj(ShardMetal.Iron.bar)
        }
        game.takeOffWorn(Wearpos.Torso)
        assertEquals("You don't have enough inventory space.", game.messages().last())
        assertEquals(listOf(Fortification.EnchantedRunite), game.plates(Wearpos.Torso))
        assertEquals(-1, game.player.attackHoldDelay)
    }

    @Test
    fun `a fourth piece is refused and the plate is kept`() {
        val plate = ShardMetal.Runite.enchantedPlate
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, plate)
        val fortified = listOf(Wearpos.Legs, Wearpos.Hat, Wearpos.Feet)
        fortified.forEach { game.wearFortified(it) }

        game.useOnWorn(slot = 0, Wearpos.Torso)
        assertEquals(plate.id, game.player.inv[0]?.id)
        assertEquals(emptyList<Fortification>(), game.plates(Wearpos.Torso))
        assertEquals(
            "You can only have 3 fortified pieces of armor on at a time.",
            game.messages().last(),
        )

        game.useOnWorn(slot = 0, Wearpos.Feet)
        assertNull(game.player.inv[0])
        assertEquals(2, game.plates(Wearpos.Feet).size)
    }

    @Test
    fun `swapping in a fourth fortified piece does not add its bonuses to the others`() {
        val game = game(Wearpos.Torso to null)
        val player = game.player
        val others = listOf(Wearpos.Legs, Wearpos.Hat, Wearpos.Feet)
        others.forEach { game.wearFortified(it) }
        player.inv[0] = fortified()
        fun strength() = game.get(WornBonuses::class.java).calculate(player).meleeStr
        assertEquals(12, strength())

        game.get(HeldEquipOp::class.java).equip(player, invSlot = 0, player.inv)
        assertEquals(1, game.plates(Wearpos.Torso).size)
        assertEquals(12, strength())
        // The legs, helmet and boots, and then the body that was put on. The boots stop counting.
        val numbers = listOf("+2.5" to CYAN, "+2.5" to CYAN, "+2.5" to GREY, "+2.5" to CYAN)
        assertEquals(numbers, game.shownNumbers())
        assertEquals(
            "Only 3 fortified pieces of armor count at a time. " +
                "The plates on these do nothing now: rune_platebody (f).",
            game.messages().last(),
        )

        game.client.sent.clear()
        val torso = Wearpos.Torso.slot
        game.get(WornUnequipOp::class.java).unequip(player, torso, player.worn, player.inv)
        assertEquals(12, strength())
        assertEquals(List(3) { "+2.5" to CYAN } + ("" to GREEN), game.shownNumbers())
        assertEquals(emptyList<String>(), game.messages())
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
        assertEquals("+2.5" to CYAN, game.shownNumbers().last())
        assertEquals(4, game.get(WornBonuses::class.java).calculate(player).meleeStr)
    }

    @Test
    fun `an attack breaks off the last plate and leaves the armor`() {
        val plates = arrayOf(ShardMetal.Iron.fortifiedPlate, ShardMetal.Runite.enchantedPlate)
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, *plates)
        game.useOnWorn(slot = 0, Wearpos.Torso)
        game.useOnWorn(slot = 1, Wearpos.Torso)

        game.random.nextDouble = { 0.225 }
        game.attack()
        assertEquals(2, game.plates(Wearpos.Torso).size)

        game.random.nextDouble = { 0.2249 }
        game.attack()
        assertEquals(listOf(Fortification.Iron), game.plates(Wearpos.Torso))
        assertEquals("+0.5" to GREEN, game.shownNumbers().last())
        assertEquals(
            "A plate on your rune_platebody (f) shatters! It has 1 of 3 plates left.",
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
    fun `other players see the armor change with every plate that is added or breaks`() {
        val plates = arrayOf(ShardMetal.Iron.fortifiedPlate, ShardMetal.Runite.enchantedPlate)
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, *plates)
        val appearance = game.player.appearance
        fun isSentAgain() = appearance.rebuild.also { appearance.clearRebuildFlag() }
        isSentAgain()

        for (slot in plates.indices) {
            game.useOnWorn(slot, Wearpos.Torso)
            assertTrue(isSentAgain())
        }
        assertEquals(
            "You fortify your rune_platebody (f). It now has 2 of 3 plates: " +
                "+3 defence, +4 melee strength.",
            game.messages().last(),
        )

        game.random.nextDouble = { 1.0 }
        game.attack()
        assertFalse(isSentAgain())

        game.random.nextDouble = { 0.0 }
        for (left in listOf(1, 0)) {
            game.attack()
            assertEquals(left, game.plates(Wearpos.Torso).size)
            assertTrue(isSentAgain())
        }
    }

    @Test
    fun `a few pieces fly off for each plate, and one to every side for the last one`() {
        val plates = arrayOf(ShardMetal.Iron.fortifiedPlate, ShardMetal.Runite.enchantedPlate)
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, *plates)
        plates.indices.forEach { game.useOnWorn(it, Wearpos.Torso) }

        game.attack()
        assertEquals(PlateBurst.FEW, game.flyingPieces())
        assertEquals(listOf(SmithingSynths.shatter.id), game.plateSounds())

        game.attack()
        assertEquals(PlateBurst.FEW + 8, game.flyingPieces())
        val sounds = listOf(SmithingSynths.burst.id, SmithingSynths.blast.id)
        assertEquals(sounds, game.plateSounds().takeLast(2))
        assertEquals(
            "The last plate on your rune_platebody bursts into shrapnel!",
            game.messages().last(),
        )

        val centre = CoordGrid(3200, 3200, 1)
        val pieces = PlateBurst.pieces(centre, PlateBurst.ALL)
        assertEquals(8, pieces.map { it.endCoord }.toSet().size)
        assertTrue(pieces.all { it.startCoord == centre && it.endCoord.level == 1 })
        assertTrue(pieces.all { it.endCoord.chebyshevDistance(centre) == 1 })
    }

    @Test
    fun `blighted plates only work in the Wilderness`() {
        val plates = arrayOf(ShardMetal.Runite.blightedPlate, ShardMetal.Iron.fortifiedPlate)
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, *plates)
        fun defence() = game.get(WornBonuses::class.java).calculate(game.player).defStab
        game.moveTo(EDGEVILLE)

        game.useOnWorn(slot = 0, Wearpos.Torso)
        assertEquals("+2.5" to GREY, game.shownNumbers().last())
        assertEquals(0, defence())
        assertEquals(
            "The blighted plate does nothing until you enter the Wilderness.",
            game.messages().last(),
        )
        game.random.nextDouble = { 0.0 }
        game.attack()
        assertEquals(1, game.plates(Wearpos.Torso).size)

        game.useOnWorn(slot = 1, Wearpos.Torso)
        assertEquals("+0.5" to GREEN, game.shownNumbers().last())
        assertEquals(1, defence())

        game.moveTo(WILDERNESS)
        assertEquals("+3" to GREEN, game.shownNumbers().last())
        assertEquals(3, defence())
        assertEquals(
            "You enter the Wilderness, and your blighted plates start to work.",
            game.messages().last(),
        )

        val messages = game.messages().size
        game.moveTo(WILDERNESS.translate(0, 5))
        assertEquals(messages, game.messages().size)

        game.moveTo(EDGEVILLE)
        assertEquals("+0.5" to GREEN, game.shownNumbers().last())
        assertEquals(
            "You leave the Wilderness, and your blighted plates stop working.",
            game.messages().last(),
        )
        game.attack()
        assertEquals(listOf(Fortification.BlightedRunite), game.plates(Wearpos.Torso))
        assertEquals("+2.5" to GREY, game.shownNumbers().last())

        game.moveTo(WILDERNESS)
        game.attack()
        assertEquals(emptyList<Fortification>(), game.plates(Wearpos.Torso))
    }

    @Test
    fun `crossing the border says nothing without blighted plates`() {
        val game = game(Wearpos.Torso to TestGame.PLATEBODY, ShardMetal.Iron.fortifiedPlate)
        game.useOnWorn(slot = 0, Wearpos.Torso)
        game.client.sent.clear()
        game.moveTo(WILDERNESS)
        game.moveTo(EDGEVILLE)
        assertEquals(emptyList<String>(), game.messages())
        assertEquals(emptyList<Pair<String, Int>>(), game.shownNumbers())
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

    private fun fortified(): InvObj =
        FortifiedArmor.withFortifications(
            InvObj(TestGame.PLATEBODY, 1),
            listOf(Fortification.EnchantedRunite),
        )

    private fun TestGame.wearFortified(wearpos: Wearpos) {
        player.worn[wearpos.slot] = fortified()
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

    private fun TestGame.plateSounds(): List<Int> =
        client.sent.filterIsInstance<SynthSound>().map { it.id }.filter { it in PLATE_SOUNDS }

    private companion object {
        private val PLATE_SOUNDS =
            listOf(SmithingSynths.shatter.id, SmithingSynths.burst.id, SmithingSynths.blast.id)

        private const val GREEN = 0x00ff00
        private const val CYAN = 0x00ffff
        private const val GREY = 0x9f9f9f

        private val EDGEVILLE = CoordGrid(3087, 3500, 0)
        private val WILDERNESS = CoordGrid(3087, 3530, 0)
    }
}
