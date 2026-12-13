package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The seek head between the player's reports. Clock times are the bar clock's seconds. */
class SeekGlideTest {
    private fun near(expected: Float, actual: Float, eps: Float = 0.5f) =
        assertTrue(abs(expected - actual) <= eps, "expected $expected, got $actual")

    @Test fun betweenReportsTheHeadMovesEveryFrameInsteadOfTwiceASecond() {
        val g = SeekGlide()
        g.report(60_000L, 240_000L, true, 10f)
        var last = g.at(10f, true)
        assertEquals(60_000f, last)
        // Thirty frames of a 60 Hz glass inside one half-second report.
        for (i in 1..30) {
            val now = g.at(10f + i / 60f, true)
            assertTrue(now > last, "frame $i stood still")
            near(1000f / 60f, now - last, 0.1f)
            last = now
        }
        near(60_500f, last)
        // The next report lands where the head already is: no step to see.
        g.report(60_500L, 240_000L, true, 10.5f)
        near(60_500f, g.at(10.5f, true))
        near(0.2521f, g.fraction(10.5f, true), 0.0001f)
    }

    @Test fun pausedOrWithMotionReducedTheHeadIsExactlyTheReport() {
        val g = SeekGlide()
        g.report(30_000L, 100_000L, false, 5f)
        assertEquals(30_000f, g.at(9f, true))
        g.report(30_000L, 100_000L, true, 9f)
        assertEquals(30_000f, g.at(9.4f, false))
        near(30_400f, g.at(9.4f, true))
    }

    @Test fun aReportThatRepeatsNeverPullsTheHeadBack() {
        val g = SeekGlide()
        g.report(10_000L, 100_000L, true, 0f)
        near(10_400f, g.at(0.4f, true))
        // A source whose position stands still says the same thing again and again.
        g.report(10_000L, 100_000L, true, 0.5f)
        near(10_600f, g.at(0.6f, true))
        g.report(10_000L, 100_000L, true, 1.0f)
        near(11_100f, g.at(1.1f, true))
    }

    @Test fun theHeadWaitsRatherThanGuessPastThreeMissedReports() {
        val g = SeekGlide()
        assertEquals(1500f, SeekGlide.LEAD_MAX_MS)
        g.report(10_000L, 100_000L, true, 0f)
        near(11_500f, g.at(1.5f, true))
        assertEquals(11_500f, g.at(2f, true))
        assertEquals(11_500f, g.at(60f, true))
        // And it never runs off the end of the track or behind its start.
        g.report(99_800L, 100_000L, true, 70f)
        assertEquals(100_000f, g.at(71f, true))
        assertEquals(1f, g.fraction(71f, true))
        assertEquals(99_800f, g.at(69f, true))
        assertEquals(0f, SeekGlide().fraction(3f, true))
    }

    @Test fun pauseBetweenReportsHoldsTheHeadWhereItIsDrawn() {
        val g = SeekGlide()
        g.report(20_000L, 100_000L, true, 0f)
        near(20_300f, g.at(0.3f, true))
        g.report(20_000L, 100_000L, false, 0.3f)
        near(20_300f, g.at(0.3f, true))
        near(20_300f, g.at(5f, true))
        // Play again from there.
        g.report(20_000L, 100_000L, true, 6f)
        near(20_500f, g.at(6.2f, true))
    }

    @Test fun aSeekPutsTheHeadThereAtOnceAndTheNextReportIsBelieved() {
        val g = SeekGlide()
        g.report(20_000L, 100_000L, true, 0f)
        g.jump(80_000L, 0.2f)
        near(80_000f, g.at(0.2f, true))
        near(80_100f, g.at(0.3f, true))
        // Even a report equal to the one before the seek moves the head: the player is the truth.
        g.report(20_000L, 100_000L, true, 0.5f)
        near(20_000f, g.at(0.5f, true))
    }

    @Test fun theWireReadsTheGlideWhereItIsDrawnAndTheFingerStillWins() {
        val console = phase8Source("ui/Console.kt").substringAfter("internal fun SeekRule(").substringBefore("internal fun Console(")
        assertTrue("glide.report(positionMs, durationMs, playing, clock.now())" in console)
        assertTrue("{ now -> if (scrub >= 0f) scrub else glide.fraction(now, !reduced) }" in console)
        assertTrue("glide.jump(to, clock.now())" in console)
        assertFalse("positionMs.toFloat() / durationMs" in console)
        val wire = phase8Source("ui/BarKeys.kt").substringAfter("internal fun Modifier.seekWire(")
        assertTrue("val now = clock.read()" in wire)
        assertTrue("val head = geometry.xAt(fraction(now))" in wire)
        assertTrue("playing = state.playing," in phase8Source("ui/Console.kt").substringAfter("internal fun Console("))
    }

    @Test fun theRestOfTheWireLeavesTheHeadWhereTheWaveHoldsItNotAStepBelow() {
        // Seen on the S25, 2026-12-13: the head rode the wave while the grey wire stayed flat, so on a
        // loud beat the two stood apart (the 2 px stair). The grey wire now starts at the held head.
        val wire = phase8Source("ui/BarKeys.kt").substringAfter("internal fun Modifier.seekWire(")
            .substringBefore("internal val TitleCapRoom")
        assertFalse("Offset(head, y), Offset(x1, y)" in wire)
        assertTrue("val held = y + lift(head)" in wire)
        assertTrue("scratch.moveTo(head, held)" in wire)
        assertTrue("scratch.lineTo(x1, y)" in wire)
        assertTrue(wire.indexOf("fun lift(") < wire.indexOf("val held = y + lift(head)"))
        assertTrue("val at = Offset(head, y + lift(head))" in wire)
    }
}
