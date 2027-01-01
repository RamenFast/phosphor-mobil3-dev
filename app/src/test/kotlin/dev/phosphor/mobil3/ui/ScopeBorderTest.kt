package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Ben, 2027-01-01: "show absolute scope borders", and one "for how far this song has actually gone".
class ScopeBorderTest {
    private val w = 1080f
    private val h = 2340f
    private val root = 0.70710677f

    private fun points(s: ScopeBorder.Shape) = s.loops.single().toList().chunked(2).map { (x, y) -> x to y }
    private fun reachOf(frames: List<Pair<Float, Float>>) = SongReach(
        frames.maxOf { abs(it.first) }, frames.maxOf { abs(it.second) },
        frames.maxOf { abs(it.first + it.second) * root }, frames.maxOf { abs(it.first - it.second) * root },
    )

    @Test fun fullScaleIsASquareInXyAndThatSquareOnItsTipInXy45() {
        val r = 1080f * 0.45f * 2f
        val xy = points(ScopeBorder.shape(0, ScopeBorder.FULL_SCALE, 2f, 0, w, h))
        assertEquals(4, xy.size)
        for ((x, y) in xy) {
            assertEquals(r, abs(x - w / 2f), 0.5f)
            assertEquals(r, abs(y - h / 2f), 0.5f)
        }
        val turned = points(ScopeBorder.shape(1, ScopeBorder.FULL_SCALE, 2f, 0, w, h))
        assertEquals(4, turned.size)
        // Mono at full scale stands straight up, root two of the radius from the middle.
        assertTrue(turned.any { (x, y) -> abs(x - w / 2f) < 0.5f && abs(h / 2f - y - r / root) < 0.5f })
        for ((x, y) in turned) assertEquals(r / root, hypot(x - w / 2f, y - h / 2f), 0.5f)
    }

    @Test fun theSongsOutlineHoldsEverySampleAndTouchesItsFurthest() {
        // A song with a tall middle and quiet sides.
        val frames = List(400) { i ->
            val m = kotlin.math.sin(i * 0.37f) * 0.6f
            val s = kotlin.math.sin(i * 1.13f) * 0.17f
            (m + s) to (m - s)
        }
        val reach = reachOf(frames)
        for (engine in 0..1) for (q in 0..3) {
            val gain = 1.3f
            val loop = points(ScopeBorder.shape(engine, reach, gain, q, w, h))
            assertEquals(8, loop.size)
            val r = 1080f * 0.45f * gain
            var closest = Float.MAX_VALUE
            for ((left, right) in frames) {
                // The engine's own placing (xy.rs), then the renderer's quarter turn (render.rs).
                val cw = if (q % 2 == 1) h else w
                val ch = if (q % 2 == 1) w else h
                val x = cw / 2f + (if (engine == 1) (left - right) * root else left) * r
                val y = ch / 2f - (if (engine == 1) (left + right) * root else right) * r
                val (px, py) = when (q) { 1 -> y to h - x; 2 -> (w - x) to (h - y); 3 -> (w - y) to x; else -> x to y }
                val turn = loop.indices.map { i ->
                    val (ax, ay) = loop[i]
                    val (bx, by) = loop[(i + 1) % loop.size]
                    ((bx - ax) * (py - ay) - (by - ay) * (px - ax)) / hypot(bx - ax, by - ay)
                }
                val inside = if (turn.sum() > 0f) turn.min() else -turn.max()
                assertTrue(inside > -0.6f, "face $engine turn $q: a sample is $inside outside")
                closest = minOf(closest, inside)
            }
            assertTrue(closest < 0.6f, "face $engine turn $q: nothing touches the line")
        }
    }

    @Test fun waveAndRingHaveTheirOwnLinesAndSpecHasNone() {
        val wave = ScopeBorder.shape(6, SongReach(0.5f, 1f, 1f, 1f), 1f, 0, w, h)
        assertEquals(2, wave.loops.size)
        assertEquals(h * 0.28f - h * 0.21f * 0.5f, wave.loops[0][1], 0.01f)
        assertEquals(h * 0.72f + h * 0.21f, wave.loops[1][5], 0.01f)
        val ring = ScopeBorder.shape(7, ScopeBorder.FULL_SCALE, 1f, 0, w, h)
        val want = listOf(0.15f, 0.33f, 0.27f, 0.45f).map { it * w }
        for ((a, b) in want.zip(ring.radii)) assertEquals(a, b, 0.01f)
        assertEquals(3, ScopeBorder.shape(7, ScopeBorder.FULL_SCALE, 3f, 0, w, h).radii.size) // the inmost has closed
        assertTrue(ScopeBorder.shape(8, ScopeBorder.FULL_SCALE, 1f, 0, w, h).loops.isEmpty())
        assertTrue(ScopeBorder.shape(0, SongReach(0f, 0f, 0f, 0f), 1f, 0, w, h).loops.isEmpty())
    }

    @Test fun aSongKeepsItsOwnReachAndAnotherStartsFromNothing() {
        val songs = SongReaches()
        val quiet = SongReach(0.2f, 0.2f, 0.25f, 0.1f)
        val loud = SongReach(0.9f, 0.8f, 1.1f, 0.3f)
        assertNull(songs.hear("a", loud, 0L)) // the last song's tail is not this one's
        assertEquals(quiet, songs.hear("a", quiet, 1_500L))
        assertEquals(SongReach(0.9f, 0.8f, 1.1f, 0.3f), songs.hear("a", loud, 2_000L))
        assertEquals(loud, songs.hear("a", quiet, 2_500L))
        assertNull(songs.hear("b", loud, 3_000L))
        assertEquals(quiet, songs.hear("b", quiet, 4_500L))
        assertEquals(loud, songs.hear("a", null, 5_000L)) // back again: it shows what it had
        assertNull(SongReach.of(null))
        assertNull(SongReach.of(floatArrayOf(1f, Float.NaN, 0f, 0f)))
    }

    @Test fun onStaysAutoComesWithTheDialAndOffNeverShows() {
        assertTrue(ScopeBorder.shown(0, zooming = false, rides = false))
        assertTrue(ScopeBorder.shown(1, zooming = true, rides = false) && ScopeBorder.shown(1, zooming = false, rides = true))
        assertTrue(!ScopeBorder.shown(1, zooming = false, rides = false) && !ScopeBorder.shown(2, zooming = true, rides = true))
        val state = ScopeUiState()
        assertEquals(listOf(1, 1), listOf(state.scopeBorder, state.songBorder))
    }
}
