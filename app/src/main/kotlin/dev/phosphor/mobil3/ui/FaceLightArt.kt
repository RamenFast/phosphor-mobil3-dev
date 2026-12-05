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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The FACE & LIGHT room's drawings: a port of the design mock's pane(), cell(), chip(),
// swatch() and tvRoom(). Drawing only. Every word in the room is the caller's, and so are
// the layout, the state and the finger. Boxes are px in the DrawScope's own space; the
// mock's dp numbers are multiplied by the density.
//
// Etched = still cream hairlines. Written = the beam's colour with a glow. A canvas
// shadowBlur is drawn as GlassStone.kt draws it: one wider, fainter pass under a line,
// and a halo round a dot (DoorKeyArt.kt).
//
// A frame is four bars that meet without overlapping, not a stroked rectangle: the same
// line, square at its corners, and no Stroke made each frame. A waiting slot's dashes are
// walked by hand for the same reason.

/** What the room's drawings read each frame. */
internal class RoomSignal(
    val t: Float,        // seconds on the bar's clock
    val sig: Float,      // seconds of sound so far (the mock's s.sig)
    val env: Float,      // 0..1 (the mock's s.env)
    val live: Boolean,   // a source feeds the beam (the mock's s.src)
    val lit: Float,      // 0..1 (the mock's lit)
    val beam: Color,     // the beam's colour now (the mock's beam / beamA)
)

/** Reusable paths and arrays so a 120 Hz draw allocates little. The caller remembers one per cell. */
internal class RoomScratch {
    /** The line being written: a tube's figure, a swatch's wave. */
    val trace = Path()

    /** A tube's glass: its figure is clipped to it. */
    val glass = Path()
    val figure = FloatArray(2 * (DoorFigure.STEPS + 1))

    private val strokeWidths = FloatArray(STROKES) { -1f }
    private val strokes = arrayOfNulls<Stroke>(STROKES)
    private var strokeNext = 0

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

    private companion object {
        // A cell asks for eight: the line and its three glow strokes, lit and unlit.
        const val STROKES = 16
    }
}

private object RoomInk {
    val CREAM = Color(0xFFECE2CD)
    val TINT = Color(0xFF0F0D15)

    // The hue rule's stops: 0, 60, ... 360 degrees at full saturation and value.
    val HUES = listOf(
        Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00), Color(0xFF00FFFF),
        Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
    )

    // A die's five pips, in the die's own half-widths.
    val PIP_X = floatArrayOf(-0.5f, 0.5f, 0f, -0.5f, 0.5f)
    val PIP_Y = floatArrayOf(-0.5f, -0.5f, 0f, 0.5f, 0.5f)

    /** The canvas shadowBlur of everything the beam writes in the room, in dp. */
    const val BLUR = 7f

    /** How often the colour die's pips change colour, in seconds. */
    const val PIP_TURN = 1.2f
}

/**
 * pane(): the tint over the scope ([tint] is its alpha, the mock's 0.6), the beam's light under the top edge,
 * the hairline, the lit top edge, the grab line. No blur.
 */
internal fun DrawScope.drawRoomPane(s: RoomSignal, tint: Float) {
    val dp = 1.dp.toPx()
    val w = size.width
    val h = size.height
    val lit = GlassMath.clamp(s.lit)
    drawRect(RoomInk.TINT.copy(alpha = GlassMath.clamp(tint)))
    drawRect(
        Brush.verticalGradient(
            0f to s.beam.copy(alpha = 0.1f + 0.1f * lit), 0.3f to s.beam.copy(alpha = 0.025f),
            1f to s.beam.copy(alpha = 0f),
            startY = 0f, endY = h,
        ),
    )
    outline(0.5f * dp, 0.5f * dp, w - 0.5f * dp, h - 0.5f * dp, dp, RoomInk.CREAM.copy(alpha = 0.5f))
    drawRect(s.beam.copy(alpha = 0.45f + 0.45f * lit), Offset(0f, 0f), Size(w, 1.3f * dp))
    drawRect(RoomInk.CREAM.copy(alpha = 0.5f), Offset(w / 2f - 18f * dp, 6f * dp), Size(36f * dp, 3f * dp))
}

/**
 * tvRoom 780-790 for a face cell, without its word: ground, flash, the small tube showing [face]
 * (0..4, DoorFigure's order), the strike when banned, the frame.
 */
