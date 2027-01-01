package org.rsmod.game.type.obj

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.rsmod.game.type.obj.FortifiedOrbit.Pace
import org.rsmod.game.type.util.ParamMap

class FortifiedOrbitTest {
    @Test
    fun `every look has an id of its own for each tick of the loop`() {
        val ids =
            FortifiedOrbit.wearpos.flatMap { wearpos ->
                plates.flatMap { plates ->
                    (0 until FortifiedOrbit.COLOURS).flatMap { colour ->
                        Pace.entries.flatMap { pace ->
                            ticks.map { FortifiedOrbit.spotanim(wearpos, plates, colour, pace, it) }
                        }
                    }
                }
            }
        assertEquals(FortifiedOrbit.spotanims.toList(), ids)
        val seqs =
            FortifiedOrbit.wearpos.flatMap { pos ->
                Pace.entries.flatMap { pace -> ticks.map { FortifiedOrbit.seq(pos, pace, it) } }
            }
        assertEquals(FortifiedOrbit.seqs.toList(), seqs)
        val models =
            FortifiedOrbit.wearpos.flatMap { pos -> plates.map { FortifiedOrbit.model(pos, it) } }
        assertEquals(FortifiedOrbit.models.toList(), models)
        val groups =
            FortifiedOrbit.wearpos.flatMap { pos ->
                Pace.entries.map { FortifiedOrbit.frameGroup(pos, it) }
            }
        assertEquals(FortifiedOrbit.frameGroups.toList(), groups)
    }

    @Test
    fun `all ids fit into the two bytes that the client has for them`() {
        val ranges =
            listOf(
                FortifiedOrbit.models,
                FortifiedOrbit.frameGroups,
                FortifiedOrbit.seqs,
                FortifiedOrbit.spotanims,
            )
        assertTrue(ranges.all { it.last < FortifiedOrbit.NO_SPOTANIM })
        assertTrue(FortifiedOrbit.models.last <= 65_100)
    }

    @Test
    fun `every piece of armor has a slot of its own, which nothing else uses`() {
        val slots = FortifiedOrbit.wearpos.map(FortifiedOrbit::slot)
        assertEquals(slots.size, slots.toSet().size)
        assertTrue(slots.all { it in 1..255 })
    }

    @Test
    fun `only solid plates on magic armor orbit the player`() {
        val magic = type(MAGIC_ATTACK to 20, MAGIC_DEFENCE to 20)
        for (plate in 1..15) {
            val vars = plate shl FortifiedObjs.plateBits.first().first
            val look = checkNotNull(FortifiedOrbit.of(magic, vars))
            assertEquals(plate - 1, FortifiedOrbit.colour(look))
            assertEquals(1, look.plates)
            val woven = 1 shl FortifiedObjs.wovenBits.first().first
            assertNull(FortifiedOrbit.of(magic, vars or woven))
            assertNull(FortifiedOrbit.of(type(MAGIC_DEFENCE to 20), vars))
            assertNull(FortifiedOrbit.of(type(RANGED_ATTACK to 20, MAGIC_ATTACK to 5), vars))
        }
        assertNull(FortifiedOrbit.of(magic, vars = 0))
    }

    @Test
    fun `running goes through the same loop in half of the time`() {
        for (pace in Pace.entries) {
            val ticks = generateSequence(0) { FortifiedOrbit.nextPhase(pace, it) }
            val loop = ticks.drop(1).takeWhile { it != 0 }.count() + 1
            assertEquals(if (pace.speed == 2) 10 else 20, loop)
            assertEquals(loop, FortifiedOrbit.resendDelay(pace))
        }
        assertEquals(Pace.Running, Pace.SpeedingUp.next)
        assertEquals(Pace.Running, Pace.Running.next)
        assertEquals(Pace.Calm, Pace.SlowingDown.next)
        assertEquals(Pace.Calm, Pace.Calm.next)
        // The first frame of a tick is at the same point of the loop for all of them.
        assertEquals(
            listOf(210, 210, 105, 210),
            Pace.entries.map { FortifiedOrbit.firstFrame(it, 7) },
        )
        assertEquals(listOf(600, 600, 300, 600), Pace.entries.map(FortifiedOrbit::frames))
    }

    @Test
    fun `there are no ids for anything else`() {
        assertThrows<IllegalArgumentException> { FortifiedOrbit.model(Wearpos.Torso, 0) }
        assertThrows<IllegalArgumentException> { FortifiedOrbit.model(Wearpos.Torso, 4) }
        assertThrows<IllegalArgumentException> { FortifiedOrbit.model(Wearpos.Ring, 1) }
        assertThrows<IllegalArgumentException> { FortifiedOrbit.seq(Wearpos.Torso, Pace.Calm, 20) }
        assertThrows<IllegalArgumentException> {
            FortifiedOrbit.spotanim(Wearpos.Torso, 1, FortifiedOrbit.COLOURS, Pace.Calm, 0)
        }
    }

    private companion object {
        private const val MAGIC_ATTACK = 3
        private const val RANGED_ATTACK = 4
        private const val MAGIC_DEFENCE = 8

        private val plates = 1..FortifiedObjs.MAX_PLATES
        private val ticks = 0 until FortifiedOrbit.LOOP_TICKS

        private fun type(vararg bonuses: Pair<Int, Int>): UnpackedObjType =
            ObjTypeBuilder("test_obj").apply { paramMap = ParamMap(mapOf(*bonuses)) }.build(100)
    }
}
