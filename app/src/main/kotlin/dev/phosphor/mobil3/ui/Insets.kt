package dev.phosphor.mobil3.ui

import android.graphics.Rect
import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import kotlin.math.ceil
import kotlin.math.sqrt

internal data class CornerRadii(
    val topLeft: Int = 0,
    val topRight: Int = 0,
    val bottomLeft: Int = 0,
    val bottomRight: Int = 0,
)

/** Which edge of the chrome a thing stands at, and how far in from that edge it reaches. */
internal class ChromeBand(val atTop: Boolean, val depth: Dp)

/** Where the camera is cut out of the window, one box for each physical side: left, top, right, bottom. */
internal data class CutoutShape(
    val boxes: List<Rect> = emptyList(),
    /** What a curved side takes along its whole length. */
    val curved: List<Int> = listOf(0, 0, 0, 0),
    val width: Int = 0,
    val height: Int = 0,
)

internal val LocalChromeInsetQuadrant = compositionLocalOf { 0 }

/** Fullscreen with the whole screen to itself: the system bars are hidden and take no room. */
internal val LocalBarsHidden = compositionLocalOf { false }

/**
 * What the chrome keeps clear of. In fullscreen that is the camera alone: on every return to the
 * app Android reports its bars once and then slides them away, and chrome that followed them was
 * pushed up and let down again each time.
 */
@Composable
internal fun panelSafeInsets(): WindowInsets =
    if (LocalBarsHidden.current) WindowInsets.displayCutout else WindowInsets.safeDrawing

/**
 * Keeps Compose listening to the system's insets for as long as the screen exists. Compose stops
 * listening when nothing on screen reads them, and that is often here: the bar hides, and
 * picture-in-picture shows only the scope. If Android is sliding its bars at that moment, Compose
 * never hears the slide end, and ignores every later report (foundation-layout 1.11.4,
 * `InsetsListener.runningAnimation`). The bar then came back standing on a stale height, with dead
 * space under it. docs/dev/bar-after-app-switch.md
 */
@Composable
internal fun KeepHearingInsets() {
    WindowInsets.safeDrawing
}

// ── Chrome insets — system-safe plus all four physical panel corners. ──
// Rotation moves the S25's physical corner arcs onto the left/right chrome edges;
// only accounting for the portrait bottom pair clips cards in landscape.
// Something that stands only along the chrome's top or bottom names that [band]. Android clears
// the camera with a strip as long as the whole side; a band the camera's hole never reaches
// gives that strip back (Ben, 2027-01-01: "in landscape, in fullscreen, there is deadspace up
// by the notification area").
@Composable
internal fun chromeSafeDrawingInsets(
    horizontalPadding: Dp,
    verticalPadding: Dp,
    appliedQuadrant: Int = LocalChromeInsetQuadrant.current,
    band: ChromeBand? = null,
): WindowInsets {
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    var corners by remember(view) { mutableStateOf(view.cornerRadii()) }
    var cutout by remember(view) { mutableStateOf(view.cutoutShape()) }
    DisposableEffect(view) {
        val listener = View.OnLayoutChangeListener { changedView, _, _, _, _, _, _, _, _ ->
            corners = changedView.cornerRadii()
            cutout = changedView.cutoutShape()
        }
        view.addOnLayoutChangeListener(listener)
        onDispose { view.removeOnLayoutChangeListener(listener) }
    }
    val safeDrawing = if (band == null) panelSafeInsets() else {
        val whole = WindowInsets.displayCutout
        val met = ChromeInsetPolicy.cutoutMet(
            listOf(
                whole.getLeft(density, layoutDirection), whole.getTop(density),
                whole.getRight(density, layoutDirection), whole.getBottom(density),
            ),
            cutout, appliedQuadrant, band.atTop, with(density) { band.depth.toPx() },
        )
        val camera = WindowInsets(left = met[0], top = met[1], right = met[2], bottom = met[3])
        if (LocalBarsHidden.current) camera else WindowInsets.systemBars.union(WindowInsets.ime).union(camera)
    }
    val insets = ChromeInsetPolicy.safeInsets(
        physicalSafe = listOf(
            safeDrawing.getLeft(density, layoutDirection), safeDrawing.getTop(density),
            safeDrawing.getRight(density, layoutDirection), safeDrawing.getBottom(density),
        ),
        corners = corners,
        horizontalPaddingPx = with(density) { horizontalPadding.toPx() },
        verticalPaddingPx = with(density) { verticalPadding.toPx() },
        quadrant = appliedQuadrant,
    )
    return WindowInsets(left = insets[0], top = insets[1], right = insets[2], bottom = insets[3])
}

internal object ChromeInsetPolicy {
    // Physical L/T/R/B into the local CCW frame, shared with the explicit popout path.
    fun rotatedInsets(physical: List<Int>, quadrant: Int): List<Int> =
        List(4) { physical[Math.floorMod(it - quadrant, 4)] }

