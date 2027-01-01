package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.min

// SCOPE BORDER and SONG BORDER (Ben, 2027-01-01: "show absolute scope borders ... a faint grey border pops up
// (when on auto, other settings include on or off) that show a border of the scope ... when
// manually zooming out, you can kinda line up where the objective soundstage proportions would
// be"). Two outlines, drawn at the zoom the beam is drawn at:
//   the outer one is full scale, the furthest any recording can reach: the same for every song;
//   the inner one is how far this song has gone so far. It can only know what it has heard, so it
//   grows while the song plays.
// A song's own outline has up to eight sides: left, right, and the two diagonals. In stereo music
// the diagonals are what differs: how tall the middle stands, and how wide the sides go.

/** How far a sound has gone, before gain. [sum] and [difference] are over root two, as they draw. */
internal data class SongReach(val left: Float, val right: Float, val sum: Float, val difference: Float) {
    fun with(o: SongReach) = SongReach(
        maxOf(left, o.left), maxOf(right, o.right), maxOf(sum, o.sum), maxOf(difference, o.difference),
    )

    val heard: Boolean get() = left > 0f || right > 0f

    companion object {
        fun of(read: FloatArray?): SongReach? =
            read?.takeIf { it.size == 4 && it.all(Float::isFinite) }?.let { SongReach(it[0], it[1], it[2], it[3]) }
    }
}

/**
 * The reach of the song that is on, and of those before it while the app lives: a song that comes
 * round again starts from what it showed. Nothing is saved.
 */
internal class SongReaches {
    private val songs = object : LinkedHashMap<String, SongReach>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, SongReach>?) = size > KEPT
    }
    private var song: String? = null
    private var since = 0L

    /** What was read for [key]'s sound at [now] ms; answers how far that song has gone. */
    fun hear(key: String, read: SongReach?, now: Long): SongReach? {
        if (key != song) {
            song = key
            since = now
        }
        // The name changes a moment apart from the sound: what the last song left is not this one's.
        if (read != null && read.heard && now - since >= SETTLE_MS) {
            songs[key] = songs[key]?.with(read) ?: read
        }
        return songs[key]
    }

    companion object {
        const val KEPT = 64
        const val SETTLE_MS = 1200L
    }
}

internal object ScopeBorder {
    const val KEY = "scope_border"
    const val SONG_KEY = "song_border"
    const val COLOR_KEY = "scope_border_color"
    const val SONG_COLOR_KEY = "song_border_color"

    /** Two grays, the song's the lighter, as 0xRRGGBB. */
    const val GRAY = 0x8790A6
    const val SONG_GRAY = 0xC2CADB
    const val ALPHA = 0.42f
    const val SONG_ALPHA = 0.6f

    /** 0 on, 1 auto, 2 off, as FPS and BAND count. */
    const val DEFAULT = 1

    /** The engine's own places for the other two faces that have an outline (waveform.rs). */
    private const val WAVE_AMPLITUDE = 0.21f
    private const val RING_AMPLITUDE = 0.09f
    private const val ROOT_HALF = 0.70710677f

    val FULL_SCALE = SongReach(1f, 1f, 2f * ROOT_HALF, 2f * ROOT_HALF)

    /** On stays. Auto comes with the zoom dial: while a finger zooms, and beside a bar a tap called. */
    fun shown(mode: Int, zooming: Boolean, rides: Boolean): Boolean = mode == 0 || (mode == 1 && (zooming || rides))

    /** An outline in scope pixels: closed loops of x, y pairs, and circles about the centre. */
    class Shape(val loops: List<FloatArray>, val radii: List<Float> = emptyList())

    fun shape(engine: Int, reach: SongReach, gain: Float, beamQuadrant: Int, w: Float, h: Float): Shape {
        val none = Shape(emptyList())
        if (!(w > 0f) || !(h > 0f) || !(gain > 0f) || !reach.heard) return none
        val q = Math.floorMod(beamQuadrant, 4)
        // Odd quadrants are computed in the swapped space, as the renderer computes them.
        val cw = if (q % 2 == 1) h else w
        val ch = if (q % 2 == 1) w else h
        val base = min(cw, ch)
        fun turned(points: FloatArray) = FloatArray(points.size).also { out ->
            for (i in points.indices step 2) {
                val x = points[i]
                val y = points[i + 1]
                out[i] = when (q) { 1 -> y; 2 -> w - x; 3 -> w - y; else -> x }
                out[i + 1] = when (q) { 1 -> h - x; 2 -> h - y; 3 -> x; else -> y }
            }
        }
        return when (engine) {
            0, 1 -> {
                val r = base * ChannelMarks.XY_RADIUS * gain
                val loop = figure(reach)
                for (i in loop.indices step 2) {
                    val left = loop[i]
                    val right = loop[i + 1]
                    val across = if (engine == 1) (left - right) * ROOT_HALF else left
                    val up = if (engine == 1) (left + right) * ROOT_HALF else right
                    loop[i] = cw / 2f + across * r
                    loop[i + 1] = ch / 2f - up * r
                }
                Shape(listOf(turned(loop)))
            }
            6 -> Shape(listOf(ChannelMarks.WAVE_LEFT_Y to reach.left, ChannelMarks.WAVE_RIGHT_Y to reach.right).map { (at, peak) ->
                val lift = ch * WAVE_AMPLITUDE * gain * peak
                // Past the glass at both ends, so only its two long sides show.
                turned(floatArrayOf(-cw, ch * at - lift, 2f * cw, ch * at - lift, 2f * cw, ch * at + lift, -cw, ch * at + lift))
            })
            7 -> Shape(emptyList(), listOf(ChannelMarks.RING_LEFT to reach.left, ChannelMarks.RING_RIGHT to reach.right)
                .flatMap { (at, peak) ->
                    val lift = base * RING_AMPLITUDE * gain * peak
                    listOf(base * at - lift, base * at + lift)
                }.filter { it > 0f })
            else -> none // spec measures level by pitch: it has no border in this sense
        }
    }

