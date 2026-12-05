package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Where L and R stand on the scope. The places are checked against the engine's drawing
 * numbers (xy.rs point_of, waveform.rs baselines and ring radii) and the renderer's
 * quarter-turn map (render.rs), written out here by hand.
 */
class ChannelMarksTest {
    private val w = 1080f
    private val h = 2340f
    private val s = 0.70710677f

    private fun near(expected: Float, actual: Float, what: String) =
        assertTrue(abs(expected - actual) <= 0.01f, "$what: expected $expected, got $actual")

    private fun mark(engine: Int, q: Int, left: Boolean) =
        ChannelMarks.marks(engine, q, w, h).single { it.left == left }

    /** A full-scale sample on one channel, drawn the way the engine draws it, then turned as the renderer turns it. */
    private fun engineXy(rotate: Boolean, left: Float, right: Float, q: Int): Pair<Float, Float> {
        val cw = if (q % 2 == 1) h else w
        val ch = if (q % 2 == 1) w else h
        val radius = minOf(cw, ch) * 0.45f
        val horizontal = if (rotate) (left - right) * s else left
        val vertical = if (rotate) (left + right) * s else right
        val x = cw / 2f + horizontal * radius
        val y = ch / 2f - vertical * radius
        return when (q) {
            1 -> y to h - x
            2 -> w - x to h - y
            3 -> w - y to x
            else -> x to y
        }
    }

    @Test fun offByDefaultAndStoredUnderItsOwnKey() {
        assertFalse(ChannelMarks.DEFAULT)
        assertFalse(ScopeUiState().channelMarks)
        assertEquals("channel_marks", ChannelMarks.KEY)
    }

    @Test fun xyPutsLeftToTheRightAndRightUp() {
        val l = mark(0, 0, true)
        val r = mark(0, 0, false)
        near(540f + 1080f * 0.45f * 0.86f, l.x, "L x"); near(1170f, l.y, "L y")
        near(1f, l.dx, "L dx"); near(0f, l.dy, "L dy")
        near(540f, r.x, "R x"); near(1170f - 1080f * 0.45f * 0.86f, r.y, "R y")
        near(0f, r.dx, "R dx"); near(-1f, r.dy, "R dy")
    }

    @Test fun xy45RunsLeftUpToTheRightAndRightUpToTheLeft() {
        val l = mark(1, 0, true)
        val r = mark(1, 0, false)
        assertTrue(l.x > 540f && l.y < 1170f, "L is up and to the right of centre")
        assertTrue(r.x < 540f && r.y < 1170f, "R is up and to the left of centre")
        near(s, l.dx, "L dx"); near(-s, l.dy, "L dy")
        near(-s, r.dx, "R dx"); near(-s, r.dy, "R dy")
        // Mirror images of each other about the vertical, which is where mono draws.
        near(1080f - l.x, r.x, "mirror x"); near(l.y, r.y, "mirror y")
    }

    @Test fun everyMarkLiesOnItsChannelsOwnLineInEveryQuarterTurn() {
        for (q in 0..3) for (rotate in listOf(false, true)) for (left in listOf(true, false)) {
            val m = mark(if (rotate) 1 else 0, q, left)
            // The engine's point for this channel alone at 0.86 of full scale is the letter's place.
            val (x, y) = engineXy(rotate, if (left) 0.86f else 0f, if (left) 0f else 0.86f, q)
            near(x, m.x, "q$q rotate=$rotate left=$left x")
            near(y, m.y, "q$q rotate=$rotate left=$left y")
            // And a little more of the same channel moves the point the way the arrow says.
            val (x2, y2) = engineXy(rotate, if (left) 0.96f else 0f, if (left) 0f else 0.96f, q)
            val len = kotlin.math.hypot(x2 - x, y2 - y)
            near(m.dx, (x2 - x) / len, "q$q rotate=$rotate left=$left dx")
            near(m.dy, (y2 - y) / len, "q$q rotate=$rotate left=$left dy")
        }
    }

    @Test fun aQuarterTurnCarriesTheMarksCounterClockwiseAndKeepsThemOnTheGlass() {
        // xy, one quarter turn: the figure's right is now the glass's up.
        val l = mark(0, 1, true)
        near(0f, l.dx, "dx"); near(-1f, l.dy, "dy")
        near(540f, l.x, "x"); assertTrue(l.y < 1170f)
        val r = mark(0, 1, false)
        near(-1f, r.dx, "R dx"); near(0f, r.dy, "R dy")
        for (engine in listOf(0, 1, 6, 7)) for (q in -4..7) {
            val marks = ChannelMarks.marks(engine, q, w, h)
            assertEquals(2, marks.size, "engine $engine q$q")
            assertEquals(1, marks.count { it.left })
            for (m in marks) {
                assertTrue(m.x > 0f && m.x < w && m.y > 0f && m.y < h, "engine $engine q$q off the glass")
                near(1f, kotlin.math.hypot(m.dx, m.dy), "engine $engine q$q unit way")
            }
            assertEquals(ChannelMarks.marks(engine, Math.floorMod(q, 4), w, h), marks)
        }
    }

