package org.rsmod.content.skills.smithing.scripts

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import org.openrs2.cache.Cache
import org.rsmod.annotations.Js5Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.Js5Configs
import org.rsmod.api.game.process.GameLifecycle
import org.rsmod.api.registry.player.PlayerRegistry
import org.rsmod.api.script.onEvent
import org.rsmod.api.script.onPlayerLogin
import org.rsmod.game.MapClock
import org.rsmod.game.entity.Player
import org.rsmod.game.entity.player.SessionStateEvent
import org.rsmod.game.entity.util.PathingEntityCommon
import org.rsmod.game.type.obj.FortifiedLook
import org.rsmod.game.type.obj.FortifiedOrbit
import org.rsmod.game.type.obj.FortifiedOrbit.Pace
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.map.CoordGrid
import org.rsmod.map.zone.ZoneKey
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Keeps the plates in the air around players who wear fortified magic armor, see [FortifiedOrbit].
 *
 * The client shows a spot animation once, and only if it was there when the message was sent. So
 * the plates are sent again after every loop, and also when somebody else comes into view. They
 * start at the point of the loop that they have got to by then, so they never jump.
 *
 * Players are only looked at while they wear such armor.
 */
class OrbitingPlatesScript
@Inject
constructor(
    @Js5Cache private val cache: Cache,
    private val mapClock: MapClock,
    private val objTypes: ObjTypeList,
    private val players: PlayerRegistry,
) : PluginScript() {
    private val logger = InlineLogger()

    private val wearers = LinkedHashMap<Player, Wearer>()

    override fun ScriptContext.startup() {
        if (!isPacked()) {
            logger.warn { "Plates do not orbit players in magic armor until `packCache` is run." }
            return
        }
        onPlayerLogin { player.track() }
        onEvent<PlatesChangedEvent> { player.track() }
        onEvent<SessionStateEvent.Delete> { wearers.remove(player) }
        // All changes of this tick are done by now, and they have not been sent to anyone yet.
        onEvent<GameLifecycle.LateCycle> { updateAll() }
    }

    /** The client would show nothing at all, or something else, if it did not know the ids. */
    private fun isPacked(): Boolean {
        val config = Js5Archives.CONFIG
        return FortifiedOrbit.spotanims.all { cache.exists(config, Js5Configs.SPOTANIM, it) } &&
            FortifiedOrbit.seqs.all { cache.exists(config, Js5Configs.SEQ, it) } &&
            FortifiedOrbit.frameGroups.all { cache.exists(Js5Archives.ANIMS, it) } &&
            FortifiedOrbit.models.all { cache.exists(Js5Archives.MODELS, it) } &&
            cache.exists(Js5Archives.BASES, FortifiedOrbit.BASE)
    }

    private fun Player.track() {
        if (this !in wearers && rings().isNotEmpty()) {
            wearers[this] = Wearer(coords)
        }
    }

    private fun updateAll() {
        val iterator = wearers.iterator()
        while (iterator.hasNext()) {
            val (player, wearer) = iterator.next()
            val rings = player.rings()
            wearer.update(player, rings)
            if (rings.isEmpty()) {
                iterator.remove()
            }
        }
    }

    private fun Wearer.update(player: Player, rings: Map<Wearpos, FortifiedLook>) {
        val visible = if (player.canShowPlates()) rings else emptyMap()
        for (wearpos in shown.keys - visible.keys) {
            player.sendSpotanim(wearpos, FortifiedOrbit.NO_SPOTANIM)
        }

        val clock = mapClock.cycle
        val sinceLast = clock - lastSent
        // The client forgets about the plates when the player ends up far away from where it was.
        val hasJumped = player.coords.level != coords.level || distanceTo(player.coords) > MAX_STEPS
        val hasNewPace = updatePace(distanceTo(player.coords), hasJumped)
        newViewers = findViewers(player) || newViewers
        val sendAll =
            hasJumped ||
                hasNewPace ||
                sinceLast >= FortifiedOrbit.resendDelay(pace) ||
                (newViewers && sinceLast >= NEW_VIEWERS_DELAY)
        for ((wearpos, look) in visible) {
            if (sendAll || shown[wearpos] != look) {
                val colour = FortifiedOrbit.colour(look)
                val spotanim = FortifiedOrbit.spotanim(wearpos, look.plates, colour, pace, phase)
                player.sendSpotanim(wearpos, spotanim)
            }
        }
        if (sendAll) {
            lastSent = clock
            newViewers = false
        }
        shown = visible
        coords = player.coords
    }

    /**
     * Goes on to the next tick of the loop. Returns `true` if the clients have to be told, because
     * the player has started or stopped running.
     *
     * @param steps how many tiles the player has moved in this tick.
     */
    private fun Wearer.updatePace(steps: Int, hasJumped: Boolean): Boolean {
        val isFirst = lastSent == NEVER
        phase =
            if (isFirst) mapClock.cycle % FortifiedOrbit.LOOP_TICKS
            else FortifiedOrbit.nextPhase(pace, phase)
        // The last step of a run can be a single tile. It also looks better if the plates are still
        // rushing around for a moment after the player has stopped.
        sinceRun = if (hasJumped) NEVER_RUN else if (steps > 1) 0 else sinceRun + 1
        val isRunning = sinceRun <= 1
        val wasRunning = pace.next == Pace.Running
        pace =
            when {
                hasJumped -> Pace.Calm
                isRunning && !wasRunning -> Pace.SpeedingUp
                !isRunning && wasRunning -> Pace.SlowingDown
                else -> pace.next
            }
        return isRunning != wasRunning
    }

    /** Returns `true` if there is anyone in view who was not there on the last tick. */
    private fun Wearer.findViewers(player: Player): Boolean {
        val zone = ZoneKey.from(player.coords)
        val found = HashSet<Player>()
        for (x in around(zone.x)) {
            for (z in around(zone.z)) {
                players.findAll(ZoneKey(x, z, zone.level)).filterTo(found) {
                    it.coords.chebyshevDistance(player.coords) <= VIEW_DISTANCE
                }
            }
        }
        val hasNew = !viewers.containsAll(found)
        viewers = found
        return hasNew
    }

    /** The zones in view, without the ones that would be outside of the map. */
    private fun around(zone: Int): IntRange =
        maxOf(zone - VIEW_ZONES, 0)..minOf(zone + VIEW_ZONES, ZoneKey.X_BIT_MASK)

    private fun Wearer.distanceTo(other: CoordGrid): Int = coords.chebyshevDistance(other)

    /** The worn pieces that have plates in the air, no matter if those are visible right now. */
    private fun Player.rings(): Map<Wearpos, FortifiedLook> {
        val rings = LinkedHashMap<Wearpos, FortifiedLook>()
        for (wearpos in FortifiedOrbit.wearpos) {
            val obj = worn[wearpos.slot]?.takeIf { it.vars != 0 } ?: continue
            val look = FortifiedOrbit.of(objTypes[obj], obj.vars) ?: continue
            rings[wearpos] = look
        }
        return rings
    }

    private fun Player.canShowPlates(): Boolean =
        transmog == null && !appearance.softHidden && isVisible

    private fun Player.sendSpotanim(wearpos: Wearpos, spotanim: Int) {
        val slot = FortifiedOrbit.slot(wearpos)
        PathingEntityCommon.spotanim(this, spotanim, delay = 0, height = 0, slot)
    }

    /**
     * @property coords where the player was on the last tick.
     * @property phase the tick of the loop that the plates are at.
     * @property pace how they move from there until the next tick.
     * @property sinceRun how many ticks ago the player moved by more than one tile.
     * @property shown what the clients show around the player.
     * @property lastSent the tick on which all plates were sent at the same time.
     * @property viewers everyone who could see the player on the last tick.
     * @property newViewers if anyone came into view since [lastSent].
     */
    private class Wearer(var coords: CoordGrid) {
        var phase: Int = 0
        var pace: Pace = Pace.Calm
        var sinceRun: Int = NEVER_RUN
        var shown: Map<Wearpos, FortifiedLook> = emptyMap()
        var lastSent: Int = NEVER
        var viewers: Set<Player> = emptySet()
        var newViewers: Boolean = false
    }

    private companion object {
        /** How far players can see each other, in tiles and in zones of 8 by 8 tiles. */
        const val VIEW_DISTANCE = 15
        const val VIEW_ZONES = 2

        /** Running is two tiles per tick. */
        const val MAX_STEPS = 2

        /** A tick that is long ago, and a number of ticks that is long enough. */
        const val NEVER = -1000
        const val NEVER_RUN = 1000

        /**
         * The time between two messages is never exactly the same for the client, so the plates can
         * twitch a little when they are sent again. This keeps it from happening on every tick in a
         * crowd. It is long enough to go unnoticed, and short enough for those who just arrived.
         */
        const val NEW_VIEWERS_DELAY = 3
    }
}
