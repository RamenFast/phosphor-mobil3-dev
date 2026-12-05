package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The zoom dial: one live wire at the chrome's right edge, there while a finger zooms or
// rests on the scope, and beside a bar a tap called up. No ground plate, so the scope stays whole behind it. Its scale is a
// straight log tape: the value at the pointer is the zoom, larger values wait below.
// The wire leans with the music's level and a pulse runs out along the ticks on each
// beat; every stroke is the beam's own colour at some heat. One dial for the one-finger
// drag and the pinch, the same wire upright and on its side. All of its numbers live in
// ZoomDialMath and DialSignal so a JVM test can hold them. Lengths there are in dp.

internal object ZoomDialMath {
    /** Tape travel per natural-log unit of zoom. A doubling is 44 dp anywhere on it. */
    const val DP_PER_LN = 64f
    /** The tape shows this far either side of the pointer, fading toward both ends. */
    const val HALF_SPAN_DP = 150f
    const val HIDE_AFTER_MS = 600L

    /** Up while a finger zooms or rests on the scope, and beside a bar that a tap called up. */
    fun up(zoomVisible: Boolean, rides: Boolean): Boolean = zoomVisible || rides

    /**
     * The dial rides with the bar a tap called up and leaves with it. A bar that never
     * leaves would keep it lit for good, and a room or a sheet has the glass to itself.
     */
    fun rides(barShown: Boolean, barAlways: Boolean, covered: Boolean): Boolean =
        barShown && !barAlways && !covered

    /**
     * The figure reads the measured zoom unless a finger is setting it. A finger resting
     * under auto-gain is not setting it, so it watches the zoom move.
     */
    fun follows(held: Boolean, autoGain: Boolean): Boolean = !held || autoGain
    const val FIGURE_DP = 22f
    const val LABEL_DP = 9f
    const val POINTER_DP = 20f
    /** The wire stands this far in from the glass edge. */
    const val EDGE_DP = 9f
    /** The most the music can lean the wire, on top of the 1 dp it always stands off. */
    const val SWAY_DP = 4.5f
    const val PULSE_DP_PER_S = 420f
    const val PULSE_WIDTH_DP = 14f

    data class Mark(val value: Float, val label: String? = null) {
        val home: Boolean get() = value == 1f
    }

    val marks: List<Mark> = listOf(
        Mark(0.1f, "0.1"), Mark(0.15f), Mark(0.2f), Mark(0.25f), Mark(0.3f), Mark(0.35f),
        Mark(0.4f), Mark(0.45f), Mark(0.5f, "0.5"),
        Mark(0.6f), Mark(0.7f), Mark(0.8f), Mark(0.9f), Mark(1f, "1"),
        Mark(1.25f), Mark(1.5f), Mark(1.75f), Mark(2f, "2"),
        Mark(2.5f), Mark(3f), Mark(3.5f), Mark(4f), Mark(4.5f), Mark(5f, "5"),
        Mark(6f), Mark(7f), Mark(8f), Mark(9f), Mark(10f, "10"),
        Mark(12.5f), Mark(15f), Mark(17.5f), Mark(20f), Mark(22.5f), Mark(25f, "25"),
    )

    /**
     * Where a scale value sits when the zoom is [gain]: 0 at the pointer, positive below
     * it. Zooming in lowers every offset, so the tape rolls up with the finger.
     */
    fun offset(value: Float, gain: Float): Float = DP_PER_LN * (ln(value) - ln(gain))

    /** 150 dp either side of the pointer, less on a short frame. */
    fun halfSpan(frameHeightDp: Float): Float = min(HALF_SPAN_DP, 0.42f * frameHeightDp)

    /** The fade toward both ends: 1 at the pointer, 0 at [span] and past it. */
    fun fall(distance: Float, span: Float): Float {
        val d = abs(distance)
        if (span <= 0f || d >= span) return 0f
        val c = cos(d / span * Math.PI / 2.0).toFloat()
        return c * c
    }

    /** The wire's own motion, -1 to 1, along its length [u] at time [t] seconds. */
    fun wave(u: Float, t: Float): Float =
        sin(u * 9f + t * 7f) * 0.6f + sin(u * 23f - t * 13f) * 0.3f + sin(u * 51f + t * 29f) * 0.1f

    /**
     * How far left of its post the wire stands at [offset] from the pointer. Always 1 at
     * the pointer, so the pointer has a still place to sit; never more than 1 + SWAY_DP.
     */
    fun lean(offset: Float, t: Float, level: Float, span: Float): Float {
        val d = abs(offset)
        val swing = 0.5f + 0.5f * wave(offset / 60f, t)
        return 1f + SWAY_DP * level.coerceIn(0f, 1f) * fall(d, span) * swing * min(1f, d / 10f)
    }

