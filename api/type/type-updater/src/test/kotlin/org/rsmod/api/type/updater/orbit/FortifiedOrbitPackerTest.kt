package org.rsmod.api.type.updater.orbit

import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.openrs2.cache.Cache
import org.openrs2.cache.DiskStore
import org.openrs2.cache.Store
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.anim.AnimBase
import org.rsmod.api.cache.types.anim.AnimFrame
import org.rsmod.api.cache.types.seq.SeqTypeDecoder
import org.rsmod.api.cache.types.spot.SpotanimTypeDecoder
import org.rsmod.game.type.obj.FortifiedLook
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedOrbit.Pace

/** Packs everything into an empty cache and reads it back with the ids that the server sends. */
class FortifiedOrbitPackerTest {
    @Test
    fun `every spotanim leads to a model and to frames that are in the cache`(
        @TempDir directory: Path
    ) {
        DiskStore.create(directory).use { it.create(Store.ARCHIVESET) }
        // The server does this again on every start that has something new to pack.
        repeat(2) { Cache.open(directory).use(FortifiedOrbitPacker::encodeAll) }

        Cache.open(directory).use { cache ->
            val spotanims = SpotanimTypeDecoder.decodeAll(cache)
            val seqs = SeqTypeDecoder.decodeAll(cache)
            assertEquals(FortifiedOrbit.spotanims.toSet(), spotanims.keys)
            assertEquals(FortifiedOrbit.seqs.toSet(), seqs.keys)
            val base = AnimBase.decode(cache.read(Js5Archives.BASES, FortifiedOrbit.BASE, 0))
            assertEquals(OrbitMotion.base, base)

            for ((wearpos, ring) in OrbitRing.all) {
                for (pace in Pace.entries) {
                    val group = FortifiedOrbit.frameGroup(wearpos, pace)
                    val files =
                        cache.list(Js5Archives.ANIMS, group).asSequence().map { it.id }.toList()
                    assertEquals((0 until FortifiedOrbit.frames(pace)).toList(), files)
                    val frames =
                        files.map { AnimFrame.decode(cache.read(Js5Archives.ANIMS, group, it)) }
                    assertEquals(OrbitMotion.frames(ring, pace), frames)
                }

                for (plates in 1..FortifiedObjs.MAX_PLATES) {
                    val id = FortifiedOrbit.model(wearpos, plates)
                    val model = ClientModel.decode(cache.read(Js5Archives.MODELS, id, 0))
                    assertEquals(setOf(OrbitPlates.METAL, OrbitPlates.STUDS), model.colours.toSet())
                    for (colour in 0 until FortifiedOrbit.COLOURS) {
                        for (pace in Pace.entries) {
                            for (tick in 0 until FortifiedOrbit.LOOP_TICKS) {
                                val spotanim =
                                    FortifiedOrbit.spotanim(wearpos, plates, colour, pace, tick)
                                val type = spotanims.getValue(spotanim)
                                assertEquals(id, type.model)
                                assertEquals(FortifiedOrbit.seq(wearpos, pace, tick), type.anim)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `a seq shows what the server expects on every tick until long after the next one`() {
        val seqs = FortifiedOrbitPacker.createSeqs().associateBy { it.id }
        assertEquals(FortifiedOrbit.seqs.toList(), seqs.keys.toList())
        for (wearpos in FortifiedOrbit.wearpos) {
            for (first in Pace.entries) {
                for (tick in 0 until FortifiedOrbit.LOOP_TICKS) {
                    val type = seqs.getValue(FortifiedOrbit.seq(wearpos, first, tick))
                    // A tick is 600 milliseconds, and the client shows a frame for 20 of them.
                    val ticks = (if (first.speed == 2) 10 else 20) + 5
                    assertEquals(ticks * 30, type.delay.size)
                    assertTrue(type.delay.all { it.toInt() == 1 })
                    var pace = first
                    var phase = tick
                    for (start in type.delay.indices step 30) {
                        val group = FortifiedOrbit.frameGroup(wearpos, pace).toShort()
                        val frame = FortifiedOrbit.firstFrame(pace, phase)
                        for (i in 0 until 30) {
                            assertEquals(group, type.frameIndex[start + i])
                            val expected = (frame + i) % FortifiedOrbit.frames(pace)
                            assertEquals(expected, type.frameGroup[start + i].toInt())
                        }
                        phase = (phase + pace.speed) % 20
                        pace = if (pace.speed == 2) Pace.Running else Pace.Calm
                    }
                }
            }
        }
    }

    @Test
    fun `every look has colours of its own`() {
        val types = FortifiedOrbitPacker.createSpotanims()
        assertEquals(FortifiedOrbit.spotanims.toList(), types.map { it.id })
        for (looks in types.groupBy { it.model to it.anim }.values) {
            assertEquals(FortifiedOrbit.COLOURS, looks.map { it.recolD.toList() }.toSet().size)
        }
    }

    @Test
    fun `blighted metal is darker and enchanted metal has the colour of its gem`() {
        for (metal in 0 until FortifiedLook.METALS) {
            val normal = FortifiedLook(1, metal, isEnchanted = false, isBlighted = false, false)
            val enchanted = normal.copy(isEnchanted = true)
            val blighted = normal.copy(isBlighted = true)
            val colour = OrbitColours.metal(normal)
            assertEquals(colour, OrbitColours.metal(enchanted))
            assertTrue(OrbitColours.studs(enchanted) != OrbitColours.studs(normal))
            assertEquals(colour shr 7, OrbitColours.metal(blighted) shr 7)
            val lightness = (colour and 127) * 0.34
            assertEquals(lightness, (OrbitColours.metal(blighted) and 127).toDouble(), 1.0)
        }
    }
}
