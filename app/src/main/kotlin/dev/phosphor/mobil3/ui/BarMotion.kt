package dev.phosphor.mobil3.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The motion of the bar's glass stones, as pure arithmetic. Every number here is a port of the
// design mock's curves and poses, so a JVM test can hold them. Times are seconds on one bar
// clock t; pose units are glyph units (a glyph spans a 2 x 2 box) and degrees.

internal enum class StoneKind { Prev, Play, Pause, Next, Tv, Tower, Faders }

internal enum class BarSeat { Prev, Play, Next, Tv, Tower, Faders }

/** One stone's pose for one frame. */
internal class StonePose(
    var x: Float = 0f, var y: Float = 0f, var sy: Float = 1f, var s: Float = 1f,
    var rx: Float = 0f, var ry: Float = 0f, var rz: Float = 0f,
    var flash: Float = 0f, var phase: Float = 0f, var live: Float = 0f,
    /** Per glyph part: [lift, stretch]. */
    var parts: Array<FloatArray>? = null,
    var gold: Float = 0f,
)

/** What a transport key knows about its finger. */
internal class StoneTouch(
    var hov: Boolean = false, var hovAt: Float = BarMotion.NEVER, var outAt: Float = BarMotion.NEVER,
    var pressAt: Float = BarMotion.NEVER, var from: StoneKind, var to: StoneKind, var held: Boolean = false,
)

internal class StoneFrame(val kind: StoneKind, val pose: StonePose)

internal object BarMotion {
    /** "Has not happened" on the bar clock. */
    const val NEVER = -9f

    /** A hovered stone rides this far above the floor (glyph units). */
    const val HOLD = 0.14f

    private const val TAU = 6.2831855f
    private const val PI_F = 3.1415927f

    /** A press is over after this long; the beat hop waits for it. */
    private const val PRESS_SPAN = 1.4f

    /** A beat hop is up and down again in this long. */
    const val HOP_S = 0.24f

    /** How fast a beat's pulse runs back along the seek wire, in dp a second. */
    const val PULSE_DP_S = 170f

    // ── the curves ──

    fun clamp(u: Float, a: Float = 0f, b: Float = 1f): Float = if (u < a) a else if (u > b) b else u

    fun smooth(u: Float): Float {
        val c = clamp(u)
        return c * c * (3f - 2f * c)
    }

    fun easeOut(u: Float): Float {
        val r = 1f - clamp(u)
        return 1f - r * r * r
    }

    fun easeIn(u: Float): Float {
        val c = clamp(u)
        return c * c * c
    }

    /** A cosine that rings out: amp at d = 0, decaying with time constant tau. Zero before d = 0. */
    fun dcos(d: Float, amp: Float, f: Float, tau: Float): Float =
        if (d >= 0f) amp * exp(-d / tau) * cos(TAU * f * d) else 0f

    fun dsin(d: Float, amp: Float, f: Float, tau: Float): Float =
        if (d >= 0f) amp * exp(-d / tau) * sin(TAU * f * d) else 0f

    /** A parabola over u in 0..1 peaking at h. */
    fun hop(u: Float, h: Float): Float = 4f * h * u * (1f - u)

    /** Tallest at both ends of the hop, back to 1 at its top. */
    fun stretch(u: Float, k: Float = 0.1f): Float = 1f + k * abs(1f - 2f * u)

    // ── per-seat constants ──

    /** The beat reaches the stones left to right. Door keys do not hop. */
    fun stagger(seat: BarSeat): Float = when (seat) {
        BarSeat.Prev -> 0f
        BarSeat.Play -> 0.045f
        BarSeat.Next -> 0.09f
        else -> 0f
    }

    // ── what a beat leaves behind ──

    /** Seconds since [seat]'s stone came down from the hop of the beat at [beatAt]; negative before. */
    fun landed(seat: BarSeat, t: Float, beatAt: Float): Float = t - beatAt - stagger(seat) - HOP_S

