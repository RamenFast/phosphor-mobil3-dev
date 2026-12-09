package dev.phosphor.mobil3.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.exp
import kotlin.math.floor

// ── The bar's one clock: seconds since the bar came up, stepped once per display frame.
//    It is read inside draw lambdas only, so a frame redraws the bar and recomposes nothing.
//    It lives with the console: when the console leaves the screen the clock is gone. ──

internal object FrameStep {
    /** A frame longer than this is a pause (the app was away), not motion to catch up on. */
    const val MAX_STEP_S = 0.1f

    /** How long a touch keeps a sleeping clock awake: a press has faded by then. */
    const val WAKE_S = 1.2f

    /**
     * Under an open room, with no finger near, the glass is drawn again no sooner than this
     * after the last time: every other frame of a 120 Hz screen, every frame of a 90 or a
     * 60 Hz one. The scope behind keeps its own frames. An open room held two threads at
     * work on every frame for as long as it stood (measured on an S25, 2026-12-08).
     */
    const val CALM_GAP_NS = 10_000_000L

    /** Whether the frame at [nowNanos] is one to draw, [shownNanos] being the last that was. */
    fun due(shownNanos: Long, nowNanos: Long): Boolean =
        nowNanos == shownNanos || nowNanos < shownNanos || nowNanos - shownNanos >= CALM_GAP_NS

    /** Seconds between two frame times. The first frame after a rest moves nothing. */
    fun delta(lastNanos: Long, nowNanos: Long): Float =
        if (lastNanos == 0L) 0f else ((nowNanos - lastNanos) / 1e9f).coerceIn(0f, MAX_STEP_S)
}

/**
 * What the frames carry besides time: how loud the sound is against its own recent loudest,
 * and when it last struck. The bar listens with the zoom dial's ear ([DialSignal]), fed the
 * engine's level once a frame, so the stones hop on the hits the dial's wire jumps on. A
 * host that cannot hear ([UNHEARD]) knows one true thing, whether sound is flowing: its
 * glass is lit or dark and reports no beat.
 */
internal class BarSignal {
    /** 0..1: dark with no sound, [QUIET] under a sound that has gone soft, 1 at its loudest. */
    var env = DARK
        private set

    private val ear = DialSignal()

    /** Seconds of sound so far: what moves the wave along the wire. */
    var sig = 0f
        private set

    /** The tower's wave, in thirds of a turn per wave. */
    var ph = 0f
        private set

    /** When a wave last left the tower's lamp. */
    var rxAt = BarMotion.NEVER
        private set

    /** When the sound last struck, on the bar's clock. */
    var beatAt = BarMotion.NEVER
        private set

    /** How hard: 0.5 for a hit that just cleared its bar, 1 for a full one ([FULL_HIT]). */
    var beatAcc = 1f
        private set

    val lit: Float get() = BarMotion.clamp(env * 1.25f)

    /**
     * One frame of [dt] seconds ending at bar time [t]. [flowing]: the scope is not silent.
     * [level]: the loudest frame energy since the last frame, or [UNHEARD]. The first frame
     * after a rest has no length and moves nothing, so what piled up while the bar was away
     * is read and dropped.
     */
    fun step(dt: Float, t: Float, flowing: Boolean, level: Float = UNHEARD) {
        if (dt <= 0f) return
        val heard = level >= 0f
        if (heard) {
            val before = ear.age
            ear.step(level, dt)
            if (flowing && ear.age < before) {
                beatAt = t
                beatAcc = accent(ear.hit)
            }
        }
        val rest = when {
            !flowing -> DARK
            heard -> QUIET + (1f - QUIET) * ear.swell
            else -> LIT
        }
        env += (rest - env) * (1f - exp(-dt / EASE_S))
        if (!flowing) return
        sig += dt
        val was = floor(ph * 3f)
        ph += dt * (0.5f + 0.9f * env)
        if (floor(ph * 3f) != was) rxAt = t
    }

