package org.rsmod.api.type.updater.orbit

import org.openrs2.cache.Cache
import org.rsmod.api.cache.types.anim.AnimEncoder
import org.rsmod.api.cache.types.model.ModelByteDefinition
import org.rsmod.api.cache.types.model.ModelByteEncoder
import org.rsmod.api.cache.types.seq.SeqTypeEncoder
import org.rsmod.api.cache.types.spot.SpotanimTypeEncoder
import org.rsmod.game.type.obj.FortifiedLook
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedOrbit.Pace
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.seq.SeqTypeBuilder
import org.rsmod.game.type.seq.UnpackedSeqType
import org.rsmod.game.type.spot.SpotanimTypeBuilder
import org.rsmod.game.type.spot.UnpackedSpotanimType
import org.rsmod.game.type.util.CompactableIntArray

/**
 * Packs the plates that orbit a player who wears fortified magic armor, see [FortifiedOrbit]. All
 * of it is made by the code in this package. It only has to be in the cache of the client, because
 * the server never looks at more than the ids.
 */
public object FortifiedOrbitPacker {
    private val plates = 1..FortifiedObjs.MAX_PLATES
    private val ticks = 0 until FortifiedOrbit.LOOP_TICKS

    public fun encodeAll(js5Cache: Cache) {
        ModelByteEncoder.encodeAll(js5Cache, createModels())
        AnimEncoder.encodeBase(js5Cache, FortifiedOrbit.BASE, OrbitMotion.base)
        for ((wearpos, ring) in OrbitRing.all) {
            for (pace in Pace.entries) {
                val group = FortifiedOrbit.frameGroup(wearpos, pace)
                AnimEncoder.encodeFrames(js5Cache, group, OrbitMotion.frames(ring, pace))
            }
        }
        SeqTypeEncoder.encodeAll(js5Cache, createSeqs())
        SpotanimTypeEncoder.encodeAll(js5Cache, createSpotanims())
    }

    internal fun createModels(): List<ModelByteDefinition> =
        OrbitRing.all.flatMap { (wearpos, ring) ->
            plates.map { count ->
                val model = OrbitPlates.create(ring, count).mesh.encode()
                ModelByteDefinition(FortifiedOrbit.model(wearpos, count), model)
            }
        }

    internal fun createSeqs(): List<UnpackedSeqType> =
        FortifiedOrbit.wearpos.flatMap { wearpos ->
            Pace.entries.flatMap { pace -> ticks.map { tick -> createSeq(wearpos, pace, tick) } }
        }

    private fun createSeq(wearpos: Wearpos, pace: Pace, tick: Int): UnpackedSeqType {
        val frames = framesFrom(pace, tick)
        val id = FortifiedOrbit.seq(wearpos, pace, tick)
        return SeqTypeBuilder("fortified_orbit_$id")
            .apply {
                delay = ShortArray(frames.size) { 1 }
                // See `SeqTypeEncoder` for why these two are the other way around.
                frameGroup = ShortArray(frames.size) { frames[it].second.toShort() }
                frameIndex =
                    ShortArray(frames.size) {
                        FortifiedOrbit.frameGroup(wearpos, frames[it].first).toShort()
                    }
            }
            .build(id)
    }

    /** Everything that is shown from a [tick] of the loop until long after the next message. */
    private fun framesFrom(pace: Pace, tick: Int): List<Pair<Pace, Int>> {
        val lastTick = FortifiedOrbit.resendDelay(pace) + FortifiedOrbit.SPARE_TICKS
        val frames = mutableListOf<Pair<Pace, Int>>()
        var current = pace
        var phase = tick
        repeat(lastTick) {
            val first = FortifiedOrbit.firstFrame(current, phase)
            val count = FortifiedOrbit.frames(current)
            repeat(FortifiedOrbit.TICK_FRAMES) { frames += current to (first + it) % count }
            phase = FortifiedOrbit.nextPhase(current, phase)
            current = current.next
        }
        return frames
    }

    internal fun createSpotanims(): List<UnpackedSpotanimType> =
        FortifiedOrbit.wearpos.flatMap { wearpos ->
            plates.flatMap { count ->
                looks(count).flatMap { look ->
                    Pace.entries.flatMap { pace ->
                        ticks.map { createSpotanim(wearpos, look, pace, it) }
                    }
                }
            }
        }

    private fun createSpotanim(
        wearpos: Wearpos,
        look: FortifiedLook,
        pace: Pace,
        tick: Int,
    ): UnpackedSpotanimType {
        val colour = FortifiedOrbit.colour(look)
        val id = FortifiedOrbit.spotanim(wearpos, look.plates, colour, pace, tick)
        return SpotanimTypeBuilder("fortified_orbit_$id")
            .apply {
                model = FortifiedOrbit.model(wearpos, look.plates)
                anim = FortifiedOrbit.seq(wearpos, pace, tick)
                resizeH = OrbitMesh.RESIZE
                resizeV = OrbitMesh.RESIZE
                recolS = CompactableIntArray(OrbitPlates.METAL, OrbitPlates.STUDS)
                recolD = CompactableIntArray(OrbitColours.metal(look), OrbitColours.studs(look))
            }
            .build(id)
    }

    /** All looks that solid plates can have. */
    private fun looks(plates: Int): List<FortifiedLook> =
        listOf(false to false, true to false, false to true).flatMap { (enchanted, blighted) ->
            List(FortifiedLook.METALS) { metal ->
                FortifiedLook(plates, metal, enchanted, blighted, isWoven = false)
            }
        }
}
