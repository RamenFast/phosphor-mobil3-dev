package dev.phosphor.mobil3.ui

/**
 * The seek wire's head between two reports. The player says where it is twice a second;
 * drawn as it arrives, the head walks in steps. This carries the last report forward on
 * the bar's frame clock while the music plays, so the head glides.
 *
 * It never invents a place. A report that repeats is not a new report, so a source whose
 * position stands still cannot pull the head back and forth, and the head runs at most
 * [LEAD_MAX_MS] past the last report that moved before it waits for the next one.
 * Paused, or with motion reduced, it is exactly the report.
 */
internal class SeekGlide {
    private var baseMs = 0f
    private var stampS = 0f
    private var lastReportMs = -1L
    private var playing = false
    private var durationMs = 0L

    /** Every composition says what the player says. Only a change moves the base. */
    fun report(positionMs: Long, durationMs: Long, playing: Boolean, nowS: Float) {
        this.durationMs = durationMs
        if (positionMs != lastReportMs) {
            lastReportMs = positionMs
            baseMs = positionMs.toFloat()
            stampS = nowS
        } else if (playing != this.playing) {
            // Play or pause between two reports: carry on from where the head is drawn.
            baseMs = at(nowS, glide = true)
            stampS = nowS
        }
        this.playing = playing
    }

    /** A seek the finger just made: the head is there now, and the next report is believed. */
    fun jump(positionMs: Long, nowS: Float) {
        baseMs = positionMs.toFloat()
        stampS = nowS
        lastReportMs = -1L
    }

    /** The head's place in milliseconds at bar-clock time [nowS]. */
    fun at(nowS: Float, glide: Boolean): Float {
        val lead = if (glide && playing) ((nowS - stampS) * 1000f).coerceIn(0f, LEAD_MAX_MS) else 0f
        return (baseMs + lead).coerceIn(0f, durationMs.toFloat().coerceAtLeast(0f))
    }

    fun fraction(nowS: Float, glide: Boolean): Float =
        if (durationMs > 0L) at(nowS, glide) / durationMs else 0f

    companion object {
        /** Three missed reports. Past this the head holds rather than guess. */
        const val LEAD_MAX_MS = 1500f
    }
}
