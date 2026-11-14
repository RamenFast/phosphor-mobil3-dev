package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.phosphor.mobil3.ZoomRange
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sin

// The zoom dial: a half oval that comes in from the chrome's right edge while a zoom
// gesture runs. Its scale is a tape: the value under the pointer is the zoom, the ticks
// bunch toward both ends so the next figures stay in view. One dial for the one-finger
// drag and the pinch. All of its numbers live in ZoomDialMath so a JVM test can hold them.

internal object ZoomDialMath {
    /** The whole range, MIN to MAX, spans this many degrees of the oval's own angle. */
    const val SWEEP_DEG = 300f
    /** Ticks are drawn this far either side of the pointer. */
    const val VISIBLE_DEG = 88f
    /** The inner arcs and the spokes stay open this far either side of the pointer line. */
    const val GAP_DEG = 15f
    const val SPOKE_STEP_DEG = 30f
    const val HIDE_AFTER_MS = 600L

    val degPerLn: Float = SWEEP_DEG / ln(ZoomRange.MAX / ZoomRange.MIN)

    enum class Tick { Minor, Labelled, Stop }

    data class Mark(val value: Float, val kind: Tick, val label: String? = null) {
        val home: Boolean get() = value == 1f
    }

    val marks: List<Mark> = listOf(
        Mark(0.1f, Tick.Stop, "0.1"), Mark(0.15f, Tick.Minor), Mark(0.2f, Tick.Labelled, "0.2"),
        Mark(0.3f, Tick.Minor), Mark(0.4f, Tick.Minor), Mark(0.5f, Tick.Labelled, "0.5"),
        Mark(0.6f, Tick.Minor), Mark(0.7f, Tick.Minor), Mark(0.8f, Tick.Minor), Mark(0.9f, Tick.Minor),
        Mark(1f, Tick.Labelled, "1"), Mark(1.5f, Tick.Minor), Mark(2f, Tick.Labelled, "2"),
        Mark(3f, Tick.Minor), Mark(4f, Tick.Minor), Mark(5f, Tick.Labelled, "5"),
        Mark(6f, Tick.Minor), Mark(7f, Tick.Minor), Mark(8f, Tick.Minor), Mark(9f, Tick.Minor),
        Mark(10f, Tick.Labelled, "10"), Mark(15f, Tick.Minor), Mark(20f, Tick.Labelled, "20"),
        Mark(25f, Tick.Stop, "25"),
    )

    /**
     * Where a scale value sits when the zoom is [gain]: 0 at the pointer, positive below
     * it. Zooming in lowers every angle, so the scale rolls up with the finger.
     */
    fun angle(value: Float, gain: Float): Float = degPerLn * (ln(value) - ln(gain))

    /** Half width: 150 dp, less on a narrow frame. */
    fun semiMajor(capPx: Float, shortSidePx: Float): Float = min(capPx, 0.42f * shortSidePx)

    /** Half height: tall in portrait, close to a half circle in landscape. */
    fun semiMinor(capPx: Float, frameHeightPx: Float): Float = min(capPx, 0.46f * frameHeightPx)

    /** A point on the oval scaled by [f], at the oval's own angle [deg]. */
    fun point(cx: Float, cy: Float, a: Float, b: Float, deg: Float, f: Float): Offset {
        val r = Math.toRadians(deg.toDouble())
        return Offset(cx - a * f * cos(r).toFloat(), cy + b * f * sin(r).toFloat())
    }

    /** The scale factor that lands [lengthPx] inside the rim at [deg], so ticks keep one length. */
    fun inset(a: Float, b: Float, deg: Float, lengthPx: Float): Float {
        val r = Math.toRadians(deg.toDouble())
        return 1f - lengthPx / hypot(a * cos(r), b * sin(r)).toFloat()
    }

    /** Labels fade out under the figures and toward both ends. */
    fun labelAlpha(deg: Float): Float {
        val d = abs(deg)
        return min((VISIBLE_DEG - d) / 22f, (d - 12f) / 8f).coerceIn(0f, 1f)
    }

    /** The first spoke's angle; the rest follow every SPOKE_STEP_DEG. They ride with the scale. */
    fun firstSpoke(gain: Float): Float {
        val turn = degPerLn * ln(gain)
        val off = ((turn % SPOKE_STEP_DEG) + SPOKE_STEP_DEG) % SPOKE_STEP_DEG
        return -90f - off
    }

    fun figures(gain: Float): String =
        String.format(Locale.ROOT, if (gain < 10f) "%.2f" else "%.1f", gain)

    fun caption(gain: Float): String = when {
        gain >= ZoomRange.MAX -> "MAX"
        gain <= ZoomRange.MIN -> "MIN"
        else -> "ZOOM"
    }
}