    @Test fun waveHasLeftOnTopAndRingHasLeftInside() {
        val wl = mark(6, 0, true)
        val wr = mark(6, 0, false)
        near(2340f * 0.28f, wl.y, "wave L"); near(2340f * 0.72f, wr.y, "wave R")
        assertEquals(wl.x, wr.x)
        near(-1f, wl.dy, "wave L grows up"); near(-1f, wr.dy, "wave R grows up")
        val rl = mark(7, 0, true)
        val rr = mark(7, 0, false)
        near(1170f - 1080f * 0.24f, rl.y, "ring L"); near(1170f - 1080f * 0.36f, rr.y, "ring R")
        assertTrue(rr.y < rl.y, "the right ring is the outer one")
        near(-1f, rl.dy, "ring grows outward at the top")
    }

    @Test fun aFaceWithNoLeftOrRightGetsNoMarks() {
        assertTrue(ChannelMarks.marks(8, 0, w, h).isEmpty(), "spectrum is one mixed trace")
        assertTrue(ChannelMarks.marks(99, 0, w, h).isEmpty())
        assertTrue(ChannelMarks.marks(0, 0, 0f, h).isEmpty())
        assertTrue(ChannelMarks.marks(0, 0, w, Float.NaN).isEmpty())
        // Every shipped face is either marked or knowingly unmarked.
        assertEquals(listOf(0, 1, 6, 7, 8), ScopeModeIds)
    }

    @Test fun theLettersStandUprightToTheViewer() {
        assertEquals(0f, ChannelMarks.letterTurn(0))
        assertEquals(-90f, ChannelMarks.letterTurn(1))
        assertEquals(-180f, ChannelMarks.letterTurn(2))
        assertEquals(-270f, ChannelMarks.letterTurn(3))
        assertEquals(-270f, ChannelMarks.letterTurn(-1))
    }

    @Test fun theViewersTurnIsReadFromWhicheverLockCarriesIt() {
        val p = RotationDetent::presentation
        // Scope locked, interface free (Ben's phone): the chrome carries the turn.
        for (cardinal in listOf(0, 90, 180, 270)) {
            val scopeLocked = p(false, RotationDetent.Presentation(), true, false, cardinal, 0)
            assertEquals(scopeLocked.chromeQuadrant, ChannelMarks.viewerQuadrant(scopeLocked))
            val uiLocked = p(false, RotationDetent.Presentation(), true, true, cardinal, 0)
            assertEquals(uiLocked.uprightQuadrant, ChannelMarks.viewerQuadrant(uiLocked))
            // Neither lock: Android turns the display itself, and the letters need no turn.
            assertEquals(0, ChannelMarks.viewerQuadrant(p(false, RotationDetent.Presentation(), false, false, cardinal, 0)))
        }
        assertEquals(1, ChannelMarks.viewerQuadrant(RotationDetent.Presentation(chromeQuadrant = 1)))
        assertEquals(3, ChannelMarks.viewerQuadrant(RotationDetent.Presentation(uiPlacementLocked = true, uprightQuadrant = 3)))
    }

    @Test fun theMarksAreDrawnInTheScopesOwnSpaceUnderTheChromeAndNotInPictureInPicture() {
        val screen = phase8Source("ui/PhosphorScreen.kt")
        val overlay = screen.indexOf("ChannelMarksOverlay(state, p)")
        assertTrue(overlay > screen.indexOf("if (state.pip) return@Box"))
        assertTrue(overlay < screen.indexOf(".uprightRotate(chromeQuadrant)"))
        assertEquals(1, Regex("ChannelMarksOverlay\\(").findAll(screen).count())
        val marks = phase8Source("ui/ChannelMarks.kt")
        assertTrue("if (!state.channelMarks) return" in marks)
        assertTrue("state.modeIndex, state.rotationPresentation.beamQuadrant, size.width, size.height," in marks)
        assertTrue("ChannelMarks.letterTurn(ChannelMarks.viewerQuadrant(state.rotationPresentation))" in marks)
        assertFalse(Regex("Color\\(0x|Color\\.(Black|White|Red)").containsMatchIn(marks))
    }
}
