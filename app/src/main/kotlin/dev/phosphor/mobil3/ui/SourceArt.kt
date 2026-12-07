package dev.phosphor.mobil3.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// The SOURCE room's drawings. Five are ports of the design mock: mark(), and from srcRoom()
// a source's card, its cord, the LIVE plinth and the why's ground. Six are not in the mock
// and are drawn from the room's contract: the licence plate, the stamp, the ring round the
// "?", the knife switch, the stray wave and the corner that catches it. Drawing only. Every
// word in the room is the caller's, and so are the layout, the state and the finger. Boxes
// and points are px in the DrawScope's own space; dp numbers are multiplied by the density.
//
// Etched = still cream hairlines. Written = the beam's colour with a glow. A canvas
// shadowBlur is drawn as GlassStone.kt draws it: one wider, fainter pass under a line, and
// a halo round a dot (DoorKeyArt.kt). A filled shape that glows gets that pass along its
// outline.
//
// A curve is a run of short chords in the scratch path: an arc, a ring, a cord. A frame is
// four bars that meet without overlapping, as in FaceLightArt.kt. Lines end round, as the
// mock's canvas holds them when a room is drawn.

/** The mock's mark() kinds mic, files and cone, and a clef and a note for music from anywhere. */
internal enum class SourceMark { Mic, Clef, Note, Files, Cone }

/**
 * A treble clef as one line, y downward, about 2.5 tall around (0, 0): from the inside of its curl, round
 * the belly, up over the crown, and down the stem to the hook.
 */
internal object SourceClef {
    /** The points the line passes through, x then y. */
    private val THROUGH = floatArrayOf(
        0.02f, 0.42f, -0.16f, 0.3f, -0.1f, 0.08f, 0.14f, 0.02f, 0.4f, 0.22f, 0.44f, 0.52f,
        0.22f, 0.78f, -0.12f, 0.8f, -0.44f, 0.58f, -0.5f, 0.22f, -0.3f, -0.14f, 0.02f, -0.48f,
        0.24f, -0.82f, 0.22f, -1.1f, 0.08f, -1.24f, -0.06f, -1.08f, -0.08f, -0.8f, 0.0f, -0.2f,
        0.1f, 0.5f, 0.16f, 0.98f, 0.06f, 1.2f, -0.14f, 1.24f, -0.28f, 1.1f,
    )

    /** Chords between two of those points. */
    private const val PER_SPAN = 6

    /** Where the hook ends in a dot, and how large the dot is. */
    const val DOT_X = -0.26f
    const val DOT_Y = 1.04f
    const val DOT_R = 0.13f

    /** The whole line as chords, x then y: a smooth curve through every point, ends included. */
    val line: FloatArray = build()

    private fun build(): FloatArray {
        val n = THROUGH.size / 2
        val out = FloatArray(((n - 1) * PER_SPAN + 1) * 2)
        var k = 0
        for (i in 0 until n - 1) {
            for (axis in 0..1) {
                val p0 = THROUGH[2 * max(i - 1, 0) + axis]
                val p1 = THROUGH[2 * i + axis]
                val p2 = THROUGH[2 * (i + 1) + axis]
                val p3 = THROUGH[2 * min(i + 2, n - 1) + axis]
                for (step in 0 until PER_SPAN) {
                    val t = step / PER_SPAN.toFloat()
                    out[2 * (k + step) + axis] = 0.5f * (
                        2f * p1 + (p2 - p0) * t + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t * t +
                            (3f * p1 - p0 - 3f * p2 + p3) * t * t * t
                        )
                }
            }
            k += PER_SPAN
        }
        out[2 * k] = THROUGH[2 * (n - 1)]
        out[2 * k + 1] = THROUGH[2 * (n - 1) + 1]
        return out
    }
}

/**
 * Reusable paths, strokes and brushes so a 120 Hz draw allocates nothing. One can serve the whole
 * room. A brush is made again only when the beam's colour or its own length changes.
 */
internal class SourceScratch {
    /** The line being written: a mark, a cord, a wave, a stamp's frame. */
    val trace = Path()

    /** The live wave along a card's foot. */
    val figure = FloatArray(2 * (DoorFigure.STEPS + 1))

    private val strokeWidths = FloatArray(STROKES) { -1f }
    private val strokes = arrayOfNulls<Stroke>(STROKES)
    private var strokeNext = 0
    private val halos = Array(HALOS) { Kept() }
    private var haloNext = 0
    private val fallDown = Kept()
    private val fallAlong = Kept()

    /** A round-capped, round-joined stroke of this width, kept from frame to frame. */
    fun stroke(width: Float): Stroke {
        for (i in 0 until STROKES) {
            val kept = strokes[i]
            if (kept != null && strokeWidths[i] == width) return kept
        }
        val made = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        strokes[strokeNext] = made
        strokeWidths[strokeNext] = width
        strokeNext = (strokeNext + 1) % STROKES
        return made
    }

    /** A dot's halo about (0, 0): [ink] in the middle, clear at [reach]. The draw gives it its alpha. */
    fun halo(reach: Float, ink: Color): Brush {
        for (i in 0 until HALOS) {
            val kept = halos[i]
            val brush = kept.brush
            if (brush != null && kept.length == reach && kept.ink == ink) return brush
        }
        val made = Brush.radialGradient(listOf(ink, ink.copy(alpha = 0f)), Offset.Zero, reach)
        halos[haloNext].keep(reach, ink, made)
        haloNext = (haloNext + 1) % HALOS
        return made
    }

    /** [ink] at (0, 0) fading to clear [length] px below it ([down]) or to its right. */
    fun fall(down: Boolean, length: Float, ink: Color): Brush {
        val kept = if (down) fallDown else fallAlong
        val brush = kept.brush
        if (brush != null && kept.length == length && kept.ink == ink) return brush
        val colours = listOf(ink, ink.copy(alpha = 0f))
        val made = if (down) Brush.verticalGradient(colours, startY = 0f, endY = length)
        else Brush.horizontalGradient(colours, startX = 0f, endX = length)
        kept.keep(length, ink, made)
        return made
    }