    /** The ring a landing leaves on the plate: how bright [age] seconds on, under level [env]. */
    fun rippleAlpha(age: Float, env: Float): Float =
        if (age <= 0f || age >= 0.6f) 0f else 0.5f * exp(-age / 0.16f) * clamp((env - 0.08f) * 2.4f)

    /** And how wide, in dp: it leaves from under the stone and runs out. */
    fun rippleRadius(age: Float): Float = 9f + age * 80f

    /** How much of a beat's pulse is left on the seek wire [age] seconds after the beat. */
    fun pulse(age: Float): Float = if (age < 0f) 0f else exp(-age / 0.55f)

    /** A bell one unit wide: 1 at the middle, a third of a percent at 2.4. */
    fun bell(u: Float): Float = exp(-u * u)

    /** Each stone turns on its own slow clock: period in seconds. */
    fun period(seat: BarSeat): Float = when (seat) {
        BarSeat.Prev -> 8.3f
        BarSeat.Play -> 7.1f
        BarSeat.Next -> 9.4f
        BarSeat.Tv -> 10.3f
        BarSeat.Tower -> 8.9f
        BarSeat.Faders -> 11.2f
    }

    /** The sway's starting phase in radians. */
    fun phaseOf(seat: BarSeat): Float = when (seat) {
        BarSeat.Prev -> 0f
        BarSeat.Play -> 2.1f
        BarSeat.Next -> 4.4f
        BarSeat.Tv -> 1.2f
        BarSeat.Tower -> 3.3f
        BarSeat.Faders -> 5.1f
    }

    /** Where each glyph's idle breath starts. */
    private fun breathPhase(kind: StoneKind): Float = when (kind) {
        StoneKind.Play -> 1.3f
        StoneKind.Pause -> 2.6f
        StoneKind.Next -> 3.9f
        else -> 0f
    }

    /** The glyph a seat draws: the Play seat shows Pause while playing. */
    fun kindOf(seat: BarSeat, playing: Boolean): StoneKind = when (seat) {
        BarSeat.Prev -> StoneKind.Prev
        BarSeat.Play -> if (playing) StoneKind.Pause else StoneKind.Play
        BarSeat.Next -> StoneKind.Next
        BarSeat.Tv -> StoneKind.Tv
        BarSeat.Tower -> StoneKind.Tower
        BarSeat.Faders -> StoneKind.Faders
    }

    // ── the poses ──

    fun rest(): StonePose = StonePose()

    /** A crouch, a hop, and it lands on air. side is -1 for the left stone, 1 otherwise. */
    fun hoverPose(p: StonePose, tau: Float, side: Int) {
        if (tau < 0.06f) {
            p.sy = 1f - 0.1f * smooth(tau / 0.06f)
            return
        }
        if (tau < 0.36f) {
            val u = (tau - 0.06f) / 0.3f
            p.y = HOLD * u + hop(u, 0.4f)
            p.sy = stretch(u, 0.1f)
            return
        }
        val d = tau - 0.36f
        p.y = HOLD
        p.s = 1f + 0.03f * smooth(d / 0.25f)
        p.sy = 1f - dcos(d, 0.12f, 4.4f, 0.11f)
        p.rz = dsin(d, 6f * side, 3.1f, 0.2f)
        p.ry = dsin(d, 7f, 2.6f, 0.24f)
        p.flash = 0.8f * exp(-d / 0.12f)
    }

    /** The stone sets down from HOLD to the floor. */
    fun unhoverPose(p: StonePose, tau: Float) {
        if (tau < 0.22f) {
            p.y = HOLD * (1f - easeIn(tau / 0.22f))
            p.s = 1.03f - 0.03f * smooth(tau / 0.22f)
            return
        }
        p.sy = 1f - dcos(tau - 0.22f, 0.07f, 4.4f, 0.1f)
    }

