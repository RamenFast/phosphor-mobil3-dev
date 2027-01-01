package dev.phosphor.mobil3

import android.view.View
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.time.LocalDateTime
import kotlin.math.abs

/**
 * Debug builds only: writes one line when the bar rests off its seat, or rests in fullscreen with
 * Android's own bars over it. The app-switch bug came and went for three weeks and never while
 * anyone watched (docs/dev/bar-after-app-switch.md). Geometry only; the file holds fifty lines.
 */
internal object BarTripwire {
    private const val REST_MS = 1200L
    private const val SLACK_PX = 6f // the burn-in walk, and the rounding around it

    private val seats = HashMap<String, Float>()
    private var bar: LayoutCoordinates? = null
    private var pending: Runnable? = null

    fun seat(view: View, coordinates: LayoutCoordinates, fullscreen: Boolean, quadrant: Int) {
        bar = coordinates
        pending?.let(view::removeCallbacks)
        pending = Runnable { look(view, fullscreen, quadrant) }.also { view.postDelayed(it, REST_MS) }
    }

    private fun look(view: View, fullscreen: Boolean, quadrant: Int) {
        val at = bar?.takeIf { it.isAttached } ?: return
        if (!view.hasWindowFocus()) return
        val glass = "${view.width}x${view.height} q$quadrant full=$fullscreen"
        val box = at.boundsInRoot()
        val edge = when (Math.floorMod(quadrant, 4)) { 0 -> box.bottom; 1 -> box.right; 2 -> box.top; else -> box.left }
        val insets = ViewCompat.getRootWindowInsets(view)
        val barsUp = insets?.isVisible(WindowInsetsCompat.Type.navigationBars()) == true
        val home = seats.getOrPut(glass) { edge }
        val off = abs(edge - home) > SLACK_PX
        if (!off && !(fullscreen && barsUp)) return
        val line = "${LocalDateTime.now()} $glass seat=$home at=$edge barsUp=$barsUp " +
            "nav=${insets?.getInsets(WindowInsetsCompat.Type.navigationBars())}"
        val file = File(view.context.filesDir, "bar-tripwire.txt")
        runCatching { file.writeText((if (file.exists()) file.readLines().takeLast(49) else emptyList()).plus(line).joinToString("\n", postfix = "\n")) }
    }
}