internal fun DrawScope.drawFaceTube(
    box: Rect, face: Int, s: RoomSignal, active: Boolean, banned: Boolean, banEditing: Boolean, wide: Boolean,
    flash: Float, scratch: RoomScratch,
) {
    val dp = 1.dp.toPx()
    fill(box, Color.Black.copy(alpha = 0.55f))
    if (flash > 0f) fill(box, s.beam.copy(alpha = GlassMath.clamp(0.22f * flash)))

    // A small tube, showing this face on the sound that is playing now. Sideways it
    // stands at the cell's right end and the word takes the left.
    val points = scratch.figure
    DoorFigure.fill(face, s.sig, min(1f, 0.5f + 0.6f * s.env) * (if (s.live) 1f else 0.04f), points)
    val cx = if (wide) box.right - 18f * dp else (box.left + box.right) / 2f
    val cy = (box.top + box.bottom) / 2f
    val rx = if (wide) 13f * dp else (box.right - box.left) / 2f - 5f * dp
    val ry = (box.bottom - box.top) / 2f - 5f * dp
    val wire = scratch.trace
    wire.rewind()
    for (i in 0..DoorFigure.STEPS) {
        val x = cx + points[2 * i] * rx
        val y = cy + points[2 * i + 1] * ry
        if (i == 0) wire.moveTo(x, y) else wire.lineTo(x, y)
    }
    val glass = scratch.glass
    glass.rewind()
    glass.moveTo(box.left + dp, box.top + dp)
    glass.lineTo(box.right - dp, box.top + dp)
    glass.lineTo(box.right - dp, box.bottom - dp)
    glass.lineTo(box.left + dp, box.bottom - dp)
    glass.close()
    val ink = if (banned) 0.14f else if (active) 1f else 0.6f
    val width = (if (active) 1.3f else 1f) * dp
    val blur = (if (active) 6f else 2.5f) * dp
    clipPath(glass) {
        for (g in 0 until GlassMath.GLOW_LAYERS) {
            drawPath(
                wire, s.beam.copy(alpha = ink * GlassMath.glowAlpha(width, blur, g)),
                style = scratch.stroke(GlassMath.glowWidth(width, blur, g)),
            )
        }
        drawPath(wire, s.beam.copy(alpha = ink), style = scratch.stroke(width))
    }
    if (banned) {
        drawLine(
            RoomInk.CREAM.copy(alpha = 0.55f), Offset(box.left + 6f * dp, box.bottom - 6f * dp),
            Offset(box.right - 6f * dp, box.top + 6f * dp), dp, StrokeCap.Round,
        )
    }
    cellFrame(box, active, s.beam, if (banEditing) 0.6f else 0.3f, dp)
}

/**
 * tvRoom 759-767 + 780-781 + 788-790 for `dice` ([colours] false) and `ldice` ([colours] true), without the
 * word. [presets] are the nine preset colours.
 */
internal fun DrawScope.drawDieCell(
    box: Rect, colours: Boolean, armed: Boolean, wide: Boolean, s: RoomSignal, presets: List<Color>, flash: Float,
) {
    val dp = 1.dp.toPx()
    fill(box, Color.Black.copy(alpha = 0.55f))
    if (flash > 0f) fill(box, s.beam.copy(alpha = GlassMath.clamp(0.22f * flash)))

    // The face die wears the beam; the colour die has a pip of every colour. Sideways the
    // face die stands at the cell's right end, beside its word.
    val cx = if (wide && !colours) box.right - 16f * dp else (box.left + box.right) / 2f
    val cy = (box.top + box.bottom) / 2f
    val r = min(9.5f * dp, (box.bottom - box.top) * 0.3f)
    val pip = max(1.3f * dp, r * 0.16f)
    val written = s.beam.copy(alpha = 0.9f)
    if (colours) {
        outline(cx - r, cy - r, cx + r, cy + r, 1.2f * dp, RoomInk.CREAM.copy(alpha = if (armed) 0.95f else 0.7f))
    } else {
        beamOutline(cx - r, cy - r, cx + r, cy + r, 1.2f * dp, written, RoomInk.BLUR * dp)
    }
    val turn = floor(s.t / RoomInk.PIP_TURN).toInt()
    for (j in 0..4) {
        val at = Offset(cx + RoomInk.PIP_X[j] * r, cy + RoomInk.PIP_Y[j] * r)
        if (!colours) {
            beamDot(at, pip, written, RoomInk.BLUR * dp)
        } else if (presets.isNotEmpty()) {
            beamDot(at, pip, presets[Math.floorMod(2 * j + turn, presets.size)].copy(alpha = 1f), 3f * dp)
        }
    }
    cellFrame(box, armed, s.beam, 0.3f, dp)
}

