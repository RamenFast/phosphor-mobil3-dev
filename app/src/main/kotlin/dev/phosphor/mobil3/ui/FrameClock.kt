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

    /** Seconds between two frame times. The first frame after a rest moves nothing. */
    fun delta(lastNanos: Long, nowNanos: Long): Float =
        if (lastNanos == 0L) 0f else ((nowNanos - lastNanos) / 1e9f).coerceIn(0f, MAX_STEP_S)
}

/**
 * What the frames carry besides time. Until the engine hands the bar its own level, the
 * glass knows one true thing about the sound: whether any is flowing. So the level here has
 * two places to rest, lit and dark, and no beat is ever reported.
 */
internal class BarSignal {
    /** 0..1, eased toward lit or dark. */
    var env = DARK
        private set

    /** Seconds of sound so far: what moves the wave along the wire. */
    var sig = 0f
        private set

    /** The tower's wave, in thirds of a turn per wave. */
    var ph = 0f
        private set

    /** When a wave last left the tower's lamp. */
    var rxAt = BarMotion.NEVER
        private set

    val beatAt: Float get() = BarMotion.NEVER
    val beatAcc: Float get() = 1f
    val lit: Float get() = BarMotion.clamp(env * 1.25f)

    /** One frame of [dt] seconds ending at bar time [t]. [flowing]: the scope is not silent. */
    fun step(dt: Float, t: Float, flowing: Boolean) {
        if (dt <= 0f) return
        env += ((if (flowing) LIT else DARK) - env) * (1f - exp(-dt / EASE_S))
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
    }
}

@Stable
internal class BarClock {
    private val frame = mutableLongStateOf(0L)
    private val wake = mutableIntStateOf(0)
    private var last = 0L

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
        wake.intValue++
    }

    internal val wakeCount: Int get() = wake.intValue

    internal fun rest() {
        last = 0L
    }

    /** Moves the clock to frame time [now] and returns the seconds that passed. */
    internal fun step(now: Long): Float {
        val dt = FrameStep.delta(last, now)
        seconds += dt
        last = now
        frame.longValue = now
        return dt
    }
}

/** [onFrame] gets the seconds a frame took and the bar time it ended at, before anything draws. */
@Composable
internal fun rememberBarClock(reduced: Boolean, onFrame: (dt: Float, t: Float) -> Unit): BarClock {
    val clock = remember { BarClock() }
    val frame by rememberUpdatedState(onFrame)
    LaunchedEffect(clock, reduced) {
        clock.rest()
        if (!reduced) {
            while (true) withFrameNanos { now -> frame(clock.step(now), clock.now()) }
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
