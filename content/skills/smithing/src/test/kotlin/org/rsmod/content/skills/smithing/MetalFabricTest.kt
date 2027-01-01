@file:OptIn(UncheckedType::class)

package org.rsmod.content.skills.smithing

import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.objs
import org.rsmod.api.config.refs.stats
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.player.bonus.WornBonuses
import org.rsmod.api.player.hit.processor.StandardPlayerHitProcessor
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.hit.Hit
import org.rsmod.game.hit.HitType
import org.rsmod.game.hit.Hitmark
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.UncheckedType
import org.rsmod.map.CoordGrid

/** Makes metal fabric, enchants it and wears it, with the messages that the client sends. */
class MetalFabricTest {
    private val runite = ShardMetal.Runite
    private val black = Reinforcement.fabric(runite, FabricMaterial.Black)
    private val mystic = Reinforcement.fabric(runite, FabricMaterial.Mystic)

    @Test
    fun `shards on leather open the menu, either way round, and the needle stays`() {
        for (isReversed in listOf(false, true)) {
            val game = sewing(runite to 30, FabricMaterial.Black to 9, thread = 5)
            val slots = game.slot(runite.shards) to game.slot(FabricMaterial.Black.obj)
            game.useOnHeld(
                slot = if (isReversed) slots.second else slots.first,
                target = if (isReversed) slots.first else slots.second,
            )
            val menu = game.menu()
            assertEquals(22, menu[0])
            assertEquals(3, menu[2])
            assertEquals(listOf(black.normal.id, black.blighted.id, -1), menu.subList(3, 6))

            game.pickInMenu(option = 'a', count = 2)
            game.cycle(2 * ShardRecipe.CYCLES_PER_FABRIC)
            val expected =
                mapOf(
                    shard_objs.needle to 1,
                    shard_objs.thread to 3,
                    runite.shards to 10,
                    FabricMaterial.Black.obj to 3,
                    black.normal to 2,
                )
            assertEquals(expected.mapKeys { it.key.id }, game.held())
            assertEquals("You sew 10 shards onto the black dragon leather.", game.messages().last())
        }
    }

    @Test
    fun `half the shards make blighted fabric`() {
        val game = sewing(runite to 5, FabricMaterial.Mystic to 2, thread = 1)
        game.useOnHeld(game.slot(runite.shards), game.slot(shard_objs.mystic_fabric))
        assertEquals(listOf(mystic.blighted.id, -1), game.menu().subList(3, 5))
        game.pickInMenu(option = 'a', count = 1)
        game.cycle(ShardRecipe.CYCLES_PER_FABRIC)
        assertEquals(mapOf(shard_objs.needle.id to 1, mystic.blighted.id to 1), game.held())
        assertEquals(
            "You sew 5 shards onto the mystic fabric. They only stay stable in the Wilderness.",
            game.messages().last(),
        )
    }

    @Test
    fun `the needle shows every metal or material that is held, and never more than ten`() {
        val onLeather = TestGame()
        onLeather.player.inv[0] = InvObj(shard_objs.needle)
        onLeather.player.inv[1] = InvObj(shard_objs.thread, 5)
        ShardMetal.entries.forEachIndexed { index, metal ->
            onLeather.player.inv[2 + index] = InvObj(metal.shards, 10)
        }
        repeat(3) { onLeather.player.inv[7 + it] = InvObj(FabricMaterial.Red.obj) }
        onLeather.useOnHeld(slot = 0, target = 7)
        val metals = ShardMetal.entries.map { Reinforcement.fabric(it, FabricMaterial.Red) }
        val shown = metals.flatMap { listOf(it.normal.id, it.blighted.id) }
        assertEquals(shown, onLeather.menu().subList(3, 13))

        val onShards = TestGame()
        val inv = onShards.player.inv
        inv[0] = InvObj(shard_objs.needle)
        inv[1] = InvObj(shard_objs.thread, 5)
        inv[2] = InvObj(runite.shards, 10)
        inv[3] = InvObj(shard_objs.mystic_fabric, 2)
        val leathers = FabricMaterial.entries - FabricMaterial.Mystic
        leathers
            .flatMap { List(3) { _ -> it.obj } }
            .forEachIndexed { i, it -> inv[4 + i] = InvObj(it) }
        onShards.useOnHeld(slot = 2, target = 0)
        val materials = FabricMaterial.entries.map { Reinforcement.fabric(runite, it) }
        val expected = materials.flatMap { listOf(it.normal.id, it.blighted.id) }
        assertEquals(expected, onShards.menu().subList(3, 13))
    }