    /** One brush, with the length and the colour it was made for. */
    private class Kept {
        var length = -1f
        var ink = Color.Transparent
        var brush: Brush? = null

        fun keep(length: Float, ink: Color, brush: Brush) {
            this.length = length
            this.ink = ink
            this.brush = brush
        }
    }

    private companion object {
        // The whole room asks for some thirty widths: every line, and three glow strokes under each.
        const val STROKES = 40

        // A cord's beads, a switch's knob and its contact, a card's corner.
        const val HALOS = 6
    }
}

private object SourceInk {
    val CREAM = Color(0xFFECE2CD)
    val WHY_GROUND = Color(0xFF09080D).copy(alpha = 0.97f)

    /** The canvas shadowBlur of what the beam writes in the room, in dp. */
    const val BLUR = 7f

    /** The same for a live card's marks. */
    const val MARK_BLUR = 5f

    /** The longest chord of an arc, as an angle: 64 to a ring. */
    const val ARC_STEP = GlassMath.TAU / 64f

    /** A cord is this many chords. */
    const val CORD_STEPS = 72

    /** A stray wave reaches this far to each side of its aim, in radians. */
    const val STRAY_HALF = 0.16f

    // A rivet's shade: five short strokes round its lower right rim, in dp wide, thickest in the middle.
    val SHADE_WIDTHS = floatArrayOf(0.3f, 0.5f, 0.6f, 0.5f, 0.3f)
    const val SHADE_FROM = -25f
    const val SHADE_SWEEP = 140f

    // Where a stamp's ink failed: how far along its top edge, its foot and its left edge, each walked clockwise.
    const val STAMP_GAP_TOP = 0.27f
    const val STAMP_GAP_FOOT = 0.32f
    const val STAMP_GAP_LEFT = 0.4f

    /** The clear run of a gap in a stamp's outer line, in dp. */
    const val STAMP_GAP = 3f

    /** A gap keeps this far from a corner, in dp. */
    const val STAMP_GAP_MARGIN = 1f

    // A closing switch's sparks: where each ray points, in degrees, y down.
    val SPARKS = floatArrayOf(-150f, -100f, -60f, -20f)
}

/**
 * One of the mock's small marks, centred on [center] with radius [r], in [ink], line width [width].
 * No glow of its own.
 */
internal fun DrawScope.drawSourceMark(
    mark: SourceMark, center: Offset, r: Float, ink: Color, width: Float, scratch: SourceScratch,
) {
    sourceMark(mark, center.x, center.y, r, ink, width, 0f, scratch)
}

/**
 * A source's card (mock 845-860, without its words): the plug at its left edge, the dark ground, the press
 * flash, the frame (written when [active], else etched), its mark or marks at the right (row 1 wears Cone,
 * Clef, Note; row 0 Mic; row 2 Files), and, when the card is taller than 36 dp, its line along the foot: the
 * live wave when active, a flat etched line when not.
 */
internal fun DrawScope.drawSourceCard(
    box: Rect, row: Int, active: Boolean, s: RoomSignal, flash: Float, scratch: SourceScratch,
    mark: Boolean = true,
) {
    val dp = 1.dp.toPx()
    val my = (box.top + box.bottom) / 2f
    val tall = box.bottom - box.top > 36f * dp

    // The plug its cord ends in.
    drawRect(
        SourceInk.CREAM.copy(alpha = if (active) 0.9f else 0.5f), Offset(box.left - 3f * dp, my - 3.5f * dp),
        Size(4f * dp, 7f * dp),
    )
    sourceWash(box, Color.Black.copy(alpha = 0.45f))
    if (flash > 0f) sourceWash(box, s.beam.copy(alpha = GlassMath.clamp(0.2f * flash)))
    val left = box.left + 0.5f * dp
    val top = box.top + 0.5f * dp
    val right = box.right - 0.5f * dp
    val bottom = box.bottom - 0.5f * dp
    if (active) writtenFrame(left, top, right, bottom, 1.4f * dp, s.beam.copy(alpha = 1f), SourceInk.BLUR * dp)
    else sourceFrame(left, top, right, bottom, dp, SourceInk.CREAM.copy(alpha = 0.3f))

    // One mark for the mic and for files. Everything playing wears a clef and a note for music from anywhere
    // (Ben, 2026-12-05: "a music symbol or two, treble clef and an eith note maybe"), then the cone of VLC,
    // which is free software, a little smaller. No other player's mark stands here (Ben, the same day: "no
    // free promotion for proprietary apps anymore").
    val ink = if (active) s.beam.copy(alpha = 1f) else SourceInk.CREAM.copy(alpha = 0.62f)
    val blur = if (active) SourceInk.MARK_BLUR * dp else 0f
    val markY = if (tall) box.bottom - 14f * dp else my
    if (row == 1) {
        sourceMark(SourceMark.Note, box.right - 12f * dp, markY, 6f * dp, ink, 1.1f * dp, blur, scratch)
        sourceMark(SourceMark.Clef, box.right - 22.5f * dp, markY, 7f * dp, ink, 1.1f * dp, blur, scratch)
        sourceMark(SourceMark.Cone, box.right - 41f * dp, markY, 6f * dp, ink, 1.1f * dp, blur, scratch)
    } else if (mark) {
        val r = if (tall) 8.5f * dp else (box.bottom - box.top) * 0.27f
        sourceMark(
            if (row == 0) SourceMark.Mic else SourceMark.Files, box.right - 17f * dp, markY, r, ink, 1.25f * dp,
            blur, scratch,
        )
    }

    if (!tall) return
    val wy = box.bottom - 13f * dp
    val xa = box.left + 10f * dp
    val xb = box.right - (if (row == 1) 60f else 36f) * dp
    if (!active) {
        drawLine(SourceInk.CREAM.copy(alpha = 0.16f), Offset(xa, wy), Offset(xb, wy), dp, StrokeCap.Round)
        return
    }
    // The sound it carries, as a waveform.
    val points = scratch.figure
    DoorFigure.fill(2, s.sig, s.env, points)
    val wire = scratch.trace
    wire.rewind()
    for (i in 0..DoorFigure.STEPS) {
        val x = xa + (points[2 * i] + 1f) / 2f * (xb - xa)
        val y = wy + points[2 * i + 1] * 5f * dp
        if (i == 0) wire.moveTo(x, y) else wire.lineTo(x, y)
    }
    inkStroke(wire, s.beam.copy(alpha = 0.95f), 1.2f * dp, SourceInk.BLUR * dp, scratch)
}

