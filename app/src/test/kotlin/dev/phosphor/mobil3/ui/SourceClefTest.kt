package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The clef on the EVERYTHING PLAYING card: one unbroken line of short chords, inside its own box. */
class SourceClefTest {
    private val line = SourceClef.line

    @Test fun theLineRunsFromTheCurlToTheHookWithoutABreak() {
        assertEquals(0, line.size % 2)
        val n = line.size / 2
        assertEquals(133, n, "22 spans of 6 chords, and the last point")
        assertEquals(0.02f, line[0]); assertEquals(0.42f, line[1])
        assertEquals(-0.28f, line[2 * n - 2]); assertEquals(1.1f, line[2 * n - 1])
        for (i in 1 until n) {
            val step = hypot(line[2 * i] - line[2 * i - 2], line[2 * i + 1] - line[2 * i - 1])
            assertTrue(step > 0f && step < 0.14f, "chord $i is $step long")
        }
    }

    @Test fun itStaysInsideItsBoxAndReachesAllOfIt() {
        var left = 0f; var right = 0f; var top = 0f; var bottom = 0f
        for (i in 0 until line.size / 2) {
            val x = line[2 * i]
            val y = line[2 * i + 1]
            assertTrue(abs(x) <= 0.56f, "x $x at $i")
            assertTrue(abs(y) <= 1.3f, "y $y at $i")
            left = minOf(left, x); right = maxOf(right, x); top = minOf(top, y); bottom = maxOf(bottom, y)
        }
        assertTrue(left < -0.45f && right > 0.4f, "the belly is $left to $right wide")
        assertTrue(top < -1.2f && bottom > 1.2f, "it stands from $top to $bottom")
        // The dot sits where the hook ends.
        val n = line.size / 2
        assertTrue(hypot(SourceClef.DOT_X - line[2 * n - 2], SourceClef.DOT_Y - line[2 * n - 1]) < SourceClef.DOT_R)
    }
}