    /** The click, each glyph in its own character. hold is HOLD when the finger hovers, else 0. */
    fun pressPose(kind: StoneKind, tau: Float, hold: Float): StonePose {
        val p = rest()
        val lo = min(0.02f, hold)
        p.y = hold
        p.s = if (hold != 0f) 1.03f else 1f
        if (tau < 0.06f) {
            val v = smooth(tau / 0.06f)
            p.y = hold - (hold - lo) * v
            p.sy = 1f - 0.14f * v
            return p
        }
        if (kind == StoneKind.Play) {
            // go: a lean and a dash forward, then home
            if (tau < 0.26f) {
                val u = (tau - 0.06f) / 0.2f
                p.x = 0.55f * easeOut(u)
                p.y = lo + (hold - lo) * smooth(u)
                p.rz = -14f * smooth(u)
                p.sy = 0.86f + 0.14f * u
            } else if (tau < 0.5f) {
                val u = (tau - 0.26f) / 0.24f
                p.x = 0.55f * (1f - smooth(u))
                p.rz = -14f * (1f - smooth(u))
            } else {
                val d = tau - 0.5f
                p.rz = dsin(d, 7f, 3.2f, 0.18f)
                p.sy = 1f - dcos(d, 0.06f, 4.4f, 0.12f)
            }
            val u = clamp((tau - 0.06f) / 0.34f)
            p.phase = -0.3f + 1.6f * u
            p.live = if (u < 1f) 1f else 0f
            p.flash = 0.9f * exp(-(tau - 0.06f) / 0.1f)
        } else if (kind == StoneKind.Pause) {
            // ba-dum: the bars hop one after the other
            val v = smooth((tau - 0.06f) / 0.14f)
            p.y = lo + (hold - lo) * v
            p.sy = 0.86f + 0.14f * v
            val starts = floatArrayOf(0.08f, 0.2f)
            p.parts = Array(starts.size) { i ->
                val tt = tau - starts[i]
                if (tt < 0f) {
                    floatArrayOf(0f, 1f)
                } else if (tt < 0.24f) {
                    val u = tt / 0.24f
                    floatArrayOf(hop(u, 0.38f), stretch(u, 0.12f))
                } else {
                    floatArrayOf(0f, 1f - dcos(tt - 0.24f, 0.16f, 4.6f, 0.1f))
                }
            }
            var fl = 0f
            for (s0 in floatArrayOf(0.32f, 0.44f)) {
                if (tau >= s0) fl += 0.9f * exp(-(tau - s0) / 0.08f)
            }
            p.flash = fl
        } else {
            // skip rolls forward, back rolls backward: one turn in the air
            val d = if (kind == StoneKind.Next) 1f else -1f
            if (tau < 0.52f) {
                val u = (tau - 0.06f) / 0.46f
                p.y = lo + (hold - lo) * u + hop(u, 0.55f)
                p.rz = -360f * d * smooth(u)
                p.x = 0.35f * d * sin(PI_F * u)
                p.sy = stretch(u, 0.12f)
            } else {
                val dd = tau - 0.52f
                p.rz = dsin(dd, -6f * d, 3.2f, 0.18f)
                p.sy = 1f - dcos(dd, 0.14f, 4.4f, 0.11f)
                p.flash = 0.9f * exp(-dd / 0.1f)
            }
            val u = clamp((tau - 0.3f) / 0.4f)
            p.phase = if (d == 1f) -0.3f + 1.6f * u else 1.3f - 1.6f * u
            p.live = if (u > 0f && u < 1f) 1f else 0f
        }
        return p
    }

    private fun StonePose.assign(o: StonePose) {
        x = o.x; y = o.y; sy = o.sy; s = o.s
        rx = o.rx; ry = o.ry; rz = o.rz
        flash = o.flash; phase = o.phase; live = o.live
        parts = o.parts
        gold = o.gold
    }