/**
 * A card's cord (mock 838-844): [cord] is 8 floats in px, from the card to the tower's foot. Written and
 * 1.5 dp when [active], with three beads of sound running down it at (ph * 0.7 + q / 3) mod 1; etched 0.26
 * and 1.1 dp when not.
 */
internal fun DrawScope.drawSourceCord(
    cord: FloatArray, active: Boolean, s: RoomSignal, ph: Float, scratch: SourceScratch,
) {
    val dp = 1.dp.toPx()
    val wire = scratch.trace
    wire.rewind()
    wire.moveTo(cord[0], cord[1])
    for (i in 1..SourceInk.CORD_STEPS) {
        val u = i / SourceInk.CORD_STEPS.toFloat()
        wire.lineTo(cordAt(cord, 0, u), cordAt(cord, 1, u))
    }
    if (!active) {
        inkStroke(wire, SourceInk.CREAM.copy(alpha = 0.26f), 1.1f * dp, 0f, scratch)
        return
    }
    inkStroke(wire, s.beam.copy(alpha = 0.9f), 1.5f * dp, SourceInk.BLUR * dp, scratch)
    val bead = s.beam.copy(alpha = 1f)
    for (q in 0..2) {
        val at = ph * 0.7f + q / 3f
        val u = at - floor(at)
        writtenDot(Offset(cordAt(cord, 0, u), cordAt(cord, 1, u)), 2f * dp, bead, SourceInk.BLUR * dp, scratch)
    }
}

/**
 * A file key inside the LOCAL FILES card (sideways): a page opens one file, a folder with the lines of what
 * it holds beside it opens a folder. A short rule on its left makes it a key of its own.
 */
internal fun DrawScope.drawFileKey(
    box: Rect, folder: Boolean, active: Boolean, s: RoomSignal, flash: Float, scratch: SourceScratch,
) {
    val dp = 1.dp.toPx()
    if (flash > 0f) sourceWash(box, s.beam.copy(alpha = GlassMath.clamp(0.2f * flash)))
    drawLine(
        SourceInk.CREAM.copy(alpha = 0.3f), Offset(box.left, box.top + 7f * dp), Offset(box.left, box.bottom - 7f * dp), dp,
    )
    val ink = if (active) s.beam.copy(alpha = 1f) else SourceInk.CREAM.copy(alpha = 0.62f)
    fileGlyph((box.left + box.right) / 2f, (box.top + box.bottom) / 2f, folder, ink, scratch)
}

/**
 * A file key as a plate (upright, under the licence plates): the plate, and the same page or folder at its
 * right end. Its word is the caller's.
 */
internal fun DrawScope.drawFilePlate(
    box: Rect, folder: Boolean, active: Boolean, s: RoomSignal, flash: Float, scratch: SourceScratch,
) {
    val dp = 1.dp.toPx()
    drawPermitPlate(box, s, flash)
    val ink = if (active) s.beam.copy(alpha = 1f) else SourceInk.CREAM.copy(alpha = 0.62f)
    fileGlyph(box.right - 26f * dp, (box.top + box.bottom) / 2f, folder, ink, scratch)
}

/** The page with its turned corner, or the folder with three lines beside it, about ([cx], [my]). */
private fun DrawScope.fileGlyph(cx: Float, my: Float, folder: Boolean, ink: Color, scratch: SourceScratch) {
    val dp = 1.dp.toPx()
    val w = 1.2f * dp
    if (folder) {
        sourceMark(SourceMark.Files, cx - 4f * dp, my, 7f * dp, ink, w, 0f, scratch)
        for (q in 0..2) {
            val y = my - 4f * dp + q * 4f * dp
            drawLine(ink, Offset(cx + 7f * dp, y), Offset(cx + 12f * dp, y), 1.1f * dp)
        }
    } else {
        val l = cx - 5f * dp
        val r = cx + 5f * dp
        val t = my - 6.5f * dp
        val b = my + 6.5f * dp
        val ear = 4f * dp
        drawLine(ink, Offset(l, t), Offset(r - ear, t), w)
        drawLine(ink, Offset(r - ear, t), Offset(r, t + ear), w)
        drawLine(ink, Offset(r, t + ear), Offset(r, b), w)
        drawLine(ink, Offset(r, b), Offset(l, b), w)
        drawLine(ink, Offset(l, b), Offset(l, t), w)
        drawLine(ink, Offset(r - ear, t), Offset(r - ear, t + ear), w)
        drawLine(ink, Offset(r - ear, t + ear), Offset(r, t + ear), w)
    }
}

/**
 * The root switch's turtle, side on and walking toward the switch, about ([cx], [my]): at [scale] 1 some 25 dp
 * long and 11 tall. A domed shell on its rim with a band and two seams, two feet, a tail, and a head that
 * comes [out] (0 tucked against the shell .. 1 out, where it has an eye). [lit]: written in the beam with its
 * glow; else etched. No two of its lines lie over each other, so etched ink is never laid twice.
 * Ben, 2026-12-06: "Like a permission toggle, maybe a little meme or something, a turtle."
 */
