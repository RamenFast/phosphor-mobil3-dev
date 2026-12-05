package dev.phosphor.mobil3.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// The twelve door icons of the settings glass (Ben's sketch of 2026-12-04: one big moving
// icon for each kind of setting). Each is a cream hairline with one moving part in the
// beam's colour, so a glance tells the doors apart before a word is read.
//
// An icon is written in its own square, -1..1 each way, onto an IconPen. The glass hands it
// a DoorIconBrush; a test hands it a pen that only measures. With reduced motion an icon
// holds one chosen pose (DoorIcons.rest) where its moving part can still be seen.

/** What an icon's mark is drawn with: the hairline, the moving part, or the dark of the glass. */
internal enum class IconInk { CREAM, BEAM, DARK }

/** What an icon writes on. Every length is in the icon's own square: 1 is half its size. Angles are radians, clockwise on the glass. */
internal interface IconPen {
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, ink: IconInk, alpha: Float, weight: Float = 1f)
    fun arc(cx: Float, cy: Float, r: Float, from: Float, sweep: Float, ink: IconInk, alpha: Float, weight: Float = 1f)
    fun box(x: Float, y: Float, w: Float, h: Float, ink: IconInk, alpha: Float)
    fun fill(x: Float, y: Float, w: Float, h: Float, ink: IconInk, alpha: Float)
    fun dot(cx: Float, cy: Float, r: Float, ink: IconInk, alpha: Float)
}

internal object DoorIcons {
    private const val TAU = GlassMath.TAU
    private const val HALF_TURN = TAU / 2f

    /** The dark a pane is filled with, so what lies behind it does not show through. */
    val DARK = Color(0xFF0F0D15)

    /** How long the tail behind the TRACE dot is, in strokes, and how far apart in phase they lie. */
    const val TAIL = 30
    const val TAIL_STEP = 0.075f

    /** The two rings of CONTROLS: how far the second trails the first, and how long one lives. */
    const val TAP_TRAIL = 0.22f
    const val TAP_LIFE = 0.62f

    /** There, a rest, back, a rest: 0 until 1 and home again once every two [per]. */
    fun tri(t: Float, per: Float): Float {
        val u = ((t / per) % 2f + 2f) % 2f
        return if (u < 1f) GlassMath.smooth(u * 2.4f - 0.7f) else 1f - GlassMath.smooth((u - 1f) * 2.4f - 0.7f)
    }

    /** Fast away, slow to arrive. */
    fun ease(u: Float): Float {
        val k = 1f - GlassMath.clamp(u)
        return 1f - k * k * k
    }

    /** Where the TRACE dot is at phase [p]: x into out[0], y into out[1]. */
    fun figure(p: Float, out: FloatArray) {
        out[0] = sin(2f * p) * 0.66f
        out[1] = sin(3f * p + 0.6f) * 0.66f
    }

    /** How bright the tail's stroke [i] is; stroke 1 touches the dot, stroke [TAIL] is the oldest. */
    fun tailAlpha(i: Int): Float {
        val a = 1f - i.toFloat() / TAIL
        return 0.95f * a * a
    }

    /** Half the side of the ZOOM square. */
    fun zoomHalf(t: Float): Float = 0.3f + 0.42f * (0.5f + 0.5f * sin(t * 1.5f))

    /** How far ray [i] of the BRIGHT sun reaches. */
    fun rayReach(t: Float, i: Int): Float = 0.6f + 0.32f * (0.5f + 0.5f * sin(t * 2.3f - i * 0.8f))

    /** How far along its life ring [which] (0 first, 1 second) of CONTROLS is; it is drawn only between 0 and 1. */
    fun tapRing(t: Float, which: Int): Float {
        val p = ((t * 0.8f) % 1.5f + 1.5f) % 1.5f
        return (p - which * TAP_TRAIL) / TAP_LIFE
    }

    /** Where the RATE needle points. Straight up is a quarter turn back from the right. */
    fun needle(t: Float): Float = -TAU / 4f + 0.95f * sin(t * 1.1f) * (0.74f + 0.26f * sin(t * 6.3f))

    /** Which of the three LOOK panes wears the tint. */
    fun litPane(t: Float): Int = ((floor(t / 1.1f).toInt() % 3) + 3) % 3

