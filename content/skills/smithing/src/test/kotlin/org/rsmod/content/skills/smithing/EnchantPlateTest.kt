@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.UncheckedType

/** Casts the enchant spells on plates with the same message that the client sends for it. */
class EnchantPlateTest {
    @Test
    fun `each spell enchants the plate of its metal and uses up the runes and studs`() {
        for (metal in ShardMetal.entries) {
            val game = game(metal, magicLevel = 99)
            game.castOnInv(metal.gem, slot = PLATE)
            assertEquals(InvObj(metal.enchantedPlate), game.player.inv[PLATE]) { "$metal" }
            assertNull(game.player.inv[STUDS])
            val runes = (FIRST_RUNE until 28).mapNotNull { game.player.inv[it] }
            assertEquals(emptyList<InvObj>(), runes)
            assertEquals("You set the studs in the plate and enchant it.", game.messages().last())

            val xp = TestGame.enchantSpells.getValue(metal.gem.enchantSpell.id).castXp
            assertEquals((xp * 10).toInt(), game.player.statMap.getFineXP(stats.magic))
        }
    }

    @Test
    fun `a rune or a stud too few changes nothing`() {
        for (metal in ShardMetal.entries) {
            for (slot in listOf(STUDS, FIRST_RUNE)) {
                val game = game(metal, magicLevel = 99)
                val inv = game.player.inv
                val had = checkNotNull(inv[slot])
                inv[slot] = if (had.count > 1) had.copy(count = had.count - 1) else null
                val before = inv.toList()
                game.castOnInv(metal.gem, slot = PLATE)
                assertEquals(before, inv.toList()) { "$metal, slot $slot" }
                assertEquals(0, game.player.statMap.getFineXP(stats.magic))
                assertTrue(game.messages().isNotEmpty())
            }
        }
    }

    @Test
    fun `the magic level of the normal spell is needed`() {
        for (metal in ShardMetal.entries) {
            val level = TestGame.enchantSpells.getValue(metal.gem.enchantSpell.id).levelReq
            val tooLow = game(metal, magicLevel = level - 1)
            tooLow.castOnInv(metal.gem, slot = PLATE)
            assertEquals(InvObj(metal.fortifiedPlate), tooLow.player.inv[PLATE])

            val enough = game(metal, magicLevel = level)
            enough.castOnInv(metal.gem, slot = PLATE)
            assertEquals(InvObj(metal.enchantedPlate), enough.player.inv[PLATE])
        }
    }

    @Test
    fun `the wrong spell names the right one`() {
        val game = game(ShardMetal.Runite, magicLevel = 99)
        game.castOnInv(StudGem.Sapphire, slot = PLATE)
        assertEquals(InvObj(ShardMetal.Runite.fortifiedPlate), game.player.inv[PLATE])
        assertEquals("You need to cast Lvl-5 Enchant on a runite plate.", game.messages().last())
    }

    @Test
    fun `a staff still replaces its runes`() {
        val game = game(ShardMetal.Mithril, magicLevel = 99)
        val inv = game.player.inv
        val fireRunes = inv.indices.first { inv[it]?.id == objs.fire_rune.id }
        inv[fireRunes] = null
        game.player.worn[Wearpos.RightHand.slot] = InvObj(TestGame.STAFF_OF_FIRE, 1)
        game.castOnInv(StudGem.Ruby, slot = PLATE)
        assertEquals(InvObj(ShardMetal.Mithril.enchantedPlate), inv[PLATE])
    }

    /** A player with exactly enough of everything to enchant one plate of [metal]. */
    private fun game(metal: ShardMetal, magicLevel: Int): TestGame {
        val game = TestGame()
        val player = game.player
        player.statMap.setBaseLevel(stats.magic, magicLevel.toByte())
        player.statMap.setCurrentLevel(stats.magic, magicLevel.toByte())
        player.inv[PLATE] = InvObj(metal.fortifiedPlate)
        player.inv[STUDS] = InvObj(metal.gem.studs, 4)
        runes.getValue(metal).forEachIndexed { index, (rune, count) ->
            player.inv[FIRST_RUNE + index] = InvObj(rune, count)
        }
        game.client.sent.clear()
        return game
    }

    private companion object {
        private const val PLATE = 5
        private const val STUDS = 8
        private const val FIRST_RUNE = 20

        private val runes: Map<ShardMetal, List<Pair<ObjType, Int>>> =
            mapOf(
                ShardMetal.Iron to listOf(objs.water_rune to 2, TestObjs.cosmic_rune to 2),
                ShardMetal.Steel to listOf(objs.air_rune to 4, TestObjs.cosmic_rune to 2),
                ShardMetal.Mithril to listOf(objs.fire_rune to 6, TestObjs.cosmic_rune to 2),
                ShardMetal.Adamantite to listOf(objs.earth_rune to 12, TestObjs.cosmic_rune to 2),
                ShardMetal.Runite to
                    listOf(objs.earth_rune to 18, objs.water_rune to 18, TestObjs.cosmic_rune to 2),
            )
    }
}