internal fun DrawScope.drawTurtle(
    cx: Float, my: Float, scale: Float, out: Float, lit: Boolean, s: RoomSignal, scratch: SourceScratch,
) {
    val k = scale * 1.dp.toPx()
    val ink = if (lit) s.beam.copy(alpha = 0.95f) else SourceInk.CREAM.copy(alpha = 0.62f)
    val blur = if (lit) SourceInk.MARK_BLUR * 1.dp.toPx() else 0f
    val u = GlassMath.clamp(out)
    val path = scratch.trace

    // The shell: its dome, the rim it stands on and the tail the rim ends in, a band, two seams.
    path.rewind()
    path.bow(cx - 8f * k, my + 3f * k, cx - 0.5f * k, my - 11f * k, cx + 7f * k, my + 3f * k)
    path.lineTo(cx - 8.8f * k, my + 3f * k)
    path.lineTo(cx - 11f * k, my + 4.4f * k)
    path.moveTo(cx - 6.4f * k, my + 0.4f * k)
    path.lineTo(cx + 5.4f * k, my + 0.4f * k)
    path.moveTo(cx - 2.6f * k, my - 3.6f * k)
    path.lineTo(cx - 3.2f * k, my + 0.4f * k)
    path.moveTo(cx + 1.6f * k, my - 3.7f * k)
    path.lineTo(cx + 2.2f * k, my + 0.4f * k)
    inkStroke(path, ink, 1.2f * k, blur, scratch)

    // Two feet under the rim.
    path.rewind()
    path.moveTo(cx - 4.9f * k, my + 4.7f * k)
    path.lineTo(cx - 5.8f * k, my + 6.2f * k)
    path.moveTo(cx + 4.1f * k, my + 4.7f * k)
    path.lineTo(cx + 5f * k, my + 6.2f * k)
    inkStroke(path, ink, 2f * k, blur, scratch)

    // The head and its neck are one thick line, a dot while it is tucked.
    val hx = cx + (9.6f + 3.4f * u) * k
    val hy = my + (1.5f - 2f * u) * k
    path.rewind()
    path.moveTo(cx + 9.5f * k, my + 1.6f * k)
    path.lineTo(hx, hy)
    inkStroke(path, ink, 3.4f * k, blur, scratch)
    if (u > 0.5f) drawCircle(Color.Black.copy(alpha = 0.85f), 0.5f * k, Offset(hx + 0.3f * k, hy - 0.5f * k))
}

/**
 * The master switch, the plinth the tower stands on (mock 861-867, without its word): fill, flash, frame,
 * the power sign.
 */
internal fun DrawScope.drawLivePlinth(box: Rect, on: Boolean, s: RoomSignal, flash: Float, scratch: SourceScratch) {
    val dp = 1.dp.toPx()
    val my = (box.top + box.bottom) / 2f
    if (on) sourceWash(box, s.beam.copy(alpha = 0.12f))
    if (flash > 0f) sourceWash(box, s.beam.copy(alpha = GlassMath.clamp(0.2f * flash)))
    val ink = if (on) s.beam.copy(alpha = 0.95f) else SourceInk.CREAM.copy(alpha = 0.45f)
    val blur = if (on) SourceInk.BLUR * dp else 0f
    val left = box.left + 0.5f * dp
    val top = box.top + 0.5f * dp
    val right = box.right - 0.5f * dp
    val bottom = box.bottom - 0.5f * dp
    if (on) writtenFrame(left, top, right, bottom, dp, ink, blur) else sourceFrame(left, top, right, bottom, dp, ink)

    // The power sign: a ring open at the top, and the bar standing in the opening.
    val cx = box.left + 18f * dp
    val quarter = GlassMath.TAU / 4f
    val sign = scratch.trace
    sign.rewind()
    sign.arcChords(cx, my + 0.5f * dp, 5f * dp, -quarter + 0.7f, -quarter - 0.7f + GlassMath.TAU, false)
    sign.moveTo(cx, my - 6.5f * dp)
    sign.lineTo(cx, my - 0.5f * dp)
    inkStroke(sign, ink, 1.4f * dp, blur, scratch)
}

/** The why's ground (mock 899): the near-black fill 0.97 and a written 0.8 frame. */
internal fun DrawScope.drawWhyPanel(box: Rect, s: RoomSignal) {
    val dp = 1.dp.toPx()
    sourceWash(box, SourceInk.WHY_GROUND)
    writtenFrame(
        box.left + 0.5f * dp, box.top + 0.5f * dp, box.right - 0.5f * dp, box.bottom - 0.5f * dp,
        dp, s.beam.copy(alpha = 0.8f), SourceInk.BLUR * dp,
    )
}

/**
 * A licence plate: ground black 0.4; the press flash (beam at 0.2 * flash); an outer frame etched 0.26, 1 dp,
 * inset 0.5; an inner hairline etched 0.12, 0.75 dp, inset 3.5; four rivets, filled circles of radius 1.3
 * etched 0.5, their centres 6.5 in from each corner on both axes, each with a 0.6 dp darker crescent
 * (black 0.5) on its lower right.
 */
internal fun DrawScope.drawPermitPlate(box: Rect, s: RoomSignal, flash: Float) {
    val dp = 1.dp.toPx()
    sourceWash(box, Color.Black.copy(alpha = 0.4f))
    if (flash > 0f) sourceWash(box, s.beam.copy(alpha = GlassMath.clamp(0.2f * flash)))
    sourceFrame(
        box.left + 0.5f * dp, box.top + 0.5f * dp, box.right - 0.5f * dp, box.bottom - 0.5f * dp,
        dp, SourceInk.CREAM.copy(alpha = 0.26f),
    )
    sourceFrame(
        box.left + 3.5f * dp, box.top + 3.5f * dp, box.right - 3.5f * dp, box.bottom - 3.5f * dp,
        0.75f * dp, SourceInk.CREAM.copy(alpha = 0.12f),
    )
    val inset = 6.5f * dp
    rivet(box.left + inset, box.top + inset, dp)
    rivet(box.right - inset, box.top + inset, dp)
    rivet(box.right - inset, box.bottom - inset, dp)
    rivet(box.left + inset, box.bottom - inset, dp)
}

/**
 * A rubber stamp's frame round a word the caller writes: a rounded rectangle (corner 2.5) with a second line
 * 2 inside it, the pair turned by [tilt] degrees about the box's middle. Outer 1.1 dp, inner 0.6 dp. [lit]:
 * written 0.95; else etched 0.5. The ink is uneven like a real stamp: three short gaps in the outer line
 * (each 3 dp long, at fixed places, never at a corner).
 */