/**
 * swatch() 745-753 in its unnamed form, at every width (the mock names a cell wider than 100 dp; the room
 * does not). [index] is the preset's number (it offsets the wave).
 */
internal fun DrawScope.drawSwatch(
    box: Rect, index: Int, colour: Color, active: Boolean, s: RoomSignal, flash: Float, scratch: RoomScratch,
) {
    val dp = 1.dp.toPx()
    fill(box, Color.Black.copy(alpha = 0.5f))
    fill(box, colour.copy(alpha = GlassMath.clamp((if (active) 0.2f else 0.07f) + 0.2f * flash)))
    outline(
        box.left + 0.5f * dp, box.top + 0.5f * dp, box.right - 0.5f * dp, box.bottom - 0.5f * dp,
        (if (active) 1.6f else 1f) * dp, colour.copy(alpha = if (active) 1f else 0.45f),
    )

    // A line of the live signal, in the preset's own colour.
    val xa = box.left + 7f * dp
    val xb = box.right - 7f * dp
    val my = (box.top + box.bottom) / 2f
    val swing = min(6f * dp, (box.bottom - box.top) * 0.2f) * (0.25f + 0.75f * s.env)
    val wire = scratch.trace
    wire.rewind()
    for (j in 0..16) {
        val u = j / 16f
        val y = my + sin(u * 9f + s.sig * 5f + index) * swing * sin(u * GlassMath.TAU / 2f)
        if (j == 0) wire.moveTo(xa, y) else wire.lineTo(xa + (xb - xa) * u, y)
    }
    val width = 1.2f * dp
    val blur = (if (active) 6f else 3f) * dp
    for (g in 0 until GlassMath.GLOW_LAYERS) {
        drawPath(
            wire, colour.copy(alpha = GlassMath.glowAlpha(width, blur, g)),
            style = scratch.stroke(GlassMath.glowWidth(width, blur, g)),
        )
    }
    drawPath(wire, colour.copy(alpha = 1f), style = scratch.stroke(width))
}

/** tvRoom 795-800: a slot of the user's own colour; one beyond the count waits, dashed. */
internal fun DrawScope.drawColourSlot(box: Rect, colour: Color, used: Boolean, selected: Boolean, flash: Float) {
    val dp = 1.dp.toPx()
    fill(box, Color.Black.copy(alpha = 0.5f))
    drawRect(
        colour.copy(alpha = if (used) 0.9f else 0.2f), Offset(box.left + 3f * dp, box.top + 3f * dp),
        Size(box.right - box.left - 6f * dp, box.bottom - box.top - 6f * dp),
    )
    if (flash > 0f) fill(box, Color.White.copy(alpha = GlassMath.clamp(0.3f * flash)))
    val ink = RoomInk.CREAM.copy(alpha = if (selected) 0.96f else if (used) 0.45f else 0.22f)
    val width = (if (selected) 1.6f else 1f) * dp
    val left = box.left + 0.5f * dp
    val top = box.top + 0.5f * dp
    val right = box.right - 0.5f * dp
    val bottom = box.bottom - 0.5f * dp
    if (used) outline(left, top, right, bottom, width, ink)
    else dashedOutline(left, top, right, bottom, width, 3f * dp, ink)
}

/** cell() 731-735 ([chip] false) or chip() 738-742 ([chip] true), without the word. */
internal fun DrawScope.drawRoomKey(box: Rect, active: Boolean, s: RoomSignal, flash: Float, chip: Boolean = false) {
    val dp = 1.dp.toPx()
    if (active) fill(box, s.beam.copy(alpha = if (chip) 0.12f else 0.14f))
    if (flash > 0f) fill(box, s.beam.copy(alpha = GlassMath.clamp(0.2f * flash)))
    val left = box.left + 0.5f * dp
    val top = box.top + 0.5f * dp
    val right = box.right - 0.5f * dp
    val bottom = box.bottom - 0.5f * dp
    if (active) beamOutline(left, top, right, bottom, dp, s.beam.copy(alpha = 0.9f), RoomInk.BLUR * dp)
    else outline(left, top, right, bottom, dp, RoomInk.CREAM.copy(alpha = 0.3f))
}

