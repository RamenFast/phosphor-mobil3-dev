package dev.phosphor.mobil3.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

// ── Under a room's glass. The mock's pane blurs what lies under it, so the readout's lines
//    are lost behind the glass. Nothing blurs here, and the pane is thin enough to let them
//    through as ghosts under the glass's own words (seen in the room pictures, 2026-12-05).
//    So the words the pane stands over are drawn only as far as the pane has cleared: gone
//    under a standing glass, back while a finger holds a slider and the scope shows through.
//    A line goes whole or stays whole: the tower's room with a queue under it rises until its
//    top edge crosses the readout's first line, and a clip along that edge left the upper half
//    of the words standing on the glass's rim (seen in the room pictures, 2026-12-05). ──

internal object UnderGlass {
    /** How much of a word under the pane is drawn, for a pane keeping [keeps] of itself. */
    fun shows(keeps: Float): Float = (1f - keeps).coerceIn(0f, 1f)

    /** Under this, nothing is drawn at all. */
    const val FAINTEST = 0.004f

    /** Whether a pane at these edges, in a line's own space, lies over any of a [w] by [h] line. */
    fun touches(left: Float, top: Float, right: Float, bottom: Float, w: Float, h: Float): Boolean =
        left < w && right > 0f && top < h && bottom > 0f
}

/** Where the room that is up stands now, and how much of itself its pane keeps. */
@Stable
internal class GlassCover {
    /** The pane, or null while no room is up. */
    var pane: LayoutCoordinates? by mutableStateOf(null)

    /** Counts the pane's moves, so what is under it is drawn again as it rises and leaves. */
    var moves by mutableIntStateOf(0)

    /** Read where it is drawn. */
    var keeps: () -> Float = { 1f }
}

internal val LocalGlassCover = staticCompositionLocalOf<GlassCover?> { null }

/** A line that [cover]'s pane touches is hidden whole, as far as the pane is whole. */
@Composable
internal fun Modifier.underGlass(cover: GlassCover): Modifier {
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val paint = remember { Paint() }
    return this
        .onGloballyPositioned { here[0] = it }
        .drawWithContent {
            cover.moves
            val pane = cover.pane?.takeIf { it.isAttached }
            val self = here[0]?.takeIf { it.isAttached }
            if (pane == null || self == null) {
                drawContent()
                return@drawWithContent
            }
            val under = self.localBoundingBoxOf(pane, clipBounds = false)
            if (!UnderGlass.touches(under.left, under.top, under.right, under.bottom, size.width, size.height)) {
                drawContent()
                return@drawWithContent
            }
            val shows = UnderGlass.shows(cover.keeps())
            if (shows > UnderGlass.FAINTEST) {
                drawIntoCanvas { canvas ->
                    paint.alpha = shows
                    canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
                    drawContent()
                    canvas.restore()
                }
            }
        }
}