internal fun DrawScope.drawStamp(box: Rect, lit: Boolean, tilt: Float, s: RoomSignal, scratch: SourceScratch) {
    val dp = 1.dp.toPx()
    val cx = (box.left + box.right) / 2f
    val cy = (box.top + box.bottom) / 2f
    val outer = 1.1f * dp
    val inner = 0.6f * dp
    // The outer line lies just inside the box; a positive tilt turns it clockwise.
    val halfW = (box.right - box.left - outer) / 2f
    val halfH = (box.bottom - box.top - outer) / 2f
    if (!(halfW > 0f) || !(halfH > 0f)) return
    val turn = tilt * GlassMath.DEG
    val ink = if (lit) s.beam.copy(alpha = 0.95f) else SourceInk.CREAM.copy(alpha = 0.5f)
    val blur = if (lit) SourceInk.BLUR * dp else 0f
    val line = scratch.trace
    // The line's round ends reach half its width into a gap: the break is that much longer than the clear run.
    line.rewind()
    val gap = SourceInk.STAMP_GAP * dp + outer
    line.stampLine(cx, cy, halfW, halfH, 2.5f * dp, turn, gap, SourceInk.STAMP_GAP_MARGIN * dp)
    inkStroke(line, ink, outer, blur, scratch)
    if (!(halfW > 2f * dp) || !(halfH > 2f * dp)) return
    line.rewind()
    line.stampLine(cx, cy, halfW - 2f * dp, halfH - 2f * dp, 0.5f * dp, turn, 0f, 0f)
    inkStroke(line, ink, inner, blur, scratch)
}

/**
 * The small ring round the caller's "?" (mock 875-876): radius 8, 1.1 dp; written 0.95 when [open], else
 * etched 0.55.
 */
internal fun DrawScope.drawWhyRing(center: Offset, open: Boolean, s: RoomSignal) {
    val dp = 1.dp.toPx()
    val radius = 8f * dp
    val width = 1.1f * dp
    if (!open) {
        drawCircle(SourceInk.CREAM.copy(alpha = 0.55f), radius, center, style = Stroke(width))
        return
    }
    val blur = SourceInk.BLUR * dp
    for (g in 0 until GlassMath.GLOW_LAYERS) {
        drawCircle(
            s.beam.copy(alpha = 0.95f * GlassMath.glowAlpha(width, blur, g)), radius, center,
            style = Stroke(GlassMath.glowWidth(width, blur, g)),
        )
    }
    drawCircle(s.beam.copy(alpha = 0.95f), radius, center, style = Stroke(width))
}

/**
 * A knife switch, drawn in a box 44 x 22 dp, in place of the mock's slide toggle. A base line etched 0.2,
 * 1 dp, along y = bottom - 5, from x + 4 to right - 4. Two posts stand on it: the pivot at (x + 9, bottom - 5)
 * and the contact at (right - 9, bottom - 5), each a filled circle of radius 1.8, etched 0.8. The arm is a
 * round-capped line 1.6 dp from the pivot, as long as the run between the posts, lifted by 38 * (1 - u)
 * degrees (u 0 = open, arm up to the right; u 1 = closed, lying on the contact). Its far end carries a knob,
 * a filled circle of radius 2.4. Arm and knob: etched 0.7 while u <= 0.5, written 0.95 above. When u > 0.5
 * the contact post is written with a halo of 6 dp. [spark] 1 falling to 0 right after it closes: four short
 * rays (3 dp long, 1 dp, starting 3.5 from the contact's centre, at -150, -100, -60, -20 degrees), written
 * at alpha [spark].
 */
internal fun DrawScope.drawKnifeSwitch(box: Rect, u: Float, spark: Float, s: RoomSignal, scratch: SourceScratch) {
    val dp = 1.dp.toPx()
    val baseY = box.bottom - 5f * dp
    val pivot = Offset(box.left + 9f * dp, baseY)
    val contact = Offset(box.right - 9f * dp, baseY)
    val closed = u > 0.5f
    val blur = SourceInk.BLUR * dp
    val written = s.beam.copy(alpha = 0.95f)
    drawLine(
        SourceInk.CREAM.copy(alpha = 0.2f), Offset(box.left + 4f * dp, baseY), Offset(box.right - 4f * dp, baseY), dp,
    )
    if (closed) writtenDot(contact, 1.8f * dp, written, 6f * dp, scratch)
    else drawCircle(SourceInk.CREAM.copy(alpha = 0.8f), 1.8f * dp, contact)

    // The arm, and the pivot's pin through its foot. Etched ink is thin: there the arm is drawn only from the
    // pin's rim to the knob's, so that nothing is inked twice; the shape is the same.
    val lift = 38f * (1f - GlassMath.clamp(u)) * GlassMath.DEG
    val reach = contact.x - pivot.x
    val alongX = cos(lift)
    val alongY = -sin(lift)
    val tip = Offset(pivot.x + reach * alongX, pivot.y + reach * alongY)
    if (closed) {
        writtenLine(pivot, tip, 1.6f * dp, written, blur)
    } else {
        val from = rimAt(1.8f, 0.8f) * dp
        val to = reach - rimAt(2.4f, 0.8f) * dp
        drawLine(
            SourceInk.CREAM.copy(alpha = 0.7f), Offset(pivot.x + from * alongX, pivot.y + from * alongY),
            Offset(pivot.x + to * alongX, pivot.y + to * alongY), 1.6f * dp,
        )
    }
    drawCircle(SourceInk.CREAM.copy(alpha = 0.8f), 1.8f * dp, pivot)
    if (closed) writtenDot(tip, 2.4f * dp, written, blur, scratch)
    else drawCircle(SourceInk.CREAM.copy(alpha = 0.7f), 2.4f * dp, tip)

    if (!(spark > 0f)) return
    val ray = s.beam.copy(alpha = GlassMath.clamp(spark))
    for (i in 0 until SourceInk.SPARKS.size) {
        val a = SourceInk.SPARKS[i] * GlassMath.DEG
        val ax = cos(a)
        val ay = sin(a)
        writtenLine(
            Offset(contact.x + 3.5f * dp * ax, contact.y + 3.5f * dp * ay),
            Offset(contact.x + 6.5f * dp * ax, contact.y + 6.5f * dp * ay), dp, ray, blur,
        )
    }
}

/**
 * A wave that strays from the lamp: one arc centred on [lamp], radius u * distance(lamp, toward), aimed at
 * [toward], 0.16 rad to each side, 1.1 dp, the beam at alpha 0.10 + 0.22 * (1 - u), with its glow. Drawn as
 * a polyline (about 3 dp a chord).
 */