    /** The beat's pulse at [distance] from the pointer, [age] seconds after the beat. */
    fun pulse(distance: Float, age: Float, env: Float): Float {
        val x = (abs(distance) - age * PULSE_DP_PER_S) / PULSE_WIDTH_DP
        return exp(-x * x) * env
    }

    fun tickLength(mark: Mark): Float = when {
        mark.home -> 14f
        mark.label != null -> 12f
        else -> 7f
    }

    fun tickAlpha(labelled: Boolean, fall: Float, level: Float, pulse: Float): Float =
        min(1f, (if (labelled) 0.78f else 0.44f) * fall * (0.82f + 0.18f * level) + 0.6f * pulse * fall)

    /** A tape figure shows once it is clear of the big figure's row. */
    fun labelShows(distance: Float): Boolean = abs(distance) > FIGURE_DP * 0.5f + 7f

    fun figures(gain: Float): String =
        String.format(Locale.ROOT, if (gain < 10f) "%.2f×" else "%.1f×", gain)

    /** The beam's colour, hotter: every channel moved [heat] of the way to full. */
    fun hot(beam: Color, heat: Float): Color = Color(
        red = beam.red + (1f - beam.red) * heat,
        green = beam.green + (1f - beam.green) * heat,
        blue = beam.blue + (1f - beam.blue) * heat,
        alpha = beam.alpha,
    )
}

/**
 * The music as the dial hears it. Fed once a frame with the loudest frame energy since
 * the last feed. [level] rides between REST and 1 against the track's own recent loudest,
 * so a quiet track still moves the wire; a jump over the running average is a beat.
 */
internal class DialSignal {
    var level: Float = REST
        private set
    /** Seconds since the last beat. */
    var age: Float = 10f
        private set
    var time: Float = 0f
        private set
    val env: Float get() = exp(-age / BEAT_FADE_S)

    /** The sound against its own recent loudest, 0..1: [level] without the wire's rest. */
    var swell: Float = 0f
        private set

    /** How far over its bar the last beat rose: 1 just cleared it, 2 doubled it. */
    var hit: Float = 0f
        private set

    private var fast = 0f
    private var slow = 0f
    private var loudest = FLOOR

    fun step(read: Float, dt: Float) {
        val x = if (read.isFinite()) read.coerceIn(0f, 4f) else 0f
        val step = dt.coerceIn(0f, 0.1f)
        time += step
        age += step
        fast = max(x, fast * exp(-step / FAST_S))
        loudest = max(max(fast, loudest * exp(-step / LOUDEST_S)), FLOOR)
        swell = (fast / loudest).coerceIn(0f, 1f)
        level = REST + (1f - REST) * swell
        val bar = slow * BEAT_RATIO + BEAT_MARGIN
        if (x > bar && age >= BEAT_GAP_S) {
            age = 0f
            hit = x / bar
            // The same loudness again is not a new beat: the next one has to rise over this
            // one, or wait until the average has fallen back.
            slow = max(slow, x / BEAT_RATIO)
        }
        slow += (fast - slow) * (1f - exp(-step / SLOW_S))
    }

    companion object {
        const val REST = 0.22f
        const val FLOOR = 0.02f
        const val FAST_S = 0.12f
        const val SLOW_S = 0.4f
        const val LOUDEST_S = 4f
        const val BEAT_RATIO = 1.4f
        const val BEAT_MARGIN = 0.01f
        const val BEAT_GAP_S = 0.2f
        const val BEAT_FADE_S = 0.1f
    }
}

