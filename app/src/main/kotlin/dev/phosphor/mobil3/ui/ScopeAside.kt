package dev.phosphor.mobil3.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The scope steps aside while a key's room is open: it draws whole in the glass the room's
 * pane leaves, above the room when the phone is upright and to its left when it is sideways.
 * Ben, 2026-12-01: "Could incorporate the live scope rendering more into the project".
 * The settings glass is not such a room: it stands over the scope and clears while a slider is held.
 *
 * The seat is found in the chrome's own frame, where up and left mean what the viewer sees,
 * and then carried to the glass's pixels, so a chrome turned to gravity around a pinned scope
 * needs no case of its own. The bar's side of the room is never a seat.
 */
internal object ScopeAside {
    /** A seat with a side shorter than this is no place for a scope: it stays whole, under the pane. */
    const val MIN_SIDE_DP = 96f

    /**
     * A pane is followed once it has held still: this long as a room opens (SOURCE's pane takes
     * a frame or two to find its height, and the scope should move once), and [SETTLE_MS] for a
     * pane that changes size while the scope already stands aside.
     */
    const val OPEN_MS = 48L
    const val SETTLE_MS = 160L

    /**
     * The scope's seat beside [pane], both in the chrome's frame of [chromeW] by [chromeH] px:
     * everything above the pane, or with the chrome [wide] everything to its left. Null is the
     * whole glass: no pane, or a seat with a side under [minSide].
     */
    fun seat(chromeW: Int, chromeH: Int, pane: IntRect?, wide: Boolean, minSide: Int): IntRect? {
        if (pane == null || chromeW <= 0 || chromeH <= 0 || pane.width <= 0 || pane.height <= 0) return null
        val strip =
            if (wide) IntRect(0, 0, pane.left.coerceIn(0, chromeW), chromeH)
            else IntRect(0, 0, chromeW, pane.top.coerceIn(0, chromeH))
        return strip.takeIf { it.width >= minSide && it.height >= minSide }
    }
}

/**
 * Which room the scope steps aside for, and where. A room that is closing lets go at once, and
 * the room opening over it takes the place, whichever of the two speaks first.
 */
@Stable
internal class ScopeAsideState(private val geometry: StageGeometry) {
    private var owner: Any? = null

    /** The scope's seat on the glass, in px, or null for the whole glass. */
    var seat by mutableStateOf<IntRect?>(null)
        private set

    fun stand(who: Any, chrome: LayoutCoordinates, pane: LayoutCoordinates, wide: Boolean, minSide: Int) {
        val root = geometry.root?.takeIf { it.isAttached } ?: return
        if (!chrome.isAttached || !pane.isAttached) return
        val box = chrome.localBoundingBoxOf(pane, clipBounds = false)
        // The pane's box outward, so the scope never shows a pixel's line under its edge.
        val local = ScopeAside.seat(
            chrome.size.width, chrome.size.height,
            IntRect(floor(box.left).toInt(), floor(box.top).toInt(), ceil(box.right).toInt(), ceil(box.bottom).toInt()),
            wide, minSide,
        )
        owner = who
        seat = local?.let { r ->
            val corners = listOf(
                Offset(r.left.toFloat(), r.top.toFloat()), Offset(r.right.toFloat(), r.top.toFloat()),
                Offset(r.right.toFloat(), r.bottom.toFloat()), Offset(r.left.toFloat(), r.bottom.toFloat()),
            ).map { root.localPositionOf(chrome, it) }
            IntRect(
                corners.minOf { it.x }.roundToInt(), corners.minOf { it.y }.roundToInt(),
                corners.maxOf { it.x }.roundToInt(), corners.maxOf { it.y }.roundToInt(),
            )
        }
    }

    fun leave(who: Any) {
        if (owner !== who) return
        owner = null
        seat = null
    }
}

internal val LocalScopeAside = compositionLocalOf<ScopeAsideState?> { null }

/** What is drawn in the scope's own space follows it to [rect] (px on the glass); null is the whole glass. */
internal fun Modifier.inScopeRect(rect: IntRect?): Modifier =
    if (rect == null) this else layout { measurable, constraints ->
        val placeable = measurable.measure(Constraints.fixed(rect.width, rect.height))
        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(rect.left, rect.top) }
    }

/**
 * The two nodes a room's seat is read from: [chrome] goes on the box the room is laid out in
 * (the whole chrome), [pane] on the node that holds the pane where it settles, outside
 * whatever slides it in.
 */
internal class ScopeStep(val chrome: Modifier, val pane: Modifier)

/**
 * The scope steps aside for this room while [open], and comes back the moment the room starts
 * to leave. [wide]: the chrome is laid out sideways, and the seat is to the pane's left.
 */
@Composable
internal fun rememberScopeStep(open: Boolean, wide: Boolean): ScopeStep {
    val aside = LocalScopeAside.current ?: return remember { ScopeStep(Modifier, Modifier) }
    val minSide = with(LocalDensity.current) { ScopeAside.MIN_SIDE_DP.dp.roundToPx() }
    val owner = remember { Any() }
    val nodes = remember { arrayOfNulls<LayoutCoordinates>(2) }
    val now by rememberUpdatedState(Triple(open, wide, minSide))
    val update = remember(aside) {
        {
            val (isOpen, isWide, min) = now
            val chrome = nodes[0]
            val pane = nodes[1]
            if (!isOpen) aside.leave(owner)
            else if (chrome != null && pane != null) aside.stand(owner, chrome, pane, isWide, min)
        }
    }
    DisposableEffect(aside, owner) { onDispose { aside.leave(owner) } }
    LaunchedEffect(aside, open, wide, minSide) { update() }
    return remember(aside) {
        ScopeStep(
            chrome = Modifier.onGloballyPositioned { nodes[0] = it; update() },
            pane = Modifier.onGloballyPositioned { nodes[1] = it; update() },
        )
    }
}
