package org.rsmod.game.type.obj

/**
 * The ids of everything that belongs to the plates that orbit a player who wears fortified magic
 * armor. Each piece of armor has a ring of its own, which is a spot animation in a slot of its own.
 *
 * The client takes a spot animation away as soon as it has been played once, so the server has to
 * send it again after every loop. It would jump back to the start if it was sent in the middle of a
 * loop, for example because another player came into view. That is why every ring exists once for
 * each tick of the loop, as a spot animation that starts at that point of it.
 *
 * The plates are faster and wilder around players who run. They go through the same loop then, but
 * twice as fast, and they are thrown around on top of that. See [Pace].
 */
public object FortifiedOrbit {
    /** One loop is this many ticks for a player who does not run. */
    public const val LOOP_TICKS: Int = 20

    /** A tick is this many client cycles of 20 milliseconds. Each of them has a frame. */
    public const val TICK_FRAMES: Int = 30

    /**
     * How much longer a spot animation is than the time until the server sends the next one. Plates
     * would blink without this while a message is late.
     */
    public const val SPARE_TICKS: Int = 5

    /**
     * How the plates move.
     *
     * @property speed how many ticks of the loop they get ahead in every tick.
     */
    public enum class Pace(public val speed: Int) {
        /** While the player stands still or walks. */
        Calm(1),

        /** The first tick of running. */
        SpeedingUp(2),
        Running(2),

        /** The first tick after running. */
        SlowingDown(1);

        /** What comes after one tick of this. */
        public val next: Pace
            get() = if (speed == Calm.speed) Calm else Running
    }

    /** The order of the ids. Changing it means that `packCache` has to be run again. */
    public val wearpos: List<Wearpos> =
        listOf(
            Wearpos.Torso,
            Wearpos.Legs,
            Wearpos.LeftHand,
            Wearpos.Hat,
            Wearpos.Hands,
            Wearpos.Feet,
        )

    /** Normal, enchanted and blighted, for each of the metals. */
    public const val COLOURS: Int = 3 * FortifiedLook.METALS

    private const val FIRST_MODEL = 65_000
    private const val FIRST_FRAME_GROUP = 13_217
    private const val FIRST_SEQ = 12_528
    private const val FIRST_SPOTANIM = 3456

    /** Everything else in the game uses slot `0`. The client can not handle more than `255`. */
    private const val FIRST_SLOT = 100

    /** All rings share the same joints. */
    public const val BASE: Int = 2465

    public val models: IntRange = range(FIRST_MODEL, wearpos.size * FortifiedObjs.MAX_PLATES)
    public val frameGroups: IntRange = range(FIRST_FRAME_GROUP, wearpos.size * Pace.entries.size)
    public val seqs: IntRange = range(FIRST_SEQ, wearpos.size * Pace.entries.size * LOOP_TICKS)
    public val spotanims: IntRange =
        range(FIRST_SPOTANIM, models.count() * COLOURS * Pace.entries.size * LOOP_TICKS)

    /** The number of the spot animation that clears a slot. */
    public const val NO_SPOTANIM: Int = 65_535

    /** The spot animation slot of the ring that belongs to a piece of armor. */
    public fun slot(wearpos: Wearpos): Int = FIRST_SLOT + wearpos.slot

    public fun model(wearpos: Wearpos, plates: Int): Int = models.first + ring(wearpos, plates)

    public fun frameGroup(wearpos: Wearpos, pace: Pace): Int =
        frameGroups.first + index(wearpos) * Pace.entries.size + pace.ordinal

    /** The number of frames in the group of a [pace]. */
    public fun frames(pace: Pace): Int =
        if (pace == Pace.Running) LOOP_TICKS * TICK_FRAMES / pace.speed
        else LOOP_TICKS * TICK_FRAMES

    /** The frame of a [pace] that belongs to the start of this [tick] of the loop. */
    public fun firstFrame(pace: Pace, tick: Int): Int =
        if (pace == Pace.Running) checkTick(tick) * TICK_FRAMES / pace.speed
        else checkTick(tick) * TICK_FRAMES

    /** The tick of the loop after one tick of this [pace]. */
    public fun nextPhase(pace: Pace, tick: Int): Int = (checkTick(tick) + pace.speed) % LOOP_TICKS

    /** After how many ticks the same plates have to be sent again, if nothing changes. */
    public fun resendDelay(pace: Pace): Int = LOOP_TICKS / pace.speed

    /** @param tick the tick of the loop that it starts at. */
    public fun seq(wearpos: Wearpos, pace: Pace, tick: Int): Int =
        seqs.first +
            (index(wearpos) * Pace.entries.size + pace.ordinal) * LOOP_TICKS +
            checkTick(tick)

    /**
     * @param colour see [colour].
     * @param tick the tick of the loop that it starts at.
     */
    public fun spotanim(wearpos: Wearpos, plates: Int, colour: Int, pace: Pace, tick: Int): Int {
        require(colour in 0 until COLOURS) { "Unknown colour: $colour" }
        val look = (ring(wearpos, plates) * COLOURS + colour) * Pace.entries.size + pace.ordinal
        return spotanims.first + look * LOOP_TICKS + checkTick(tick)
    }

    /** The metals in order, first the normal ones, then the enchanted and then the blighted. */
    public fun colour(look: FortifiedLook): Int =
        when {
            look.isBlighted -> 2
            look.isEnchanted -> 1
            else -> 0
        } * FortifiedLook.METALS + look.metal

    /**
     * Returns how the plates around the player look for a piece of armor with these [vars], or
     * `null` if there are none. A metal fabric lies on the armor and does not orbit the player.
     */
    public fun of(type: UnpackedObjType, vars: Int): FortifiedLook? {
        val look = FortifiedLook.of(vars) ?: return null
        return look.takeIf { !it.isWoven && ArmorStyle.of(type) == ArmorStyle.Magic }
    }

    private fun ring(wearpos: Wearpos, plates: Int): Int {
        require(plates in 1..FortifiedObjs.MAX_PLATES) { "There is no ring of $plates plates." }
        return index(wearpos) * FortifiedObjs.MAX_PLATES + plates - 1
    }

    private fun index(wearpos: Wearpos): Int {
        val index = this.wearpos.indexOf(wearpos)
        require(index != -1) { "Plates can not be worn in this slot: $wearpos" }
        return index
    }

    private fun checkTick(tick: Int): Int {
        require(tick in 0 until LOOP_TICKS) { "The loop does not have this tick: $tick" }
        return tick
    }

    private fun range(first: Int, count: Int): IntRange = first until first + count
}