    @Test
    fun `the player is told what is missing for fabric, and nothing is used up`() {
        val leather = FabricMaterial.Black
        val cases =
            listOf(
                (sewing(runite to 10, leather to 3, 1, hasNeedle = false) to true) to
                    "You need a needle to sew the shards on.",
                (sewing(runite to 10, leather to 3, thread = 0) to true) to
                    "You need thread to sew the shards on.",
                (sewing(runite to 10, leather to 2, thread = 1) to true) to
                    "You need 3 black dragon leather to sew the shards onto. You have 2.",
                (sewing(runite to 10, FabricMaterial.Mystic to 1, thread = 1) to true) to
                    "You need 2 mystic fabric to sew the shards onto. You have 1.",
                (sewing(runite to 4, leather to 3, thread = 1) to true) to
                    "You need 10 runite shards to make metal fabric, or 5 for blighted fabric. " +
                        "You have 4.",
                (sewing(runite to 10, leather to 2, thread = 1) to false) to
                    "You need 3 dragon leather of one colour, or 2 mystic fabric, to sew the " +
                        "shards onto.",
            )
        for ((case, message) in cases) {
            val (game, isOnMaterial) = case
            val before = game.held()
            val material = game.player.inv.indices.last { game.player.inv[it] != null }
            val first = if (isOnMaterial) game.slot(runite.shards) else game.slot(shard_objs.needle)
            game.useOnHeld(first, if (isOnMaterial) material else game.slot(runite.shards))
            assertEquals(message, game.messages().last())
            assertTrue(game.menus().isEmpty())
            assertEquals(before, game.held())
        }
    }

    @Test
    fun `sewing stops when the thread, leather or needle is gone`() {
        for (gone in listOf(shard_objs.thread, FabricMaterial.Black.obj, shard_objs.needle)) {
            val game = sewing(runite to 100, FabricMaterial.Black to 12, thread = 9)
            game.useOnHeld(game.slot(runite.shards), game.slot(FabricMaterial.Black.obj))
            game.pickInMenu(option = 'a', count = 4)
            game.cycle(ShardRecipe.CYCLES_PER_FABRIC)
            val inv = game.player.inv
            inv.indices.filter { inv[it]?.id == gone.id }.forEach { inv[it] = null }
            val left = game.held()
            game.cycle(40)
            assertEquals(left, game.held())
            assertEquals(1, game.held()[black.normal.id])
        }
    }

    @Test
    fun `fabric is enchanted with the studs and the spell of its metal`() {
        val game = TestGame()
        val inv = game.player.inv
        game.player.statMap.setBaseLevel(stats.magic, 99)
        game.player.statMap.setCurrentLevel(stats.magic, 99)
        inv[0] = InvObj(mystic.normal)
        inv[1] = InvObj(mystic.blighted)
        inv[2] = InvObj(StudGem.Dragonstone.studs, 3)
        inv[3] = InvObj(StudGem.Sapphire.studs, 4)
        val runes = listOf(objs.earth_rune to 18, objs.water_rune to 20, TestObjs.cosmic_rune to 4)
        runes.forEachIndexed { i, (rune, count) -> inv[4 + i] = InvObj(rune, count) }

        game.castOnInv(StudGem.Sapphire, slot = 0)
        assertEquals("You need to cast Lvl-5 Enchant on runite fabric.", game.messages().last())
        game.castOnInv(StudGem.Dragonstone, slot = 1)
        assertEquals("You can't enchant blighted fabric.", game.messages().last())
        game.castOnInv(StudGem.Dragonstone, slot = 0)
        assertEquals(
            "You need 4 dragonstone studs to enchant this fabric. You have 3.",
            game.messages().last(),
        )
        assertEquals(InvObj(mystic.normal), inv[0])

        inv[2] = InvObj(StudGem.Dragonstone.studs, 4)
        game.castOnInv(StudGem.Dragonstone, slot = 0)
        assertEquals("You set the studs in the fabric and enchant it.", game.messages().last())
        assertEquals(InvObj(mystic.enchanted), inv[0])
        assertEquals(InvObj(mystic.blighted), inv[1])
        assertNull(inv[2])
    }