    /** No frames are running (reduced motion): the glass is simply lit or dark. */
    fun snap(flowing: Boolean) {
        env = if (flowing) LIT else DARK
    }

    companion object {
        const val LIT = 0.62f
        const val DARK = 0.03f
        const val EASE_S = 0.2f

        /** Where the glass rests under sound that has fallen far below its recent loudest. */
        const val QUIET = 0.24f

        /**
         * A hit this many times over its bar is a full one, and the stones rock as well as
         * hop. An even kick lands near 1.8 times its bar, so it hops and does not rock; the
         * hit that stands out of its song does. Measured on eight songs fed frame by frame,
         * 2026-12-05: between 4 and 21 beats in a hundred were full ones.
         */
        const val FULL_HIT = 2.2f

        /** A level no ear gave: the answer of a host that cannot hear. */
        const val UNHEARD = -1f

        fun accent(hit: Float): Float = 0.5f + 0.5f * BarMotion.clamp((hit - 1f) / (FULL_HIT - 1f))
    }
}

/** The last frame any calm clock drew: the bar's and a room's keep one step, so a frame is whole or skipped. */
private object CalmPace {
    var shownAt = 0L
}

@Stable
internal class BarClock {
    private val frame = mutableLongStateOf(0L)
    private val wake = mutableIntStateOf(0)
    private var last = 0L

    /** Until this second every frame is drawn: a clock is born busy, and a touch makes it busy again. */
    private var busyUntil = FrameStep.WAKE_S

    /** Seconds. Plain on purpose: [read] is the door that subscribes a drawing to the frames. */
    var seconds = 0f
        private set

    /** The time now. The draw scope that calls this is drawn again on the next frame. */
    fun read(): Float {
        frame.longValue
        return seconds
    }

    /** The time now, without subscribing: for stamping a touch. */
    fun now(): Float = seconds

    /** Reduced motion lets the clock sleep. A touch wakes it long enough for a press to fade. */
    fun nudge() {
        busyUntil = seconds + FrameStep.WAKE_S
        wake.intValue++
    }

    /** The frame time last handed to the drawings that [read]. */
    internal val shownAt: Long get() = frame.longValue

    internal val wakeCount: Int get() = wake.intValue

    internal fun rest() {
        last = 0L
    }

    /**
     * Moves the clock to frame time [now] and returns the seconds that passed. Time always
     * moves; a [calm] clock that no touch has lately woken skips the frames that are not due.
     */
    internal fun step(now: Long, calm: Boolean = false): Float {
        val dt = FrameStep.delta(last, now)
        seconds += dt
        last = now
        if (!calm || seconds < busyUntil || FrameStep.due(CalmPace.shownAt, now)) {
            CalmPace.shownAt = now
            frame.longValue = now
        }
        return dt
    }
}

/**
 * [onFrame] gets the seconds a frame took and the bar time it ended at, before anything draws.
 * While [calm] answers true the drawings are paced by [FrameStep.CALM_GAP_NS]; [onFrame] is not.
 */
@Composable
internal fun rememberBarClock(
    reduced: Boolean,
    calm: () -> Boolean = { false },
    onFrame: (dt: Float, t: Float) -> Unit,
): BarClock {
    val clock = remember { BarClock() }
    val frame by rememberUpdatedState(onFrame)
    val resting by rememberUpdatedState(calm)
    LaunchedEffect(clock, reduced) {
        clock.rest()
        if (!reduced) {
            while (true) withFrameNanos { now -> frame(clock.step(now, resting()), clock.now()) }
        } else {
            // Nothing turns, so nothing ticks, except for the moment after a finger.
            snapshotFlow { clock.wakeCount }.collectLatest { count ->
                if (count == 0) return@collectLatest
                clock.rest()
                val until = clock.now() + FrameStep.WAKE_S
                while (clock.now() < until) withFrameNanos { now -> frame(clock.step(now), clock.now()) }
            }
        }
    }
    return clock
}