/**
 * tvRoom 802-810: saturation across, value down, for [hue] in degrees; the ring marks ([sat], [value]).
 * [alpha] is the mock's 1 or 0.6.
 */
internal fun DrawScope.drawSvSquare(box: Rect, hue: Float, sat: Float, value: Float, alpha: Float) {
    val dp = 1.dp.toPx()
    val a = GlassMath.clamp(alpha)
    val at = Offset(box.left, box.top)
    val area = Size(box.right - box.left, box.bottom - box.top)
    drawRect(hsv(hue, 1f, 1f).copy(alpha = a), at, area)
    drawRect(
        Brush.horizontalGradient(
            listOf(Color.White.copy(alpha = a), Color.White.copy(alpha = 0f)), startX = box.left, endX = box.right,
        ),
        at, area,
    )
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0f), Color.Black.copy(alpha = a)), startY = box.top, endY = box.bottom,
        ),
        at, area,
    )
    outline(
        box.left + 0.5f * dp, box.top + 0.5f * dp, box.right - 0.5f * dp, box.bottom - 0.5f * dp,
        dp, RoomInk.CREAM.copy(alpha = 0.4f * a),
    )
    val ring = Offset(
        box.left + GlassMath.clamp(sat) * area.width, box.top + (1f - GlassMath.clamp(value)) * area.height,
    )
    drawCircle(Color.Black.copy(alpha = a), 5f * dp, ring, style = Stroke(3f * dp))
    drawCircle(Color.White.copy(alpha = a), 5f * dp, ring, style = Stroke(1.5f * dp))
}

/** tvRoom 811-816: the hue rule and its marker. */
internal fun DrawScope.drawHueRule(box: Rect, hue: Float, alpha: Float) {
    val dp = 1.dp.toPx()
    val a = GlassMath.clamp(alpha)
    val w = box.right - box.left
    val h = box.bottom - box.top
    val stops = if (a >= 1f) RoomInk.HUES else List(RoomInk.HUES.size) { RoomInk.HUES[it].copy(alpha = a) }
    drawRect(
        Brush.horizontalGradient(stops, startX = box.left, endX = box.right), Offset(box.left, box.top), Size(w, h),
    )
    outline(
        box.left + 0.5f * dp, box.top + 0.5f * dp, box.right - 0.5f * dp, box.bottom - 0.5f * dp,
        dp, RoomInk.CREAM.copy(alpha = 0.4f * a),
    )
    val px = box.left + GlassMath.clamp(hue / 360f) * w
    drawRect(Color.White.copy(alpha = a), Offset(px - 1.5f * dp, box.top - 2f * dp), Size(3f * dp, h + 4f * dp))
    outline(px - 2f * dp, box.top - 2.5f * dp, px + 2f * dp, box.bottom + 2.5f * dp, dp, Color.Black.copy(alpha = a))
}

/**
 * tvRoom 818-823 without its two words: the rail from box.left + 26 dp to box.right - 40 dp, written up to [u]
 * (0..1), and its dot. [alpha] is the mock's 1 or 0.35.
 */
internal fun DrawScope.drawLegRule(box: Rect, u: Float, s: RoomSignal, alpha: Float) {
    val dp = 1.dp.toPx()
    val a = GlassMath.clamp(alpha)
    val xa = box.left + 26f * dp
    val xb = box.right - 40f * dp
    val my = (box.top + box.bottom) / 2f
    val px = xa + (xb - xa) * GlassMath.clamp(u)
    drawLine(RoomInk.CREAM.copy(alpha = 0.3f * a), Offset(xa, my), Offset(xb, my), dp, StrokeCap.Round)
    val ink = s.beam.copy(alpha = 0.9f * a)
    val width = 1.4f * dp
    val blur = RoomInk.BLUR * dp
    for (g in 0 until GlassMath.GLOW_LAYERS) {
        drawLine(
            ink.copy(alpha = ink.alpha * GlassMath.glowAlpha(width, blur, g)), Offset(xa, my), Offset(px, my),
            GlassMath.glowWidth(width, blur, g), StrokeCap.Round,
        )
    }
    drawLine(ink, Offset(xa, my), Offset(px, my), width, StrokeCap.Round)
    beamDot(Offset(px, my), 4f * dp, ink, blur)
}

