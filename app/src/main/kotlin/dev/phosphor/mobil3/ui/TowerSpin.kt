package dev.phosphor.mobil3.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * The SOURCE room's tower, turned by hand (Ben, 2026-12-13: "I would like to be able to spin the
 * tower around a little bit, let it have some sort of gravity or movement/jiggle/how it is now
 * position it likes to go back to"). A drag adds to its sway, with more give the further it goes;
 * let go, and it swings home on a spring, past its place and back a little, and settles into the
 * sway it had. In the sway's own units ([DoorSignal.turn]); the clock is the bar's, in seconds.
 */
internal class TowerSpin {
    // Compose state, so a drawing that reads [offset] is drawn again when a finger moves it.
    private var held by mutableStateOf(false)
    private var heldAt by mutableFloatStateOf(0f)
    private var from by mutableFloatStateOf(0f)
    private var releasedAt by mutableFloatStateOf(NEVER)
    private var speed = 0f
    private var calm = false
    // The finger's travel before the give, so the turn follows it back the way it came.
    private var pulled = 0f

    /** A finger lands. A tower still swinging is caught where it is. */
    fun grab(now: Float) {
        val here = offset(now)
        pulled = TowerSpring.ungive(here)
        heldAt = here
        held = true
    }

    /** The finger moved [dxDp] across (right is positive, and turns the near face right). */
    fun drag(dxDp: Float) {
        if (!held) return
        pulled += dxDp / TowerSpring.DP_PER_UNIT
        heldAt = TowerSpring.give(pulled)
    }

    /** The finger left at [velocityDpPerS]. With motion reduced it comes home without the swing. */
    fun release(now: Float, velocityDpPerS: Float, reduced: Boolean) {
        if (!held) return
        speed = TowerSpring.releaseSpeed(pulled, velocityDpPerS)
        from = heldAt
        calm = reduced
        releasedAt = now
        held = false
    }

    /** How far past its sway the tower stands at [now]: 0 once it has settled. */
    fun offset(now: Float): Float {
        if (held) return heldAt
        val at = releasedAt
        if (at == NEVER) return 0f
        return TowerSpring.x(from, speed, (now - at).coerceAtLeast(0f), calm)
    }

    private companion object {
        const val NEVER = -1e9f
    }
}

internal object TowerSpring {
    /** A drag this long, in dp, is one unit of sway before the give: the tower's box is about 166 dp. */
    const val DP_PER_UNIT = 60f
    /** The farthest a finger turns it past its sway. With its own sway (0.6) the yaw stays under 0.36 x 3.2 = 1.15 rad. */
    const val LIMIT = 2.6f
    /** About 1.3 swings a second, each swing past home 0.4 of the one before. */
    const val HZ = 1.3f
    const val DAMPING = 0.28f
    /** Faster than this, in sway units a second, a flick would only blur. */
    const val MAX_SPEED = 14f
    /** Below this it reads as still: 0.36 x 0.004 rad is under a pixel at the room's size. */
    const val SETTLED = 0.004f

    private val OMEGA = (2.0 * PI * HZ).toFloat()

    /** The give: a pull goes in one for one at first and never past [LIMIT]. */
    fun give(pulled: Float): Float = LIMIT * tanh(pulled / LIMIT)

    /** The pull that gives [offset]. */
    fun ungive(offset: Float): Float {
        val u = (offset / LIMIT).coerceIn(-0.999f, 0.999f)
        return LIMIT * 0.5f * ln((1f + u) / (1f - u))
    }

    /** The finger's speed, through the give where it let go, as the tower's own. */
    fun releaseSpeed(pulled: Float, velocityDpPerS: Float): Float {
        val g = tanh(pulled / LIMIT)
        return (velocityDpPerS / DP_PER_UNIT * (1f - g * g)).coerceIn(-MAX_SPEED, MAX_SPEED)
    }

    /**
     * Where a spring let go at [x0] with speed [v0] stands [tau] seconds later. Underdamped it
     * swings past home. [calm] is critically damped from rest: home with no swing and no flick.
     */
    fun x(x0: Float, v0: Float, tau: Float, calm: Boolean): Float {
        val w = OMEGA
        if (calm) {
            val x = x0 * (1f + w * tau) * exp(-w * tau)
            return if (abs(x) < SETTLED) 0f else x
        }
        val z = DAMPING
        val wd = w * sqrt(1f - z * z)
        val b = (v0 + z * w * x0) / wd
        val envelope = exp(-z * w * tau)
        if (envelope * sqrt(x0 * x0 + b * b) < SETTLED) return 0f
        return envelope * (x0 * cos(wd * tau) + b * sin(wd * tau))
    }
}