    /** Which glyph to draw and how it stands at time t. */
    fun pose(
        seat: BarSeat, playing: Boolean, touch: StoneTouch, t: Float, env: Float,
        beatAt: Float, beatAcc: Float, reduced: Boolean,
    ): StoneFrame {
        var kd = kindOf(seat, playing)
        val p = rest()
        if (reduced) {
            if (touch.held) p.gold = 1f
            return StoneFrame(kd, p)
        }
        if (touch.hov) {
            val tau = t - touch.hovAt
            hoverPose(p, tau, if (seat == BarSeat.Prev) -1 else 1)
            p.gold = smooth(tau / 0.2f)
        } else {
            val tau = t - touch.outAt
            if (tau < 1.2f) unhoverPose(p, tau)
            p.gold = 1f - smooth(tau / 0.25f)
        }
        val tp = t - touch.pressAt
        if (tp < PRESS_SPAN) {
            val k0 = touch.from
            val swap = when (k0) {
                StoneKind.Play -> 0.26f
                StoneKind.Pause -> 0.46f
                else -> 9f
            }
            val gold = p.gold
            val q = pressPose(k0, tp, if (touch.hov) HOLD else 0f)
            if (tp >= swap) {
                kd = touch.to
                if (k0 == StoneKind.Pause) {
                    q.parts = null
                    q.sy = 1f - dcos(tp - 0.44f, 0.16f, 4.6f, 0.1f)
                    q.rz = dsin(tp - 0.44f, 5f, 3.2f, 0.18f)
                }
            } else {
                kd = k0
            }
            q.gold = max(gold, smooth(tp / 0.05f) * (1f - smooth((tp - 0.35f) / 0.5f)))
            p.assign(q)
        }
        if (touch.held) p.gold = 1f
        // The door keys have no idle breath and no beat hop.
        if (seat == BarSeat.Tv || seat == BarSeat.Tower || seat == BarSeat.Faders) return StoneFrame(kd, p)
        // idle: it breathes with the level
        val ph = breathPhase(kd)
        val lv = clamp((env - 0.08f) * 2.4f)
        p.sy *= 1f + env * 0.012f * sin(TAU * t / 4f + ph)
        p.rz += env * 0.9f * sin(TAU * t / 5.3f + 1.7f * ph)
        // and it hops on the beat: up, down, a squash that rings out; the one is the big one
        val bt = t - beatAt - stagger(seat)
        val a = lv * (0.1f + 0.14f * beatAcc)
        if (bt >= 0f && a > 0.004f && !touch.hov && tp >= PRESS_SPAN) {
            if (bt < HOP_S) {
                val u = bt / HOP_S
                p.y += hop(u, a)
                p.sy *= stretch(u, 0.5f * a)
            } else {
                p.sy *= 1f - dcos(bt - HOP_S, 0.7f * a, 4.4f, 0.1f)
            }
            if (beatAcc > 0.9f) p.rz += dsin(bt, 22f * a * (if (seat == BarSeat.Prev) -1f else 1f), 3.1f, 0.2f)
        }
        return StoneFrame(kd, p)
    }

    // ── the sway ──

    /** -1..1, never quite regular: two sines on the seat's own slow clock. */
    fun swing(seat: BarSeat, t: Float): Float {
        val xx = TAU * t / period(seat) + phaseOf(seat)
        return sin(xx) * 0.86f + sin(2.3f * xx + 1f) * 0.14f
    }

    fun yaw(seat: BarSeat, t: Float, reduced: Boolean): Float =
        if (reduced) 0.36f else 0.36f * swing(seat, t)

    fun pitch(seat: BarSeat, t: Float, reduced: Boolean): Float =
        if (reduced) -0.26f else -0.26f + 0.05f * sin(TAU * t / 11f + phaseOf(seat))

    /**
     * A press's flash: 1 at the press, gone 0.35 s later. A stamp ahead of the clock was made on
     * another clock (the bar's starts again each time the bar comes up): that is no press.
     */
    fun flash(t: Float, pressedAt: Float): Float =
        if (t < pressedAt) 0f else max(0f, 1f - (t - pressedAt) / 0.35f)
}
