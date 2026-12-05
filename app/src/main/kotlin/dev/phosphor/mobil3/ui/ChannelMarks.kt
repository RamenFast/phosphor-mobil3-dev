package dev.phosphor.mobil3.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.min

// LEFT · RIGHT marks (Ben, 2026-12-04: "an option for showing what part of the scope is left
// and what part is right, and please make sure it works for xy and xy45"). An L and an R on
// the scope, each with a short arrow the way its channel's positive side draws. A letter
// stands at the far end of its line, or at the near end with its arrow pointing in, whichever
// keeps it out from under the bar and the dial (see seated).
//
// The places are the engine's own numbers, read from its drawing code:
//   xy    left is horizontal and grows to the right, right is vertical and grows up
//   xy45  left runs up and to the right, right runs up and to the left (mono is vertical)
//   wave  left is the upper trace, right the lower; both grow up
//   ring  left is the inner ring, right the outer; both grow outward
//   spec  one mixed trace: it has no left or right, so it gets no marks
// The beam's quarter turn moves them with the figure, by the renderer's own endpoint map.
// The letters stand upright to the viewer, whichever lock carries the viewer's turn: the room
// pictures of 2026-12-05 showed them lying on their side with the scope locked and the phone
// held sideways, because only the interface lock's turn was read.

internal object ChannelMarks {
    const val KEY = "channel_marks"
    const val DEFAULT = false

    /** The engine's own radius for xy: 0.45 of the shorter side at gain 1. */
    const val XY_RADIUS = 0.45f
    /** The letters stand this far out along that radius. */
    const val REACH = 0.86f
    const val WAVE_LEFT_Y = 0.28f
    const val WAVE_RIGHT_Y = 0.72f
    const val WAVE_INSET = 0.07f
    const val RING_LEFT = 0.24f
    const val RING_RIGHT = 0.36f
    private const val SQRT_HALF = 0.70710677f

    const val LETTER_DP = 12f
    const val DISC_DP = 9.5f
    const val ARROW_FROM_DP = 13f
    const val ARROW_TO_DP = 25f
    const val ARROW_HEAD_DP = 4.5f

    /** One channel's mark in scope pixels, y down: where its letter sits and the way it grows. */
    data class Mark(val left: Boolean, val x: Float, val y: Float, val dx: Float, val dy: Float)

    /** The marks for [engine]'s face on a scope [w] by [h], its beam turned [beamQuadrant] quarter turns. */
    fun marks(engine: Int, beamQuadrant: Int, w: Float, h: Float): List<Mark> {
        if (!(w > 0f) || !(h > 0f)) return emptyList()
        val q = Math.floorMod(beamQuadrant, 4)
        // Odd quadrants are computed in the swapped space, as the renderer computes them.
        val cw = if (q % 2 == 1) h else w
        val ch = if (q % 2 == 1) w else h
        return figure(engine, cw, ch).map { turned(it, q, w, h) }
    }

    private fun figure(engine: Int, w: Float, h: Float): List<Mark> {
        val cx = w / 2f
        val cy = h / 2f
        val base = min(w, h)
        return when (engine) {
            0 -> {
                val r = base * XY_RADIUS * REACH
                listOf(Mark(true, cx + r, cy, 1f, 0f), Mark(false, cx, cy - r, 0f, -1f))
            }
            1 -> {
                val r = base * XY_RADIUS * REACH * SQRT_HALF
                listOf(
                    Mark(true, cx + r, cy - r, SQRT_HALF, -SQRT_HALF),
                    Mark(false, cx - r, cy - r, -SQRT_HALF, -SQRT_HALF),
                )
            }
            6 -> listOf(
                Mark(true, w * WAVE_INSET, h * WAVE_LEFT_Y, 0f, -1f),
                Mark(false, w * WAVE_INSET, h * WAVE_RIGHT_Y, 0f, -1f),
            )
            7 -> listOf(
                Mark(true, cx, cy - base * RING_LEFT, 0f, -1f),
                Mark(false, cx, cy - base * RING_RIGHT, 0f, -1f),
            )
            else -> emptyList()
        }
    }

    /** The renderer's quarter-turn map for a point, and its turn for a direction. */
    private fun turned(m: Mark, q: Int, w: Float, h: Float): Mark = when (q) {
        1 -> Mark(m.left, m.y, h - m.x, m.dy, -m.dx)
        2 -> Mark(m.left, w - m.x, h - m.y, -m.dx, -m.dy)
        3 -> Mark(m.left, w - m.y, m.x, -m.dy, m.dx)
        else -> m
    }