    /** Whether the CAMERA light is on. */
    fun lampOn(t: Float): Boolean = ((t % 1.3f) + 1.3f) % 1.3f < 0.7f

    /** The pose an icon holds when motion is reduced: its moving part in sight, and saying what the door is. */
    fun rest(door: SettingsDoor): Float = when (door) {
        SettingsDoor.READOUT -> 0.4f
        SettingsDoor.CONTROLS -> 0.5f
        SettingsDoor.AWAY -> 1.76f
        SettingsDoor.RATE -> 0.5f
        SettingsDoor.LOOK -> 2.5f
        SettingsDoor.HELP -> 0.6f
        else -> 0f
    }

    /** Writes [door]'s icon as it stands at [t] seconds. [scratch] holds two numbers and is the caller's to reuse. */
    fun draw(door: SettingsDoor, t: Float, pen: IconPen, scratch: FloatArray) {
        when (door) {
            SettingsDoor.TRACE -> trace(t, pen, scratch)
            SettingsDoor.ZOOM -> zoom(t, pen)
            SettingsDoor.BRIGHT -> bright(t, pen)
            SettingsDoor.READOUT -> readout(t, pen)
            SettingsDoor.SCREEN -> screen(t, pen)
            SettingsDoor.CONTROLS -> controls(t, pen)
            SettingsDoor.AWAY -> away(t, pen)
            SettingsDoor.RATE -> rate(t, pen)
            SettingsDoor.LOOK -> look(t, pen)
            SettingsDoor.CAMERA -> camera(t, pen)
            SettingsDoor.BACKUP -> backup(t, pen)
            SettingsDoor.HELP -> help(t, pen)
        }
    }

    /** Four corner marks [r] out from the middle, each arm [n] of that long. */
    private fun corners(pen: IconPen, r: Float, n: Float, alpha: Float) {
        val e = r * n
        for (k in 0..3) {
            val sx = if (k == 0 || k == 3) -1f else 1f
            val sy = if (k < 2) -1f else 1f
            pen.line(sx * r, sy * (r - e), sx * r, sy * r, IconInk.CREAM, alpha)
            pen.line(sx * r, sy * r, sx * (r - e), sy * r, IconInk.CREAM, alpha)
        }
    }

    // A dot drawing a figure, its tail fading behind it.
    private fun trace(t: Float, pen: IconPen, at: FloatArray) {
        corners(pen, 0.96f, 0.3f, 0.55f)
        val head = t * 1.5f
        for (i in TAIL downTo 1) {
            figure(head - i * TAIL_STEP, at)
            val x0 = at[0]
            val y0 = at[1]
            figure(head - (i - 1) * TAIL_STEP, at)
            pen.line(x0, y0, at[0], at[1], IconInk.BEAM, tailAlpha(i))
        }
        figure(head, at)
        pen.dot(at[0], at[1], 0.1f, IconInk.BEAM, 1f)
    }

    // A square growing and shrinking between four corner marks.
    private fun zoom(t: Float, pen: IconPen) {
        corners(pen, 0.92f, 0.4f, 0.75f)
        val q = zoomHalf(t)
        pen.box(-q, -q, 2f * q, 2f * q, IconInk.BEAM, 0.95f)
    }

    // A sun; its rays pulse.
    private fun bright(t: Float, pen: IconPen) {
        pen.arc(0f, 0f, 0.3f, 0f, TAU, IconInk.CREAM, 0.8f)
        for (i in 0 until 8) {
            val a = i * TAU / 8f
            val l = rayReach(t, i)
            pen.line(cos(a) * 0.46f, sin(a) * 0.46f, cos(a) * l, sin(a) * l, IconInk.BEAM, 0.95f)
        }
    }