    /** The eight-sided figure in left and right, clockwise; a side nothing cuts is left out. */
    private fun figure(reach: SongReach): FloatArray {
        val l = reach.left
        val r = reach.right
        // A diagonal can never cut deeper than the tip of the nearer channel, nor stand past the corner.
        val s = (reach.sum / ROOT_HALF).coerceIn(maxOf(l, r), l + r)
        val d = (reach.difference / ROOT_HALF).coerceIn(maxOf(l, r), l + r)
        val points = floatArrayOf(
            s - r, r, l, s - l, // the corner where both are up: the sum cuts it
            l, l - d, d - r, -r, // left up, right down: the difference
            r - s, -r, -l, l - s,
            -l, d - l, r - d, r,
        )
        val kept = ArrayList<Float>(16)
        for (i in points.indices step 2) {
            val n = kept.size
            if (n >= 2 && near(kept[n - 2], points[i]) && near(kept[n - 1], points[i + 1])) continue
            kept += points[i]
            kept += points[i + 1]
        }
        if (kept.size > 2 && near(kept[0], kept[kept.size - 2]) && near(kept[1], kept[kept.size - 1])) {
            kept.removeAt(kept.size - 1)
            kept.removeAt(kept.size - 1)
        }
        return kept.toFloatArray()
    }

    private fun near(a: Float, b: Float) = kotlin.math.abs(a - b) < 1e-4f
}

/** Drawn straight over the scope, in the scope's own space, under every piece of chrome. */
@Composable
internal fun ScopeBorderOverlay(
    state: ScopeUiState,
    zooming: Boolean,
    rides: Boolean,
    gain: () -> Float,
) {
    val reduced = LocalReducedMotion.current
    // A color being picked shows its border, whatever the settings glass covers.
    val fullUp = state.borderPicking == 1 || ScopeBorder.shown(state.scopeBorder, zooming, rides)
    val songUp = state.borderPicking == 2 || ScopeBorder.shown(state.songBorder, zooming, rides)
    @Composable
    fun fade(up: Boolean) = animateFloatAsState(
        if (up) 1f else 0f, if (up) motionSpec(reduced, Motion.summon) else motionSpec(reduced, Motion.settle),
        label = "scopeBorder",
    )
    val full = fade(fullUp)
    val song = fade(songUp)
    if (!fullUp && !songUp && full.value == 0f && song.value == 0f) return
    var zoom by remember { mutableFloatStateOf(gain()) }
    // The zoom is the renderer's own, asked each frame while it moves and ten times a second while
    // it stands, so a border left on costs no frames over a still scope.
    LaunchedEffect(Unit) {
        var movedAt = 0L
        while (true) {
            val now = withFrameNanos { it }
            val next = gain()
            if (next != zoom) {
                zoom = next
                movedAt = now
            }
            // At rest it looks ten times a second, and a finger's zoom wakes it at once.
            if (now - movedAt > 500_000_000L) {
                val rested = state.gain
                withTimeoutOrNull(100) { snapshotFlow { state.gain }.first { it != rested } }
            }
        }
    }
    val heard = state.songReach
    val grow = motionSpec<Float>(reduced, Motion.sheet)
    val left = animateFloatAsState(heard?.left ?: 0f, grow, label = "reachL")
    val right = animateFloatAsState(heard?.right ?: 0f, grow, label = "reachR")
    val sum = animateFloatAsState(heard?.sum ?: 0f, grow, label = "reachSum")
    val difference = animateFloatAsState(heard?.difference ?: 0f, grow, label = "reachDiff")
    val path = remember { Path() }
    Canvas(Modifier.fillMaxSize().burnInWalk(reduced)) {
        val d = 1.dp.toPx()
        val quadrant = state.rotationPresentation.beamQuadrant
        fun outline(reach: SongReach, rgb: Int, alpha: Float) {
            if (alpha <= 0f) return
            val shape = ScopeBorder.shape(state.modeIndex, reach, zoom, quadrant, size.width, size.height)
            val ink = rgbColor(rgb).copy(alpha = alpha)
            for (loop in shape.loops) {
                path.rewind()
                for (i in loop.indices step 2) if (i == 0) path.moveTo(loop[0], loop[1]) else path.lineTo(loop[i], loop[i + 1])
                path.close()
                drawPath(path, ink, style = Stroke(d))
            }
            for (r in shape.radii) drawCircle(ink, r, Offset(size.width / 2f, size.height / 2f), style = Stroke(d))
        }
        outline(ScopeBorder.FULL_SCALE, state.scopeBorderColor, ScopeBorder.ALPHA * full.value)
        outline(
            SongReach(left.value, right.value, sum.value, difference.value),
            state.songBorderColor, ScopeBorder.SONG_ALPHA * song.value,
        )
    }
}