internal fun DrawScope.drawStrayWave(lamp: Offset, toward: Offset, u: Float, s: RoomSignal, scratch: SourceScratch) {
    // No wave travels when u is below 0.
    if (!(u > 0f)) return
    val dp = 1.dp.toPx()
    val far = hypot(toward.x - lamp.x, toward.y - lamp.y)
    val gone = min(1f, u)
    val radius = gone * far
    if (!(radius > 0f)) return
    val aimX = (toward.x - lamp.x) / far
    val aimY = (toward.y - lamp.y) / far
    val half = SourceInk.STRAY_HALF
    val steps = ceil(2f * half * radius / (3f * dp)).toInt().coerceIn(4, 64)
    val arc = scratch.trace
    arc.rewind()
    for (i in 0..steps) {
        val a = -half + 2f * half * i / steps
        val x = lamp.x + radius * (aimX * cos(a) - aimY * sin(a))
        val y = lamp.y + radius * (aimX * sin(a) + aimY * cos(a))
        if (i == 0) arc.moveTo(x, y) else arc.lineTo(x, y)
    }
    inkStroke(arc, s.beam.copy(alpha = 0.1f + 0.22f * (1f - gone)), 1.1f * dp, SourceInk.BLUR * dp, scratch)
}

/**
 * A card's corner catching that wave: light running from the card's top-left [corner] down its left edge for
 * [down] px and along its top edge for [along] px, 1.6 dp, the beam at alpha [strength] at the corner fading
 * to 0 at both far ends (a gradient brush along each run, held in scratch), with its glow, and a written dot
 * of radius 1.6 dp on the corner itself.
 */
internal fun DrawScope.drawEdgeCatch(
    corner: Offset, down: Float, along: Float, strength: Float, s: RoomSignal, scratch: SourceScratch,
) {
    val lit = GlassMath.clamp(strength)
    if (!(lit > 0f)) return
    val dp = 1.dp.toPx()
    val width = 1.6f * dp
    val blur = SourceInk.BLUR * dp
    val ink = s.beam.copy(alpha = 1f)
    // Each brush is laid out from (0, 0), so the cards share it; the draw's own alpha is the strength.
    translate(corner.x, corner.y) {
        if (down > 0f) {
            val brush = scratch.fall(true, down, ink)
            for (g in 0 until GlassMath.GLOW_LAYERS) {
                drawLine(
                    brush, Offset.Zero, Offset(0f, down), GlassMath.glowWidth(width, blur, g), StrokeCap.Round,
                    alpha = lit * GlassMath.glowAlpha(width, blur, g),
                )
            }
            drawLine(brush, Offset.Zero, Offset(0f, down), width, StrokeCap.Round, alpha = lit)
        }
        if (along > 0f) {
            val brush = scratch.fall(false, along, ink)
            for (g in 0 until GlassMath.GLOW_LAYERS) {
                drawLine(
                    brush, Offset.Zero, Offset(along, 0f), GlassMath.glowWidth(width, blur, g), StrokeCap.Round,
                    alpha = lit * GlassMath.glowAlpha(width, blur, g),
                )
            }
            drawLine(brush, Offset.Zero, Offset(along, 0f), width, StrokeCap.Round, alpha = lit)
        }
    }
    writtenDot(corner, 1.6f * dp, ink.copy(alpha = lit), blur, scratch)
}

/** How far a note's head leans, its right side up. */
private const val NOTE_LEAN = -0.35f