    @Test
    fun `fabric and plates add up on one piece, and tear off with the newest first`() {
        val plate = runite.enchantedPlate
        val game = wearing(TestGame.BLACK_DHIDE, black.normal, black.enchanted, plate)
        val before = game.get(WornBonuses::class.java).calculate(game.player)
        val name = "Black d'hide body"
        game.useOnWorn(slot = 0, Wearpos.Torso)
        assertEquals(
            "You fortify your $name. It now has 1 of 3 layers of fabric: +2.5 defence.",
            game.messages().last(),
        )
        game.useOnWorn(slot = 1, Wearpos.Torso)
        game.useOnWorn(slot = 2, Wearpos.Torso)
        assertEquals(
            "You fortify your $name (f). It now has 3 of 3 plates and layers: " +
                "+7.5 defence, +8 melee strength.",
            game.messages().last(),
        )
        val kinds =
            listOf(
                Fortification.RuniteFabric,
                Fortification.EnchantedRuniteFabric,
                Fortification.EnchantedRunite,
            )
        assertEquals(kinds, game.plates())
        val after = game.get(WornBonuses::class.java).calculate(game.player)
        assertEquals(before.defStab + 8, after.defStab)
        assertEquals(8, after.meleeStr)

        game.player.inv[0] = InvObj(black.normal)
        game.useOnWorn(slot = 0, Wearpos.Torso)
        assertEquals(
            "Your $name (f) already has 3 plates and layers on it. It can't hold any more.",
            game.messages().last(),
        )

        val left = "layers of fabric left."
        val messages =
            listOf(
                "A plate on your $name (f) shatters! It has 2 of 3 $left",
                "A layer of fabric on your $name (f) tears off! It has 1 of 3 $left",
                "The last layer of fabric on your $name bursts into shrapnel!",
            )
        messages.forEachIndexed { index, message ->
            game.attack()
            assertEquals(kinds.dropLast(index + 1), game.plates())
            assertEquals(message, game.messages().last())
        }
        assertEquals(InvObj(TestGame.BLACK_DHIDE, 1), game.player.worn[Wearpos.Torso.slot])
    }

    @Test
    fun `fabric on the wrong armor is refused with the reason, and kept`() {
        val blue = Reinforcement.fabric(runite, FabricMaterial.Blue)
        val cases =
            listOf(
                (TestGame.BLACK_DHIDE to blue) to
                    "This fabric doesn't match your Black d'hide body. " +
                        "It needs metal fabric made of black dragon leather.",
                (TestGame.MYSTIC_TOP to blue) to
                    "This fabric doesn't match your Mystic robe top. " +
                        "It needs metal fabric made of mystic fabric.",
                (TestGame.OTHER_RANGED to mystic) to
                    "This fabric doesn't match your Armadyl chestplate. " +
                        "It needs metal fabric made of dragon leather.",
                (TestGame.PLATEBODY to blue) to
                    "Metal fabric only fits on ranged and magic armor. " +
                        "Your rune_platebody needs a solid plate.",
                (TestGame.CLOTHING to blue) to
                    "Your white_apron has no attack or defence bonuses, so you can't fortify it. " +
                        "That only works on real armor.",
            )
        for ((case, message) in cases) {
            val (armor, fabric) = case
            val game = wearing(armor, fabric.normal)
            game.useOnWorn(slot = 0, Wearpos.Torso)
            assertEquals(message, game.messages().last())
            assertEquals(InvObj(fabric.normal), game.player.inv[0])
            assertEquals(InvObj(armor, 1), game.player.worn[Wearpos.Torso.slot])
        }

        val plate = wearing(TestGame.CLOTHING, runite.fortifiedPlate)
        plate.useOnWorn(slot = 0, Wearpos.Torso)
        assertTrue("no attack or defence bonuses" in plate.messages().last())
        assertEquals(InvObj(runite.fortifiedPlate), plate.player.inv[0])
    }

