package dev.phosphor.mobil3.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

/** The title's walk, as arithmetic: rest at the head of the line, run one length, rest again. */
internal object TitleWalk {
    const val FIRST_REST_S = 2.2f
    const val REST_S = 1.2f
    /** A bar that comes back gives the eye this long to find its place before the line moves on. */
    const val RETURN_REST_S = 0.6f
    /** Ben, 2027-01-01, on 24: "could you make it scroll maybe just .25x faster all throughout?" */
    const val DP_PER_S = 30f

    /**
     * The empty glass between one lap's tail and the next one's head, as a part of the place. It
     * was a third (Ben, 2027-01-01: "there doesn't need to be that much deadspace at the end
     * when it wraps back around, maybe about half of that").
     */
    const val WRAP_GAP = 1f / 6f
    /** One frame never counts for more than this, so a stall does not jump the words. */
    const val MAX_STEP_S = 0.1f

    /** How far the line has run after [seconds] shown, in dp, when one lap is [lap] dp long. */
    fun offset(seconds: Float, lap: Float): Float {
        if (lap <= 0f || seconds <= FIRST_REST_S) return 0f
        val run = lap / DP_PER_S
        val into = (seconds - FIRST_REST_S) % (run + REST_S)
        return if (into >= run) 0f else into * DP_PER_S
    }
}

/**
 * Where a title too long for its line has scrolled to. It belongs to the screen, not to one
 * showing of the bar: the bar hides after four seconds, and the line goes on from the same words
 * when it comes back (Ben, 2027-01-01: "I want the text to remember it's scroll position"). Only
 * another title starts it over.
 */
@Stable
internal class TitleScroll {
    private var line: String? = null
    var shownS by mutableFloatStateOf(0f)
        private set
    private var holdS = 0f

    /** The words on the line now. The same words again change nothing. */
    fun words(text: String) {
        if (text == line) return
        line = text
        shownS = 0f
        holdS = 0f
    }

    /** The bar has come up. */
    fun back() {
        if (shownS > TitleWalk.FIRST_REST_S) holdS = TitleWalk.RETURN_REST_S
    }

    fun step(seconds: Float) {
        val dt = seconds.coerceIn(0f, TitleWalk.MAX_STEP_S)
        if (holdS > 0f) holdS -= dt else shownS += dt
    }
}

@Stable
private class TitleMeasure {
    var width by mutableFloatStateOf(0f)
    var overflowing by mutableStateOf(false)
}

/**
 * Lets a line wider than its place run past, from where [scroll] left it. While [running] is off
 * (a finger scrubs and the line shows the time) it stands at its head and the place is kept.
 */
@Composable
internal fun Modifier.titleScroll(scroll: TitleScroll, running: Boolean): Modifier {
    val measure = remember { TitleMeasure() }
    LaunchedEffect(scroll) { scroll.back() }
    val moves = running && measure.overflowing
    LaunchedEffect(scroll, moves) {
        if (!moves) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            scroll.step((now - last) / 1e9f)
            last = now
        }
    }
    return this
        .clipToBounds()
        .drawWithContent {
            val place = size.width
            val long = measure.width
            if (!moves || long <= place) {
                drawContent()
            } else {
                val lap = long + place * TitleWalk.WRAP_GAP
                val at = TitleWalk.offset(scroll.shownS, lap / density) * density
                val content = this
                translate(-at) { content.drawContent() }
                if (at > 0f) translate(lap - at) { content.drawContent() }
            }
        }
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
            val width = placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth)
            measure.width = placeable.width.toFloat()
            measure.overflowing = placeable.width > width
            layout(width, placeable.height) { placeable.place(0, 0) }
        }
}