@Composable
fun ZoomDial(ribbon: RibbonState, p: Palette, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val shown = animateFloatAsState(
        targetValue = if (ribbon.zoomVisible) 1f else 0f,
        animationSpec = when {
            reduced -> snap()
            ribbon.zoomVisible -> tween(140, easing = Motion.decelerate)
            else -> tween(180)
        },
        label = "zoomDial",
    )
    // It leaves 0.6 s after the fingers lift, never while one is still down.
    LaunchedEffect(ribbon.zoomHeld, ribbon.zoomTouchMs) {
        if (ribbon.zoomVisible && !ribbon.zoomHeld) {
            delay(ZoomDialMath.HIDE_AFTER_MS)
            ribbon.zoomVisible = false
        }
    }
    val composed by remember { derivedStateOf { ribbon.zoomVisible || shown.value > 0f } }
    if (!composed) return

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

    Canvas(
        modifier.fillMaxSize().graphicsLayer {
            alpha = shown.value
            translationX = (1f - shown.value) *
                (ZoomDialMath.semiMajor(150.dp.toPx(), min(size.width, size.height)) + 14.dp.toPx())
        },
    ) {
        val gain = ribbon.zoom
        val a = ZoomDialMath.semiMajor(150.dp.toPx(), min(size.width, size.height))
        val b = ZoomDialMath.semiMinor(260.dp.toPx(), size.height)
        val cx = size.width - rightInset
        val cy = size.height / 2f
        val hair = Dim.hairline.toPx()
        val ground = p.surface.copy(alpha = 0.82f)

        // Ground and rim.
        if (rightInset > 0f) {
            drawRect(ground, Offset(cx, cy - b), Size(rightInset, b * 2f))
        }
        val oval = Path().apply {
            moveTo(cx, cy - b)
            arcTo(Rect(cx - a, cy - b, cx + a, cy + b), 270f, -180f, false)
            close()
        }
        drawPath(oval, ground)
        drawPath(oval, p.ink.copy(alpha = 0.6f), style = Stroke(hair))

        // Two inner arcs, open around the pointer line so the figures sit on clean ground.
        for (f in floatArrayOf(0.86f, 0.66f)) {
            val topLeft = Offset(cx - a * f, cy - b * f)
            val box = Size(a * f * 2f, b * f * 2f)
            val sweep = -(90f - ZoomDialMath.GAP_DEG)
            drawArc(p.ink.copy(alpha = 0.22f), 270f, sweep, false, topLeft, box, style = Stroke(hair))
            drawArc(
                p.ink.copy(alpha = 0.22f), 180f - ZoomDialMath.GAP_DEG, sweep, false, topLeft, box,
                style = Stroke(hair),
            )
        }

        // Spokes between the arcs, riding with the scale.
        var spoke = ZoomDialMath.firstSpoke(gain)
        while (spoke <= ZoomDialMath.VISIBLE_DEG) {
            if (spoke >= -ZoomDialMath.VISIBLE_DEG && abs(spoke) >= ZoomDialMath.GAP_DEG) {
                drawLine(
                    p.ink.copy(alpha = 0.16f),
                    ZoomDialMath.point(cx, cy, a, b, spoke, 0.66f),
                    ZoomDialMath.point(cx, cy, a, b, spoke, 0.86f),
                    hair,
                )
            }
            spoke += ZoomDialMath.SPOKE_STEP_DEG
        }

        // The tape: ticks and their figures.
        val labelStyle = TextStyle(fontFamily = MonoFace, fontSize = 11.dp.toSp())
        for (mark in ZoomDialMath.marks) {
            val deg = ZoomDialMath.angle(mark.value, gain)
            if (abs(deg) > ZoomDialMath.VISIBLE_DEG) continue
            val stop = mark.kind == ZoomDialMath.Tick.Stop
            val labelled = mark.kind != ZoomDialMath.Tick.Minor
            val length = when {
                mark.home -> 24.dp
                stop -> 20.dp
                labelled -> 14.dp
                else -> 7.dp
            }.toPx()
            val color = if (mark.home) beam else p.ink
            drawLine(
                color.copy(alpha = if (labelled) 0.95f else 0.5f),
                ZoomDialMath.point(cx, cy, a, b, deg, 1f),
                ZoomDialMath.point(cx, cy, a, b, deg, ZoomDialMath.inset(a, b, deg, length)),
                when {
                    mark.home -> 2.dp.toPx()
                    stop -> 3.dp.toPx()
                    else -> hair
                },
            )
            val label = mark.label ?: continue
            val alpha = ZoomDialMath.labelAlpha(deg)
            if (alpha <= 0f) continue
            val reach = when {
                mark.home -> 38.dp
                stop -> 34.dp
                else -> 28.dp
            }.toPx()
            val at = ZoomDialMath.point(cx, cy, a, b, deg, ZoomDialMath.inset(a, b, deg, reach))
            val laid = measurer.measure(label, labelStyle)
            drawText(
                laid, color = color, alpha = alpha,
                topLeft = Offset(at.x - laid.size.width / 2f, at.y - laid.size.height / 2f),
            )
        }

        // The pointer, in the beam's colour.
        val tip = Path().apply {
            moveTo(cx - a - 11.dp.toPx(), cy - 6.dp.toPx())
            lineTo(cx - a - 1.dp.toPx(), cy)
            lineTo(cx - a - 11.dp.toPx(), cy + 6.dp.toPx())
            close()
        }
        drawPath(tip, beam)
        drawLine(beam, Offset(cx - a, cy), Offset(cx - a + 16.dp.toPx(), cy), 2.dp.toPx())

        // The figures: big, right-aligned, on the pointer line.
        val right = cx - 8.dp.toPx()
        val number = measurer.measure(
            ZoomDialMath.figures(gain), TextStyle(fontFamily = MonoFace, fontSize = 42.dp.toSp()),
        )
        val numberLeft = right - number.size.width
        val baseline = cy - 6.dp.toPx()
        drawText(number, color = p.ink, topLeft = Offset(numberLeft, baseline - number.firstBaseline))
        val times = measurer.measure("×", TextStyle(fontFamily = MonoFace, fontSize = 22.dp.toSp()))
        drawText(
            times, color = p.ink, alpha = 0.6f,
            topLeft = Offset(numberLeft - 4.dp.toPx() - times.size.width, baseline - times.firstBaseline),
        )
        val caption = measurer.measure(
            ZoomDialMath.caption(gain),
            TextStyle(fontFamily = MonoFace, fontSize = 11.dp.toSp(), letterSpacing = 1.5.dp.toSp()),
        )
        drawText(
            caption, color = beam,
            topLeft = Offset(right - caption.size.width, cy + 18.dp.toPx() - caption.firstBaseline),
        )
    }
}