    @Test
    fun `fabric comes off in the colour that it was put on with`() {
        for (material in FabricMaterial.entries) {
            val made = Reinforcement.fabric(runite, material)
            val armor =
                if (material == FabricMaterial.Mystic) TestGame.MYSTIC_TOP
                else TestGame.OTHER_RANGED
            val game = wearing(armor, made.normal, made.enchanted, runite.fortifiedPlate)
            (0..2).forEach { game.useOnWorn(it, Wearpos.Torso) }
            assertEquals(3, game.plates().size) { "$material: ${game.messages()}" }
            repeat(3) { game.takeOffWorn(Wearpos.Torso) }
            // The option says "fabric" while there is any, as that is what was put on first.
            val expected = listOf(made.enchanted, made.normal, runite.fortifiedPlate)
            assertEquals(expected.map { it.id }, (0..2).map { game.player.inv[it]?.id })
            // Nothing is left on the armor, so it is the same as one that never had any fabric.
            assertEquals(InvObj(armor, 1), game.player.worn[Wearpos.Torso.slot])
        }
    }

    @Test
    fun `all fabric on one piece has the same colour, until it is all gone`() {
        val green = Reinforcement.fabric(runite, FabricMaterial.Green).normal
        val plate = runite.fortifiedPlate
        val game = wearing(TestGame.OTHER_RANGED, plate, black.normal, green)
        (0..2).forEach { game.useOnWorn(it, Wearpos.Torso) }
        assertEquals(2, game.plates().size)
        assertEquals(green.id, game.player.inv[2]?.id)
        assertEquals(
            "The fabric on your Armadyl chestplate (f) is made of black dragon leather. " +
                "All fabric on one piece of armor has to be the same.",
            game.messages().last(),
        )

        // The plate was put on first, so the option says "plate" and that is what comes off.
        game.takeOffWorn(Wearpos.Torso)
        assertEquals(plate.id, game.player.inv[0]?.id)
        assertEquals(listOf(Fortification.RuniteFabric), game.plates())
        game.takeOffWorn(Wearpos.Torso)
        assertEquals(black.normal.id, game.player.inv[1]?.id)
        game.useOnWorn(slot = 2, Wearpos.Torso)
        assertEquals(listOf(Fortification.RuniteFabric), game.plates())
        game.takeOffWorn(Wearpos.Torso)
        assertEquals(3, game.player.inv.filterNotNull().size)
        assertTrue(game.player.inv.filterNotNull().any { it.id == green.id })
    }

    @Test
    fun `blighted fabric says that it only works in the Wilderness`() {
        val game = wearing(TestGame.MYSTIC_TOP, mystic.blighted)
        game.useOnWorn(slot = 0, Wearpos.Torso)
        assertEquals(
            "The blighted fabric does nothing until you enter the Wilderness.",
            game.messages().last(),
        )
        game.attack()
        assertEquals(listOf(Fortification.BlightedRuniteFabric), game.plates())

        game.moveTo(CoordGrid(3087, 3530, 0))
        assertEquals(
            "You enter the Wilderness, and your blighted layers of fabric start to work.",
            game.messages().last(),
        )
        game.attack()
        assertEquals(emptyList<Fortification>(), game.plates())
    }

    @Test
    fun `cutting up a mystic piece asks first, and can be declined`() {
        for ((answer, fabric) in listOf(false to 0, true to 12)) {
            val game = TestGame()
            val top = MysticPiece.RobeTop.objs.first()
            game.player.inv[0] = InvObj(objs.shears)
            game.player.inv[1] = InvObj(top)
            game.useOnHeld(slot = 0, target = 1)
            val question = game.client.sent.filterIsInstance<RunClientScript>().last().values
            assertEquals("You get 12 mystic fabric. This can't be undone.", question.last())
            assertEquals(InvObj(top), game.player.inv[1])

            game.answerDestroy(yes = answer)
            game.cycle()
            assertEquals(fabric, game.held()[shard_objs.mystic_fabric.id] ?: 0)
            assertEquals(if (answer) null else 1, game.held()[top.id])
            assertEquals(1, game.held()[objs.shears.id])
        }
    }

