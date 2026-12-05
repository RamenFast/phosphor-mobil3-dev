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
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

// ── Under the settings glass. The mock's pane blurs what lies under it, so the readout's lines
//    are lost behind the glass. Nothing blurs here, and the pane is thin enough to let them
//    through as ghosts under the glass's own words (seen in the room pictures, 2026-12-05).
//    So the words the pane stands over are drawn only as far as the pane has cleared: gone
//    under a standing glass, back while a finger holds a slider and the scope shows through. ──

internal object UnderGlass {
    /** How much of a word under the pane is drawn, for a pane keeping [keeps] of itself. */
    fun shows(keeps: Float): Float = (1f - keeps).coerceIn(0f, 1f)

    /** Under this, nothing is drawn at all. */
    const val FAINTEST = 0.004f
}

/** Where a room that takes the glass whole stands now, and how much of itself its pane keeps. */
@Stable
internal class GlassCover {
    /** The pane, or null while no such room is up. */
    var pane: LayoutCoordinates? by mutableStateOf(null)

    /** Counts the pane's moves, so what is under it is drawn again as it rises and leaves. */
    var moves by mutableIntStateOf(0)

    /** Read where it is drawn. */
    var keeps: () -> Float = { 1f }
}

internal val LocalGlassCover = staticCompositionLocalOf<GlassCover?> { null }

/** What this draws is hidden where [cover]'s pane stands over it, as far as the pane is whole. */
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
            val shows = UnderGlass.shows(cover.keeps())
            clipRect(under.left, under.top, under.right, under.bottom, ClipOp.Difference) {
                this@drawWithContent.drawContent()
            }
            if (shows > UnderGlass.FAINTEST) {
                clipRect(under.left, under.top, under.right, under.bottom) {
                    drawIntoCanvas { canvas ->
                        paint.alpha = shows
                        canvas.saveLayer(under, paint)
                        this@drawWithContent.drawContent()
                        canvas.restore()
                    }
                }
            }
        }
}