    // A graticule, and a reading that walks along it.
    private fun readout(t: Float, pen: IconPen) {
        val r = 0.9f
        pen.box(-r, -r, 2f * r, 2f * r, IconInk.CREAM, 0.6f)
        pen.line(-r, 0f, r, 0f, IconInk.CREAM, 0.3f)
        pen.line(0f, -r, 0f, r, IconInk.CREAM, 0.3f)
        for (i in -3..3) {
            if (i == 0) continue
            val s = i * r / 4f
            pen.line(s, -0.09f, s, 0.09f, IconInk.CREAM, 0.3f)
            pen.line(-0.09f, s, 0.09f, s, IconInk.CREAM, 0.3f)
        }
        val px = r * 0.72f * sin(t * 0.9f)
        pen.line(px, -0.27f, px, 0.27f, IconInk.BEAM, 0.95f)
        pen.fill(-r + 0.18f, -r + 0.18f, r * 0.7f, 0.07f, IconInk.BEAM, 0.9f)
        pen.fill(-r + 0.18f, -r + 0.36f, r * (0.3f + 0.2f * (0.5f + 0.5f * sin(t * 3f))), 0.07f, IconInk.BEAM, 0.9f)
    }

    // A phone turning: upright, sideways, upright. The wave on its glass turns with it.
    private fun screen(t: Float, pen: IconPen) {
        val a = TAU / 4f * tri(t, 2.6f)
        val c = cos(a)
        val s = sin(a)
        val hw = 0.46f
        val hh = 0.84f
        for (k in 0..3) {
            val x0 = if (k == 0 || k == 3) -hw else hw
            val y0 = if (k < 2) -hh else hh
            val x1 = if (k < 2) hw else -hw
            val y1 = if (k == 0 || k == 3) -hh else hh
            pen.line(x0 * c - y0 * s, x0 * s + y0 * c, x1 * c - y1 * s, x1 * s + y1 * c, IconInk.CREAM, 0.8f)
        }
        var lx = 0f
        var ly = 0f
        for (i in 0..12) {
            val u = i / 12f
            val px = (u - 0.5f) * 0.6f
            val py = sin(u * TAU + t * 3f) * 0.16f
            val x = px * c - py * s
            val y = px * s + py * c
            if (i > 0) pen.line(lx, ly, x, y, IconInk.BEAM, 0.95f)
            lx = x
            ly = y
        }
    }

    // A play head, and the two rings of a double tap.
    private fun controls(t: Float, pen: IconPen) {
        pen.line(-0.22f, -0.34f, 0.34f, 0f, IconInk.CREAM, 0.85f)
        pen.line(0.34f, 0f, -0.22f, 0.34f, IconInk.CREAM, 0.85f)
        pen.line(-0.22f, 0.34f, -0.22f, -0.34f, IconInk.CREAM, 0.85f)
        for (which in 0..1) {
            val u = tapRing(t, which)
            if (u > 0f && u < 1f) pen.arc(0f, 0f, 0.42f + 0.56f * ease(u), 0f, TAU, IconInk.BEAM, 0.95f * (1f - u))
        }
    }

    // A small frame leaving the big one for the corner.
    private fun away(t: Float, pen: IconPen) {
        val f = tri(t, 2.2f)
        val w = 1.5f - 0.8f * f
        val h = 1.02f - 0.54f * f
        val px = 0.52f * f
        val py = 0.5f * f
        pen.box(-0.92f, -0.7f, 1.84f, 1.4f, IconInk.CREAM, 0.6f)
        pen.fill(px - w / 2f, py - h / 2f, w, h, IconInk.DARK, 0.9f)
        pen.box(px - w / 2f, py - h / 2f, w, h, IconInk.BEAM, 0.95f)
    }

    // A gauge; the needle does not sit still.
    private fun rate(t: Float, pen: IconPen) {
        val py = 0.46f
        val r = 0.98f
        pen.arc(0f, py, r, HALF_TURN * 1.14f, HALF_TURN * 0.72f, IconInk.CREAM, 0.75f)
        for (i in 0..4) {
            val b = HALF_TURN * (1.14f + 0.18f * i)
            pen.line(cos(b) * r, py + sin(b) * r, cos(b) * r * 0.84f, py + sin(b) * r * 0.84f, IconInk.CREAM, 0.75f)
        }
        val a = needle(t)
        pen.line(0f, py, cos(a) * r * 0.8f, py + sin(a) * r * 0.8f, IconInk.BEAM, 0.95f)
        pen.dot(0f, py, 0.09f, IconInk.BEAM, 1f)
    }