    /**
     * Quarter turns from the display to the viewer. With the interface placement locked the
     * turn is the upright quadrant, with only the scope locked it is the chrome's, and a
     * presentation never carries both.
     */
    fun viewerQuadrant(presentation: RotationDetent.Presentation): Int =
        Math.floorMod(presentation.uprightQuadrant + presentation.chromeQuadrant, 4)

    /** Degrees to turn a letter so it reads upright to a viewer [viewerQuadrant] quarter turns round. */
    fun letterTurn(viewerQuadrant: Int): Float = (-90 * Math.floorMod(viewerQuadrant, 4)).toFloat()

    /** A direction on the display as a viewer [viewerQuadrant] quarter turns round sees it, y down in both. */
    fun toViewer(dx: Float, dy: Float, viewerQuadrant: Int): Pair<Float, Float> =
        when (Math.floorMod(viewerQuadrant, 4)) {
            1 -> -dy to dx
            2 -> -dx to -dy
            3 -> dy to -dx
            else -> dx to dy
        }

    /**
     * Where the letters are seated for the viewer. The bar lies along the viewer's bottom and
     * the zoom dial's figure at the middle of the viewer's right, so a letter whose arrow points
     * to the viewer's right or downward stood under one of them (L in xy: under the dial upright
     * on Ben's phone, under the bar sideways in the room pictures, 2026-12-05). Such a letter
     * takes the other end of its own line, and its arrow points in across the figure. It never
     * leaves its channel's line and the arrow still shows the way the channel grows. Only the
     * two faces whose lines cross the centre have another end to take.
     */
    fun seated(engine: Int, marks: List<Mark>, viewerQuadrant: Int, w: Float, h: Float): List<Mark> {
        if (engine != 0 && engine != 1) return marks
        return marks.map { m ->
            val (vx, vy) = toViewer(m.dx, m.dy, viewerQuadrant)
            val level = vy > -SEAT_EPS && vy < SEAT_EPS
            if (vy >= SEAT_EPS || (level && vx > 0f)) m.copy(x = w - m.x, y = h - m.y) else m
        }
    }

    private const val SEAT_EPS = 0.01f
}

/** Drawn straight over the scope, in the scope's own space, under every piece of chrome. */
@Composable
internal fun ChannelMarksOverlay(state: ScopeUiState, p: Palette, modifier: Modifier = Modifier) {
    if (!state.channelMarks) return
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = with(density) { TextStyle(fontFamily = MonoFace, fontSize = ChannelMarks.LETTER_DP.dp.toSp()) }
    val letters = remember(measurer, style) { listOf(measurer.measure("L", style), measurer.measure("R", style)) }
    val ink = p.ink
    val ground = p.surface
    Canvas(modifier.fillMaxSize()) {
        val d = 1.dp.toPx()
        val raw = ChannelMarks.marks(
            state.modeIndex, state.rotationPresentation.beamQuadrant, size.width, size.height,
        )
        val viewer = ChannelMarks.viewerQuadrant(state.rotationPresentation)
        val marks = ChannelMarks.seated(state.modeIndex, raw, viewer, size.width, size.height)
        val turn = ChannelMarks.letterTurn(viewer)
        for (m in marks) {
            val at = Offset(m.x, m.y)
            val way = Offset(m.dx, m.dy)
            // A small dark seat, so the letter reads with the beam running through it.
            drawCircle(ground.copy(alpha = 0.62f), ChannelMarks.DISC_DP * d, at)
            drawCircle(ink.copy(alpha = 0.30f), ChannelMarks.DISC_DP * d, at, style = Stroke(d))
            val word = letters[if (m.left) 0 else 1]
            rotate(turn, at) {
                drawText(
                    word, ink.copy(alpha = 0.90f),
                    Offset(at.x - word.size.width / 2f, at.y - word.size.height / 2f),
                )
            }
            // The arrow: the way this channel's positive side draws.
            val tip = at + way * (ChannelMarks.ARROW_TO_DP * d)
            val side = Offset(-way.y, way.x)
            val back = tip - way * (ChannelMarks.ARROW_HEAD_DP * d)
            val wing = side * (ChannelMarks.ARROW_HEAD_DP * 0.7f * d)
            val line = ink.copy(alpha = 0.72f)
            drawLine(line, at + way * (ChannelMarks.ARROW_FROM_DP * d), tip, 1.4f * d, StrokeCap.Round)
            drawLine(line, tip, back + wing, 1.4f * d, StrokeCap.Round)
            drawLine(line, tip, back - wing, 1.4f * d, StrokeCap.Round)
        }
    }
}
