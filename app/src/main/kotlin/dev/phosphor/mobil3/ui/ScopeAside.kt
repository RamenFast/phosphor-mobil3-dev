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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The scope steps aside while a key's room is open: it draws whole in the largest strip of
 * glass the room's pane leaves, up when the phone is upright and to the left when it is
 * sideways. Ben, 2026-12-01: "Could incorporate the live scope rendering more into the project".
 * The settings glass is not such a room: it stands over the scope and clears while a slider is held.
 *
 * The strips are measured on the glass itself (the surface's own pixels), so a chrome turned
 * to gravity around a pinned scope needs no case of its own.
 */
internal object ScopeAside {
    /** A strip with a side shorter than this is no place for a scope: it stays whole, under the pane. */
    const val MIN_SIDE_DP = 96f

    /** While a room stands, a pane that changes its size is followed once it has held still this long. */
    const val SETTLE_MS = 160L

    /**
     * The strip beside [pane] on a glass of [glassW] by [glassH] px: the largest of the four
     * that run edge to edge above it, below it, left of it and right of it. Null is the whole
     * glass: no pane, or no strip with both sides at least [minSide].
     */
    fun beside(glassW: Int, glassH: Int, pane: IntRect?, minSide: Int): IntRect? {
        if (pane == null || glassW <= 0 || glassH <= 0) return null
        val left = pane.left.coerceIn(0, glassW)
        val right = pane.right.coerceIn(0, glassW)
        val top = pane.top.coerceIn(0, glassH)
        val bottom = pane.bottom.coerceIn(0, glassH)
        if (right <= left || bottom <= top) return null
        val strips = listOf(
            IntRect(0, 0, glassW, top),
            IntRect(0, 0, left, glassH),
            IntRect(0, bottom, glassW, glassH),
            IntRect(right, 0, glassW, glassH),
        )
        return strips
            .filter { it.width >= minSide && it.height >= minSide }
            .maxByOrNull { it.width.toLong() * it.height }
    }
}

/**
 * Which pane the scope steps aside for. A room that is closing lets go at once, and the room
 * opening over it takes the place, whichever of the two speaks first.
 */
@Stable
internal class ScopeAsideState(private val geometry: StageGeometry) {
    private var owner: Any? = null

    /** The standing pane on the glass, in px, or null when no room asks. */
    var pane by mutableStateOf<IntRect?>(null)
        private set

    fun stand(who: Any, coordinates: LayoutCoordinates) {
        val root = geometry.root?.takeIf { it.isAttached } ?: return
        if (!coordinates.isAttached) return
        val box = root.localBoundingBoxOf(coordinates, clipBounds = false)
        if (box.width < 1f || box.height < 1f) return
        owner = who
        // Outward, so the scope never shows a pixel's line under the pane's edge.
        pane = IntRect(
            floor(box.left).toInt(), floor(box.top).toInt(), ceil(box.right).toInt(), ceil(box.bottom).toInt(),
        )
    }

    fun leave(who: Any) {
        if (owner !== who) return
        owner = null
        pane = null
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
 * On the node that holds a room's pane where it settles (outside whatever slides it in): the
 * scope steps aside for it while [open], and comes back the moment the room starts to leave.
 */
@Composable
internal fun Modifier.scopeStepsAside(open: Boolean): Modifier {
    val aside = LocalScopeAside.current ?: return this
    val owner = remember { Any() }
    val last = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentOpen by rememberUpdatedState(open)
    DisposableEffect(aside, owner) { onDispose { aside.leave(owner) } }
    LaunchedEffect(aside, owner, open) {
        if (open) last[0]?.let { aside.stand(owner, it) } else aside.leave(owner)
    }
    return onGloballyPositioned {
        last[0] = it
        if (currentOpen) aside.stand(owner, it)
    }
}