/** mark() 323-342 about ([x], [y]). With a [blur], every stroke and every filled shape has its glow under it. */
private fun DrawScope.sourceMark(
    mark: SourceMark, x: Float, y: Float, r: Float, ink: Color, width: Float, blur: Float, scratch: SourceScratch,
) {
    val half = GlassMath.TAU / 2f
    val path = scratch.trace
    path.rewind()
    when (mark) {
        SourceMark.Mic -> {
            // The capsule, then its cradle, its stem and its foot.
            path.arcChords(x, y - 0.52f * r, 0.34f * r, half, GlassMath.TAU, false)
            path.arcChords(x, y - 0.08f * r, 0.34f * r, 0f, half, true)
            path.close()
            inkFill(path, ink, width, blur, scratch)
            path.rewind()
            path.arcChords(x, y - 0.08f * r, 0.64f * r, 0.12f * half, 0.88f * half, false)
            path.moveTo(x, y + 0.56f * r)
            path.lineTo(x, y + 0.94f * r)
            path.moveTo(x - 0.4f * r, y + 0.94f * r)
            path.lineTo(x + 0.4f * r, y + 0.94f * r)
            inkStroke(path, ink, width, blur, scratch)
        }
        SourceMark.Clef -> {
            // A treble clef: one line, and the dot its hook ends in.
            val u = 0.9f * r
            val line = SourceClef.line
            path.moveTo(x + line[0] * u, y + line[1] * u)
            for (i in 1 until line.size / 2) path.lineTo(x + line[2 * i] * u, y + line[2 * i + 1] * u)
            inkStroke(path, ink, width, blur, scratch)
            path.rewind()
            path.arcChords(
                x + SourceClef.DOT_X * u, y + SourceClef.DOT_Y * u, SourceClef.DOT_R * u, 0f, GlassMath.TAU, false,
            )
            path.close()
            inkFill(path, ink, width, blur, scratch)
        }
        SourceMark.Note -> {
            // An eighth note: its head leaning, its stem, its flag.
            val hx = x - 0.22f * r
            val hy = y + 0.66f * r
            val leanX = cos(NOTE_LEAN)
            val leanY = sin(NOTE_LEAN)
            for (i in 0 until 16) {
                val a = GlassMath.TAU * i / 16f
                val ex = 0.4f * r * cos(a)
                val ey = 0.28f * r * sin(a)
                val px = hx + ex * leanX - ey * leanY
                val py = hy + ex * leanY + ey * leanX
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            inkFill(path, ink, width, blur, scratch)
            path.rewind()
            val sx = x + 0.14f * r
            path.moveTo(sx, y + 0.58f * r)
            path.lineTo(sx, y - 0.95f * r)
            path.bow(sx, y - 0.95f * r, sx + 0.62f * r, y - 0.55f * r, sx + 0.42f * r, y + 0.02f * r)
            inkStroke(path, ink, width, blur, scratch)
        }
        SourceMark.Files -> {
            // A folder with a play head in it.
            path.moveTo(x - r, y - 0.66f * r)
            path.lineTo(x - 0.28f * r, y - 0.66f * r)
            path.lineTo(x - 0.06f * r, y - 0.36f * r)
            path.lineTo(x + r, y - 0.36f * r)
            path.lineTo(x + r, y + 0.8f * r)
            path.lineTo(x - r, y + 0.8f * r)
            path.close()
            inkStroke(path, ink, width, blur, scratch)
            path.rewind()
            path.moveTo(x - 0.24f * r, y - 0.1f * r)
            path.lineTo(x + 0.38f * r, y + 0.22f * r)
            path.lineTo(x - 0.24f * r, y + 0.54f * r)
            path.close()
            inkFill(path, ink, width, blur, scratch)
        }
        SourceMark.Cone -> {
            // A cone, its two bands, the ground it stands on.
            path.moveTo(x - 0.13f * r, y - r)
            path.lineTo(x + 0.13f * r, y - r)
            path.lineTo(x + 0.6f * r, y + 0.6f * r)
            path.lineTo(x - 0.6f * r, y + 0.6f * r)
            path.close()
            path.moveTo(x - 0.3f * r, y - 0.38f * r)
            path.lineTo(x + 0.3f * r, y - 0.38f * r)
            path.moveTo(x - 0.45f * r, y + 0.12f * r)
            path.lineTo(x + 0.45f * r, y + 0.12f * r)
            path.moveTo(x - 0.9f * r, y + 0.94f * r)
            path.lineTo(x + 0.9f * r, y + 0.94f * r)
            inkStroke(path, ink, width, blur, scratch)
        }
    }
}

/** A rivet's head, and the shade under its lower right rim: a crescent, 0.6 dp at its thickest. */
private fun DrawScope.rivet(x: Float, y: Float, dp: Float) {
    val radius = 1.3f * dp
    drawCircle(SourceInk.CREAM.copy(alpha = 0.5f), radius, Offset(x, y))
    val shade = Color.Black.copy(alpha = 0.5f)
    val parts = SourceInk.SHADE_WIDTHS.size
    for (k in 0 until parts) {
        // Each stroke's outer side lies on the rim.
        val width = SourceInk.SHADE_WIDTHS[k] * dp
        val on = radius - width / 2f
        val a0 = (SourceInk.SHADE_FROM + SourceInk.SHADE_SWEEP * k / parts) * GlassMath.DEG
        val a1 = (SourceInk.SHADE_FROM + SourceInk.SHADE_SWEEP * (k + 1) / parts) * GlassMath.DEG
        drawLine(shade, Offset(x + on * cos(a0), y + on * sin(a0)), Offset(x + on * cos(a1), y + on * sin(a1)), width)
    }
}

/**
 * One line of a stamp: a rounded rectangle about ([cx], [cy]), [halfW] by [halfH] to its middle line, turned
 * by [turn] radians, walked clockwise from the left end of its top edge. With a [gap], the top edge, the foot
 * and the left edge are each broken once, no nearer than [margin] to a corner; an edge too short for that
 * stays whole.
 */
private fun Path.stampLine(
    cx: Float, cy: Float, halfW: Float, halfH: Float, corner: Float, turn: Float, gap: Float, margin: Float,
) {
    val r = min(corner, min(halfW, halfH))
    val c = cos(turn)
    val s = sin(turn)
    val quarter = GlassMath.TAU / 4f
    // The corners' middles stand at (+-w, +-h) before the turn; (x, y) turns to (x * c - y * s, x * s + y * c).
    val w = halfW - r
    val h = halfH - r
    moveTo(cx - w * c + halfH * s, cy - w * s - halfH * c)
    stampEdge(cx, cy, c, s, -w, -halfH, w, -halfH, SourceInk.STAMP_GAP_TOP, gap, margin)
    arcChords(cx + w * c + h * s, cy + w * s - h * c, r, turn - quarter, turn, true)
    stampEdge(cx, cy, c, s, halfW, -h, halfW, h, -1f, gap, margin)
    arcChords(cx + w * c - h * s, cy + w * s + h * c, r, turn, turn + quarter, true)
    stampEdge(cx, cy, c, s, w, halfH, -w, halfH, SourceInk.STAMP_GAP_FOOT, gap, margin)
    arcChords(cx - w * c - h * s, cy - w * s + h * c, r, turn + quarter, turn + 2f * quarter, true)
    stampEdge(cx, cy, c, s, -halfW, h, -halfW, -h, SourceInk.STAMP_GAP_LEFT, gap, margin)
    arcChords(cx - w * c + h * s, cy - w * s - h * c, r, turn + 2f * quarter, turn + 3f * quarter, true)
    if (!(gap > 0f)) close()
}

/**
 * A stamp's straight edge from the pen's place (ax, ay) to (bx, by), both before the turn. [gapAt] is where along it
 * the middle of its gap lies, 0..1; below 0 there is none.
 */
private fun Path.stampEdge(
    cx: Float, cy: Float, c: Float, s: Float, ax: Float, ay: Float, bx: Float, by: Float,
    gapAt: Float, gap: Float, margin: Float,
) {
    val run = hypot(bx - ax, by - ay)
    if (gap > 0f && gapAt >= 0f && run >= gap + 2f * margin) {
        val mid = max(gap / 2f + margin, min(run - gap / 2f - margin, gapAt * run))
        val from = (mid - gap / 2f) / run
        val to = (mid + gap / 2f) / run
        val fx = ax + (bx - ax) * from
        val fy = ay + (by - ay) * from
        val tx = ax + (bx - ax) * to
        val ty = ay + (by - ay) * to
        lineTo(cx + fx * c - fy * s, cy + fx * s + fy * c)
        moveTo(cx + tx * c - ty * s, cy + tx * s + ty * c)
    }
    lineTo(cx + bx * c - by * s, cy + bx * s + by * c)
}

/**
 * A circle's arc about ([cx], [cy]) from [from] to [to] radians (y down: a growing angle turns clockwise), in
 * chords of ARC_STEP or less. [join] draws a line to its first point, as a canvas arc does; without it the
 * arc starts a new line.
 */
private fun Path.arcChords(cx: Float, cy: Float, r: Float, from: Float, to: Float, join: Boolean) {
    val steps = max(1, ceil((to - from) / SourceInk.ARC_STEP - 0.001f).toInt())
    for (i in 0..steps) {
        val a = from + (to - from) * i / steps
        val x = cx + r * cos(a)
        val y = cy + r * sin(a)
        if (i == 0 && !join) moveTo(x, y) else lineTo(x, y)
    }
}

/** A canvas quadraticCurveTo as twelve chords: a new line from (x0, y0), bent toward (qx, qy), to (x1, y1). */
private fun Path.bow(x0: Float, y0: Float, qx: Float, qy: Float, x1: Float, y1: Float) {
    moveTo(x0, y0)
    for (i in 1..12) {
        val u = i / 12f
        val v = 1f - u
        lineTo(v * v * x0 + 2f * v * u * qx + u * u * x1, v * v * y0 + 2f * v * u * qy + u * u * y1)
    }
}

/**
 * How far from the middle of a dot of this [radius] a line's square end, [half] its width, has its corners
 * on the rim.
 */
private fun rimAt(radius: Float, half: Float): Float = sqrt(radius * radius - half * half)

/** The point at [u] on a cord's curve: its x ([axis] 0) or its y ([axis] 1). */
private fun cordAt(cord: FloatArray, axis: Int, u: Float): Float {
    val v = 1f - u
    return v * v * v * cord[axis] + 3f * v * v * u * cord[2 + axis] + 3f * v * u * u * cord[4 + axis] +
        u * u * u * cord[6 + axis]
}

private fun DrawScope.sourceWash(box: Rect, ink: Color) {
    drawRect(ink, Offset(box.left, box.top), Size(box.right - box.left, box.bottom - box.top))
}

/** The line in [path], [width] wide, in [ink]. With a [blur], its glow lies under it. */
private fun DrawScope.inkStroke(path: Path, ink: Color, width: Float, blur: Float, scratch: SourceScratch) {
    if (blur > 0f) {
        for (g in 0 until GlassMath.GLOW_LAYERS) {
            drawPath(
                path, ink.copy(alpha = ink.alpha * GlassMath.glowAlpha(width, blur, g)),
                style = scratch.stroke(GlassMath.glowWidth(width, blur, g)),
            )
        }
    }
    drawPath(path, ink, style = scratch.stroke(width))
}

/** The shape in [path], filled. With a [blur], it glows as a line [width] wide along its outline would. */
private fun DrawScope.inkFill(path: Path, ink: Color, width: Float, blur: Float, scratch: SourceScratch) {
    if (blur > 0f) {
        for (g in 0 until GlassMath.GLOW_LAYERS) {
            drawPath(
                path, ink.copy(alpha = ink.alpha * GlassMath.glowAlpha(width, blur, g)),
                style = scratch.stroke(GlassMath.glowWidth(width, blur, g)),
            )
        }
    }
    drawPath(path, ink)
}

/** A straight line the beam writes, round at both ends, its glow under it. */
private fun DrawScope.writtenLine(from: Offset, to: Offset, width: Float, ink: Color, blur: Float) {
    for (g in 0 until GlassMath.GLOW_LAYERS) {
        drawLine(
            ink.copy(alpha = ink.alpha * GlassMath.glowAlpha(width, blur, g)), from, to,
            GlassMath.glowWidth(width, blur, g), StrokeCap.Round,
        )
    }
    drawLine(ink, from, to, width, StrokeCap.Round)
}

/**
 * The mock's strokeRect: a line [width] wide whose middle runs along the given rectangle.
 * Four bars; the top and the foot take the corners.
 */
private fun DrawScope.sourceFrame(left: Float, top: Float, right: Float, bottom: Float, width: Float, ink: Color) {
    if (!(right > left) || !(bottom > top) || !(width > 0f)) return
    val half = width / 2f
    val x0 = left - half
    val y0 = top - half
    val across = right - left + width
    val down = bottom - top + width
    if (across <= 2f * width || down <= 2f * width) {
        // Nothing is left open inside it.
        drawRect(ink, Offset(x0, y0), Size(across, down))
        return
    }
    drawRect(ink, Offset(x0, y0), Size(across, width))
    drawRect(ink, Offset(x0, y0 + down - width), Size(across, width))
    drawRect(ink, Offset(x0, y0 + width), Size(width, down - 2f * width))
    drawRect(ink, Offset(x0 + across - width, y0 + width), Size(width, down - 2f * width))
}

/** The same frame written by the beam: its glow lies under it. */
private fun DrawScope.writtenFrame(
    left: Float, top: Float, right: Float, bottom: Float, width: Float, ink: Color, blur: Float,
) {
    for (g in 0 until GlassMath.GLOW_LAYERS) {
        sourceFrame(
            left, top, right, bottom, GlassMath.glowWidth(width, blur, g),
            ink.copy(alpha = ink.alpha * GlassMath.glowAlpha(width, blur, g)),
        )
    }
    sourceFrame(left, top, right, bottom, width, ink)
}

/**
 * A dot the beam writes. Under it lies its glow: about half the dot's alpha at the rim
 * (less for a dot smaller than the blur), gone [blur] px further out. The halo's brush is
 * kept in [scratch] and moved to the dot.
 */
private fun DrawScope.writtenDot(at: Offset, radius: Float, ink: Color, blur: Float, scratch: SourceScratch) {
    if (!(radius > 0f)) return
    if (blur > 0f) {
        val reach = radius + blur
        val rim = min(0.5f, 2f * radius * radius / (blur * blur))
        val heart = min(1f, rim * reach / blur) * ink.alpha
        val halo = scratch.halo(reach, ink.copy(alpha = 1f))
        translate(at.x, at.y) { drawCircle(halo, reach, Offset.Zero, alpha = heart) }
    }
    drawCircle(ink, radius, at)
}