@Composable
fun ZoomDial(
    ribbon: RibbonState,
    p: Palette,
    level: () -> Float,
    modifier: Modifier = Modifier,
    rides: Boolean = false,
) {
    val reduced = LocalReducedMotion.current
    val up = ZoomDialMath.up(ribbon.zoomVisible, rides)
    val upNow = rememberUpdatedState(up)
    val shown = animateFloatAsState(
        targetValue = if (up) 1f else 0f,
        // The console's own two speeds, so the dial and the bar a tap calls move as one.
        animationSpec = if (up) motionSpec(reduced, Motion.summon) else motionSpec(reduced, Motion.settle),
        label = "zoomDial",
    )
    // It leaves 0.6 s after zooming fingers lift, never while one is still down. After a
    // tap it waits only for the bar's answer.
    LaunchedEffect(ribbon.zoomHeld, ribbon.zoomTouchMs) {
        if (ribbon.zoomVisible && !ribbon.zoomHeld) {
            delay(ribbon.zoomPauseMs)
            ribbon.zoomVisible = false
        }
    }
    val composed by remember { derivedStateOf { upNow.value || shown.value > 0f } }
    if (!composed) return

    // The music is read only while the dial is up. Reduced motion holds the wire still.
    val signal = remember { DialSignal() }
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        level() // What piled up while the dial was away is not this moment's music.
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                signal.step(level(), if (last == 0L) 0f else (now - last) / 1e9f)
                last = now
                frame.longValue = now
            }
        }
    }

    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val safe = WindowInsets.safeDrawing
    // The chrome's right edge can be the phone's top (camera) or bottom (system bar).
    val rightInset = ChromeInsetPolicy.rotatedInsets(
        listOf(
            safe.getLeft(density, direction), safe.getTop(density),
            safe.getRight(density, direction), safe.getBottom(density),
        ),
        LocalChromeInsetQuadrant.current,
    )[2].toFloat()
    val measurer = rememberTextMeasurer()
    val beam = p.liveAccent
    val glow = ZoomDialMath.hot(beam, 0.45f)
    val labelInk = ZoomDialMath.hot(beam, 0.85f)
    val figureInk = ZoomDialMath.hot(beam, 0.94f)
    val labelStyle = with(density) { TextStyle(fontFamily = MonoFace, fontSize = ZoomDialMath.LABEL_DP.dp.toSp()) }
    val figureStyle = with(density) { TextStyle(fontFamily = MonoFace, fontSize = ZoomDialMath.FIGURE_DP.dp.toSp()) }
    val labels = remember(measurer, labelStyle) {
        ZoomDialMath.marks.mapNotNull { it.label }.associateWith { measurer.measure(it, labelStyle) }
    }
    val wire = remember { Path() }

    Canvas(modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
        frame.longValue // Read here so each frame of the music redraws, with no recomposition.
        val dp = 1.dp.toPx()
        val gain = ribbon.zoom
        val loud = signal.level
        val t = signal.time
        val span = ZoomDialMath.halfSpan(size.height / dp)
        val edge = size.width - rightInset
        val post = edge - ZoomDialMath.EDGE_DP * dp
        val cy = size.height / 2f
        fun wireX(offset: Float) = post - ZoomDialMath.lean(offset, t, loud, span) * dp

        // The wire: a soft pass under a sharp one, fading out toward both ends.
        wire.rewind()
        var o = -span
        wire.moveTo(wireX(o), cy + o * dp)
        while (o < span) {
            o = min(span, o + 2f)
            wire.lineTo(wireX(o), cy + o * dp)
        }
        val clear = beam.copy(alpha = 0f)
        for ((width, alpha) in listOf(3.2f to 0.16f, 1f to 0.85f)) {
            drawPath(
                wire,
                Brush.verticalGradient(
                    0f to clear, 0.5f to beam.copy(alpha = alpha * (0.6f + 0.4f * loud)), 1f to clear,
                    startY = cy - span * dp, endY = cy + span * dp,
                ),
                style = Stroke(width * dp),
            )
        }

        // The tape: ticks hang off the wire, the beat runs out along them.
        for (mark in ZoomDialMath.marks) {
            val off = ZoomDialMath.offset(mark.value, gain)
            val d = abs(off)
            if (d > span || d < 3f) continue // Past the fade, or in the pointer's own row.
            val fall = ZoomDialMath.fall(d, span)
            val pulse = ZoomDialMath.pulse(d, signal.age, signal.env)
            val alpha = ZoomDialMath.tickAlpha(mark.label != null, fall, loud, pulse)
            if (alpha < 0.02f) continue
            val length = (ZoomDialMath.tickLength(mark) + 5f * pulse) * dp
            val x = wireX(off)
            val y = cy + off * dp
            drawLine(
                (if (mark.home) glow else beam).copy(alpha = alpha),
                Offset(x, y), Offset(x - length, y), (if (mark.home) 1.5f else 1f) * dp,
            )
            val laid = labels[mark.label] ?: continue
            if (!ZoomDialMath.labelShows(d)) continue
            drawText(
                laid, color = labelInk, alpha = 0.6f * min(1f, alpha * 1.4f),
                topLeft = Offset(x - length - 4f * dp - laid.size.width, y - laid.size.height / 2f),
            )
        }

        // The pointer: a hot spot on the wire, a bright tick, a mark at the glass edge.
        val px = post - dp
        val reach = ZoomDialMath.POINTER_DP * dp
        val halo = (9f + 5f * loud) * dp
        drawCircle(
            Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), glow.copy(alpha = 0f)), Offset(px, cy), halo),
            halo, Offset(px, cy),
        )
        drawLine(glow.copy(alpha = 0.22f), Offset(px, cy), Offset(px - reach, cy), 4.5f * dp)
        drawLine(glow, Offset(px, cy), Offset(px - reach, cy), 2f * dp)
        val tip = Path().apply {
            moveTo(edge, cy - 5f * dp)
            lineTo(edge - 7f * dp, cy)
            lineTo(edge, cy + 5f * dp)
            close()
        }
        drawPath(tip, glow)

        // The figure, right-aligned on the pointer's row.
        val number = measurer.measure(ZoomDialMath.figures(gain), figureStyle)
        drawText(
            number, color = figureInk,
            topLeft = Offset(post - reach - 6f * dp - number.size.width, cy - number.size.height / 2f),
        )
    }
}
