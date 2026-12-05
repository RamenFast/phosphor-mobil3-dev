package dev.phosphor.mobil3.ui

/**
 * The CYCLE row's one clock. It moves whatever is set to move: colours of one's own, and
 * any armed die (Ben, 2026-12-05: "People should be able to have random faces, colors,
 * given that they clicked the random die and set cycle to something they like").
 * TIMER steps every LEG, TRACK steps when the song changes, and off holds everything
 * where it stands.
 */
internal object CycleClock {
    /** There is something to move: two colours to walk between, or a die that is armed. */
    fun alive(customCount: Int, lightDie: Boolean, faceDie: Boolean): Boolean =
        customCount >= 2 || lightDie || faceDie

    /** The row is lit when it has something to move and the switch is on. */
    fun runs(on: Boolean, customCount: Int, lightDie: Boolean, faceDie: Boolean): Boolean =
        on && alive(customCount, lightDie, faceDie)

    /** The engine walks colours by itself only on a timer. Off holds, as per-track does. */
    fun nativePerTrack(on: Boolean, perTrack: Boolean): Boolean = perTrack || !on

    /** A new song steps the colours and rolls the armed dice. */
    fun stepsOnTrack(on: Boolean, perTrack: Boolean): Boolean = on && perTrack

    /** The armed dice roll every LEG. */
    fun diceOnTimer(on: Boolean, perTrack: Boolean, lightDie: Boolean, faceDie: Boolean): Boolean =
        on && !perTrack && (lightDie || faceDie)

    fun legMs(seconds: Float): Long = (seconds.coerceIn(0.1f, 60f) * 1000f).toLong()

    /**
     * Before the switch existed an armed die rolled on every new song, whatever the row
     * said. A phone that has never stored the switch and has only dice to move keeps that.
     */
    fun inheritedPerTrack(
        switchStored: Boolean, storedPerTrack: Boolean, customCount: Int, lightDie: Boolean, faceDie: Boolean,
    ): Boolean = if (!switchStored && customCount < 2 && (lightDie || faceDie)) true else storedPerTrack
}