    // Three panes; the tint moves from one to the next.
    private fun look(t: Float, pen: IconPen) {
        val lit = litPane(t)
        for (i in 0..2) {
            val px = -0.86f + i * 0.34f
            val py = -0.8f + i * 0.2f
            if (i == lit) {
                pen.fill(px, py, 1.06f, 1.18f, IconInk.BEAM, 0.3f)
                pen.box(px, py, 1.06f, 1.18f, IconInk.BEAM, 0.95f)
            } else {
                pen.fill(px, py, 1.06f, 1.18f, IconInk.DARK, 0.88f)
                pen.box(px, py, 1.06f, 1.18f, IconInk.CREAM, 0.7f)
            }
        }
    }

    // Ben's square with a circle in it: a body, a lens, a light that blinks.
    private fun camera(t: Float, pen: IconPen) {
        pen.box(-0.9f, -0.5f, 1.8f, 1.14f, IconInk.CREAM, 0.8f)
        pen.box(-0.5f, -0.74f, 0.5f, 0.24f, IconInk.CREAM, 0.8f)
        pen.arc(0f, 0.07f, 0.34f, 0f, TAU, IconInk.CREAM, 0.8f)
        pen.dot(0.62f, -0.26f, 0.11f, IconInk.BEAM, if (lampOn(t)) 1f else 0.18f)
    }

    // A tray; the arrow leaves it, then comes back.
    private fun backup(t: Float, pen: IconPen) {
        val ph = ((t * 0.45f) % 2f + 2f) % 2f
        val up = ph < 1f
        val u = GlassMath.smooth((if (up) ph else ph - 1f) * 1.5f)
        val d = if (up) -1f else 1f
        val yy = -0.16f + d * 0.3f * (u - 0.5f)
        pen.line(-0.82f, 0.16f, -0.82f, 0.78f, IconInk.CREAM, 0.8f)
        pen.line(-0.82f, 0.78f, 0.82f, 0.78f, IconInk.CREAM, 0.8f)
        pen.line(0.82f, 0.78f, 0.82f, 0.16f, IconInk.CREAM, 0.8f)
        pen.line(0f, yy - d * 0.34f, 0f, yy + d * 0.34f, IconInk.BEAM, 0.95f)
        pen.line(-0.22f, yy + d * 0.1f, 0f, yy + d * 0.34f, IconInk.BEAM, 0.95f)
        pen.line(0f, yy + d * 0.34f, 0.22f, yy + d * 0.1f, IconInk.BEAM, 0.95f)
    }

    // A question mark, and a ring that asks again.
    private fun help(t: Float, pen: IconPen) {
        val u = ((t * 0.6f) % 1f + 1f) % 1f
        pen.arc(0f, 0f, 0.56f, 0f, TAU, IconInk.CREAM, 0.35f)
        pen.arc(0f, 0f, 0.56f + 0.4f * ease(u), 0f, TAU, IconInk.BEAM, 0.9f * (1f - u))
        // The mark itself, written by hand: a hook, a stem, a point.
        val hookEnd = HALF_TURN * 2.25f
        pen.arc(0f, -0.17f, 0.2f, HALF_TURN, HALF_TURN * 1.25f, IconInk.CREAM, 0.9f, 1.6f)
        pen.line(cos(hookEnd) * 0.2f, -0.17f + sin(hookEnd) * 0.2f, 0f, 0.13f, IconInk.CREAM, 0.9f, 1.6f)
        pen.line(0f, 0.13f, 0f, 0.22f, IconInk.CREAM, 0.9f, 1.6f)
        pen.dot(0f, 0.42f, 0.055f, IconInk.CREAM, 0.9f)
    }
}

/**
 * The pen the glass draws an icon with. One is kept for the whole glass and aimed at each
 * door in turn, so a frame of twelve icons makes nothing new.
 */
internal class DoorIconBrush : IconPen {
    private var scope: DrawScope? = null
    private var cx = 0f
    private var cy = 0f
    private var unit = 0f
    private var hair = 0f
    private var cream = Color.Unspecified
    private var beam = Color.Unspecified
    private val at = FloatArray(2)
    private var stroke = Stroke(1f)
    private var strokeWidth = -1f
    private var strokeRound = false
    private var fade = 1f