private fun DrawScope.fill(box: Rect, ink: Color) {
    drawRect(ink, Offset(box.left, box.top), Size(box.right - box.left, box.bottom - box.top))
}

/** The frame of a tube or a die: written by the beam when it is the one in use, etched at [rest] otherwise. */
private fun DrawScope.cellFrame(box: Rect, lit: Boolean, beam: Color, rest: Float, dp: Float) {
    val left = box.left + 0.5f * dp
    val top = box.top + 0.5f * dp
    val right = box.right - 0.5f * dp
    val bottom = box.bottom - 0.5f * dp
    if (lit) beamOutline(left, top, right, bottom, 1.4f * dp, beam.copy(alpha = 1f), RoomInk.BLUR * dp)
    else outline(left, top, right, bottom, dp, RoomInk.CREAM.copy(alpha = rest))
}

/**
 * The mock's strokeRect: a line [width] wide whose middle runs along the given rectangle.
 * Four bars; the top and the foot take the corners.
 */
private fun DrawScope.outline(left: Float, top: Float, right: Float, bottom: Float, width: Float, ink: Color) {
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
private fun DrawScope.beamOutline(
    left: Float, top: Float, right: Float, bottom: Float, width: Float, ink: Color, blur: Float,
) {
    for (g in 0 until GlassMath.GLOW_LAYERS) {
        outline(
            left, top, right, bottom, GlassMath.glowWidth(width, blur, g),
            ink.copy(alpha = ink.alpha * GlassMath.glowAlpha(width, blur, g)),
        )
    }
    outline(left, top, right, bottom, width, ink)
}

/**
 * The same frame in dashes, [dash] on and [dash] off, running clockwise from the top-left
 * corner as the mock's setLineDash does. Each dash is its own short line.
 */
private fun DrawScope.dashedOutline(
    left: Float, top: Float, right: Float, bottom: Float, width: Float, dash: Float, ink: Color,
) {
    if (!(right > left) || !(bottom > top) || !(dash > 0f)) return
    val period = 2f * dash
    var run = 0f
    for (side in 0..3) {
        val len = if (side % 2 == 0) right - left else bottom - top
        val ax = if (side == 0 || side == 3) left else right
        val ay = if (side < 2) top else bottom
        val dx = if (side == 0) 1f else if (side == 2) -1f else 0f
        val dy = if (side == 1) 1f else if (side == 3) -1f else 0f
        var k = floor(run / period)
        while (k * period < run + len) {
            val from = max(k * period, run) - run
            val to = min(k * period + dash, run + len) - run
            if (to > from) {
                drawLine(
                    ink, Offset(ax + dx * from, ay + dy * from), Offset(ax + dx * to, ay + dy * to),
                    width, StrokeCap.Round,
                )
            }
            k += 1f
        }
        run += len
    }
}

/**
 * A dot the beam writes. Under it lies its glow: about half the dot's alpha at the rim
 * (less for a dot smaller than the blur), gone [blur] px further out.
 */
private fun DrawScope.beamDot(at: Offset, radius: Float, ink: Color, blur: Float) {
    if (!(radius > 0f)) return
    val reach = radius + blur
    val rim = min(0.5f, 2f * radius * radius / (blur * blur))
    val heart = min(1f, rim * reach / blur) * ink.alpha
    drawCircle(Brush.radialGradient(listOf(ink.copy(alpha = heart), ink.copy(alpha = 0f)), at, reach), reach, at)
    drawCircle(ink, radius, at)
}

/** The mock's hsv(): [hue] in degrees, [sat] and [value] 0..1. */
private fun hsv(hue: Float, sat: Float, value: Float): Color {
    val turn = hue / 60f
    return Color(
        red = hsvChannel(5f + turn, sat, value),
        green = hsvChannel(3f + turn, sat, value),
        blue = hsvChannel(1f + turn, sat, value),
    )
}

private fun hsvChannel(at: Float, sat: Float, value: Float): Float {
    val q = ((at % 6f) + 6f) % 6f
    return GlassMath.clamp(value - value * sat * max(0f, min(min(q, 4f - q), 1f)))
}