    /**
     * The camera's insets for something within [bandPx] of the chrome's top or bottom edge. At the
     * band's two ends a hole that lies outside the band takes nothing but the side's own curve.
     * A side whose hole is not known keeps its whole strip.
     */
    fun cutoutMet(whole: List<Int>, shape: CutoutShape, quadrant: Int, atTop: Boolean, bandPx: Float): List<Int> {
        val edge = Math.floorMod((if (atTop) 1 else 3) - quadrant, 4)
        return List(4) { side ->
            val box = shape.boxes.getOrNull(side)
            if (side % 2 == edge % 2 || box == null || box.width() <= 0 || box.height() <= 0) whole[side]
            else {
                val away = when (edge) {
                    0 -> box.left
                    1 -> box.top
                    2 -> shape.width - box.right
                    else -> shape.height - box.bottom
                }
                if (away >= bandPx) minOf(whole[side], shape.curved[side]) else whole[side]
            }
        }
    }

    fun safeInsets(
        physicalSafe: List<Int>,
        corners: CornerRadii,
        horizontalPaddingPx: Float,
        verticalPaddingPx: Float,
        quadrant: Int,
    ): List<Int> {
        val odd = quadrant % 2 != 0
        val physicalHorizontalPadding = if (odd) verticalPaddingPx else horizontalPaddingPx
        val physicalVerticalPadding = if (odd) horizontalPaddingPx else verticalPaddingPx
        val safeLeft = physicalSafe[0].toFloat()
        val safeTop = physicalSafe[1].toFloat()
        val safeRight = physicalSafe[2].toFloat()
        val safeBottom = physicalSafe[3].toFloat()
        val physicalLeft = ceil(
            maxOf(
                requiredInset(corners.topLeft, safeTop + physicalVerticalPadding, physicalHorizontalPadding),
                requiredInset(corners.bottomLeft, safeBottom + physicalVerticalPadding, physicalHorizontalPadding),
            )
        ).toInt()
        val physicalTop = ceil(
            maxOf(
                requiredInset(corners.topLeft, safeLeft + physicalHorizontalPadding, physicalVerticalPadding),
                requiredInset(corners.topRight, safeRight + physicalHorizontalPadding, physicalVerticalPadding),
            )
        ).toInt()
        val physicalRight = ceil(
            maxOf(
                requiredInset(corners.topRight, safeTop + physicalVerticalPadding, physicalHorizontalPadding),
                requiredInset(corners.bottomRight, safeBottom + physicalVerticalPadding, physicalHorizontalPadding),
            )
        ).toInt()
        val physicalBottom = ceil(
            maxOf(
                requiredInset(corners.bottomLeft, safeLeft + physicalHorizontalPadding, physicalVerticalPadding),
                requiredInset(corners.bottomRight, safeRight + physicalHorizontalPadding, physicalVerticalPadding),
            )
        ).toInt()
        return rotatedInsets(
            listOf(
                maxOf(physicalSafe[0], physicalLeft), maxOf(physicalSafe[1], physicalTop),
                maxOf(physicalSafe[2], physicalRight), maxOf(physicalSafe[3], physicalBottom),
            ),
            quadrant,
        )
    }

    // Android exposes the corner radius, not the panel's exact clip path. Model
    // each side as a quarter circle and solve its sagitta at the content gutter;
    // ordinary edge padding supplies the rest without pushing chrome inward by all of r.
    private fun requiredInset(radiusPx: Int, perpendicularClearancePx: Float, edgePaddingPx: Float): Float {
        if (radiusPx <= 0) return 0f
        val x = perpendicularClearancePx.coerceIn(0f, radiusPx.toFloat())
        val distanceFromCenter = radiusPx - x
        val sagitta = radiusPx - sqrt(radiusPx.toFloat() * radiusPx - distanceFromCenter * distanceFromCenter)
        return (sagitta - edgePaddingPx).coerceAtLeast(0f)
    }
}

private fun View.cornerRadii(): CornerRadii {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return CornerRadii()
    return cornerRadiiApi31()
}

private fun View.cutoutShape(): CutoutShape {
    val cutout = rootWindowInsets?.displayCutout ?: return CutoutShape()
    val curved = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) listOf(0, 0, 0, 0)
    else cutout.waterfallInsets.let { listOf(it.left, it.top, it.right, it.bottom) }
    return CutoutShape(
        listOf(cutout.boundingRectLeft, cutout.boundingRectTop, cutout.boundingRectRight, cutout.boundingRectBottom),
        curved, rootView.width, rootView.height,
    )
}

@RequiresApi(Build.VERSION_CODES.S)
private fun View.cornerRadiiApi31(): CornerRadii {
    val insets = rootWindowInsets ?: return CornerRadii()
    return CornerRadii(
        topLeft = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0,
        topRight = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0,
        bottomLeft = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0,
        bottomRight = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0,
    )
}