    /**
     * Draws [door]'s icon [size] px across around [center]. With [reduced] it holds its
     * resting pose. [fade] dims all of it, the dark panes too, as the glass arrives or clears.
     */
    fun draw(
        scope: DrawScope, door: SettingsDoor, center: Offset, size: Float, t: Float,
        cream: Color, beam: Color, reduced: Boolean, hair: Float, fade: Float = 1f,
    ) {
        if (!(size > 0f) || !(fade > 0f)) return
        this.fade = GlassMath.clamp(fade)
        this.scope = scope
        cx = center.x
        cy = center.y
        unit = size / 2f
        this.hair = hair
        this.cream = cream
        this.beam = beam
        DoorIcons.draw(door, if (reduced) DoorIcons.rest(door) else t, this, at)
        this.scope = null
    }

    private fun colour(ink: IconInk, alpha: Float): Color {
        val base = when (ink) {
            IconInk.CREAM -> cream
            IconInk.BEAM -> beam
            IconInk.DARK -> DoorIcons.DARK
        }
        return base.copy(alpha = base.alpha * GlassMath.clamp(alpha) * fade)
    }

    private fun stroke(weight: Float): Stroke {
        val width = hair * weight
        val round = weight > 1f
        if (width != strokeWidth || round != strokeRound) {
            stroke = Stroke(width, cap = if (round) StrokeCap.Round else StrokeCap.Butt)
            strokeWidth = width
            strokeRound = round
        }
        return stroke
    }

    override fun line(x0: Float, y0: Float, x1: Float, y1: Float, ink: IconInk, alpha: Float, weight: Float) {
        val s = scope ?: return
        // The hairline's corners meet square; the moving part ends where it ends.
        val cap = if (weight > 1f) StrokeCap.Round else if (ink == IconInk.CREAM) StrokeCap.Square else StrokeCap.Butt
        s.drawLine(
            colour(ink, alpha), Offset(cx + x0 * unit, cy + y0 * unit), Offset(cx + x1 * unit, cy + y1 * unit),
            hair * weight, cap,
        )
    }

    override fun arc(cx: Float, cy: Float, r: Float, from: Float, sweep: Float, ink: IconInk, alpha: Float, weight: Float) {
        val s = scope ?: return
        val mid = Offset(this.cx + cx * unit, this.cy + cy * unit)
        val radius = r * unit
        if (sweep >= GlassMath.TAU) {
            s.drawCircle(colour(ink, alpha), radius, mid, style = stroke(weight))
        } else {
            s.drawArc(
                colour(ink, alpha), from / GlassMath.DEG, sweep / GlassMath.DEG, false,
                Offset(mid.x - radius, mid.y - radius), Size(2f * radius, 2f * radius), style = stroke(weight),
            )
        }
    }

    override fun box(x: Float, y: Float, w: Float, h: Float, ink: IconInk, alpha: Float) {
        val s = scope ?: return
        s.drawRect(colour(ink, alpha), Offset(cx + x * unit, cy + y * unit), Size(w * unit, h * unit), style = stroke(1f))
    }

    override fun fill(x: Float, y: Float, w: Float, h: Float, ink: IconInk, alpha: Float) {
        val s = scope ?: return
        s.drawRect(colour(ink, alpha), Offset(cx + x * unit, cy + y * unit), Size(w * unit, h * unit))
    }

    override fun dot(cx: Float, cy: Float, r: Float, ink: IconInk, alpha: Float) {
        val s = scope ?: return
        s.drawCircle(colour(ink, alpha), r * unit, Offset(this.cx + cx * unit, this.cy + cy * unit))
    }
}

/** Draws [door]'s icon with [brush]: the mock's hairline is 1.4 dp on the glass of doors. */
internal fun DrawScope.drawDoorIcon(
    brush: DoorIconBrush, door: SettingsDoor, center: Offset, size: Float, t: Float,
    cream: Color, beam: Color, reduced: Boolean = false, hair: Float = 1.4.dp.toPx(), fade: Float = 1f,
) = brush.draw(this, door, center, size, t, cream, beam, reduced, hair, fade)