    @Test
    fun `the plates on a mystic piece are named in the question`() {
        val game = TestGame()
        val plates = listOf(Fortification.IronFabric)
        val top = InvObj(TestGame.MYSTIC_TOP, 1)
        game.player.inv[0] = FortifiedArmor.withFortifications(top, plates)
        game.player.inv[1] = InvObj(objs.shears)
        game.useOnHeld(slot = 0, target = 1)
        val question = game.client.sent.filterIsInstance<RunClientScript>().last().values
        assertEquals(
            "You get 12 mystic fabric. You lose the layers of fabric on it. This can't be undone.",
            question.last(),
        )
        game.answerDestroy(yes = true)
        game.cycle()
        assertEquals(
            "You cut up your Mystic robe top (f) and get 12 mystic fabric.",
            game.messages().last(),
        )
    }

    @Test
    fun `nothing is cut if the piece or the shears are gone by the time of the answer`() {
        val robe = MysticPiece.RobeBottom.objs.last()
        for (gone in 0..1) {
            val game = TestGame()
            game.player.inv[0] = InvObj(objs.shears)
            game.player.inv[1] = InvObj(robe)
            game.useOnHeld(slot = 0, target = 1)
            game.player.inv[gone] = null
            game.answerDestroy(yes = true)
            game.cycle()
            assertEquals(1, game.held().size)
            assertNull(game.held()[shard_objs.mystic_fabric.id])
        }
    }

    /** A player with shards, a material, thread and a needle. The material is in the last slots. */
    private fun sewing(
        shards: Pair<ShardMetal, Int>,
        material: Pair<FabricMaterial, Int>,
        thread: Int,
        hasNeedle: Boolean = true,
    ): TestGame {
        val game = TestGame()
        val inv = game.player.inv
        if (hasNeedle) {
            inv[0] = InvObj(shard_objs.needle)
        }
        if (thread > 0) {
            inv[1] = InvObj(shard_objs.thread, thread)
        }
        inv[2] = InvObj(shards.first.shards, shards.second)
        val (kind, count) = material
        if (kind == FabricMaterial.Mystic) {
            inv[3] = InvObj(kind.obj, count)
        } else {
            repeat(count) { inv[3 + it] = InvObj(kind.obj) }
        }
        return game
    }

    private fun wearing(armor: Int, vararg inv: ObjType): TestGame {
        val game = TestGame()
        game.player.worn[Wearpos.Torso.slot] = InvObj(armor, 1)
        inv.forEachIndexed { slot, type -> game.player.inv[slot] = InvObj(type) }
        game.client.sent.clear()
        return game
    }

    private fun TestGame.slot(type: ObjType): Int =
        player.inv.indices.first { player.inv[it]?.id == type.id }

    private fun TestGame.held(): Map<Int, Int> =
        player.inv
            .filterNotNull()
            .groupBy { it.id }
            .mapValues { (_, objs) -> objs.sumOf { it.count } }

    private fun TestGame.plates(): List<Fortification> =
        FortifiedArmor.fortifications(player.worn[Wearpos.Torso.slot], Wearpos.Torso)

    private fun TestGame.attack() {
        val hitmark = Hitmark.fromNpcSource(self = 1, source = 1, null, 3, delay = 0, slotId = 1)
        val hit = Hit(HitType.Ranged, hitmark, sourceUid = 1, righthandObj = null, null)
        access { with(StandardPlayerHitProcessor) { process(hit) } }
    }

    private fun TestGame.menus(): List<List<Any>> =
        client.sent
            .filterIsInstance<RunClientScript>()
            .filter { it.id == SKILL_MULTI_SETUP }
            .map { it.values }

    private fun TestGame.menu(): List<Any> = menus().last()

    private companion object {
        private const val SKILL_MULTI_SETUP = 2046
    }
}
