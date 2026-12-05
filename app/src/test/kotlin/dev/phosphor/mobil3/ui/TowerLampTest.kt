package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The lamp in the tower's room: steady, and now and then a rhythm that can be read back. */
class TowerLampTest {
    @Test fun theLampBurnsSteadyMostOfTheTime() {
        assertEquals(1f, TowerLamp.glow(0f))
        assertEquals(1f, TowerLamp.glow(12f))
        assertEquals(1f, TowerLamp.glow(-1f - TowerLamp.lasts), "a clock before zero is still a clock")
        assertTrue(TowerLamp.lasts < TowerLamp.EVERY_S / 2f, "the rhythm is the smaller part of every turn")
        assertTrue(TowerLamp.lasts > 8f, "and long enough to be noticed")
    }

    @Test fun theRhythmReadsBackAsItWasWritten() {
        val start = TowerLamp.EVERY_S - TowerLamp.lasts
        val read = StringBuilder()
        var up = 0
        var dark = 0
        for (i in TowerLamp.marks.indices) {
            val lit = TowerLamp.glow(start + (i + 0.5f) * TowerLamp.UNIT_S) == 1f
            assertEquals(TowerLamp.marks[i], lit, "unit $i")
            if (lit) {
                if (dark >= 3 && read.isNotEmpty()) read.append(' ')
                dark = 0
                up++
            } else {
                if (up > 0) read.append(if (up >= 3) '-' else '.')
                up = 0
                dark++
            }
        }
        assertEquals(TowerLamp.SIGN, read.toString())
        assertEquals(TowerLamp.LOW, TowerLamp.glow(start + 0.5f * TowerLamp.UNIT_S), "it opens on dark")
        assertEquals(TowerLamp.glow(start + 1f), TowerLamp.glow(start + 1f + TowerLamp.EVERY_S), "and comes round again")
    }

    @Test fun whatComesBackFollowsTheRhythmAndNeverTalksOverIt() {
        val unit = TowerLamp.UNIT_S
        // Nothing comes back before the lamp has kept its rhythm once.
        for (i in 0 until (TowerLamp.EVERY_S / unit).toInt()) {
            assertEquals(0f, TowerLamp.back((i + 0.5f) * unit), "first turn, unit $i")
        }
        assertEquals(0f, TowerLamp.back(-5f), "nor on a clock before zero")
        for (turn in 1..3) {
            val start = turn * TowerLamp.EVERY_S
            val read = StringBuilder()
            var up = 0
            var dark = 0
            for (i in 0..TowerLamp.backMarks.size) {
                val t = start + (i + 0.5f) * unit
                val lit = TowerLamp.back(t) == 1f
                if (lit) assertEquals(1f, TowerLamp.glow(t), "the lamp is steady while it is answered, turn $turn unit $i")
                if (lit) {
                    if (dark >= 3 && read.isNotEmpty()) read.append(' ')
                    dark = 0
                    up++
                } else {
                    if (up > 0) read.append(if (up >= 3) '-' else '.')
                    up = 0
                    dark++
                }
            }
            assertEquals(TowerLamp.BACK, read.toString(), "turn $turn")
            assertEquals(0f, TowerLamp.back(start + 0.5f * unit), "it waits a moment first")
        }
        val lasts = TowerLamp.backMarks.size * unit
        assertTrue(lasts < TowerLamp.EVERY_S - TowerLamp.lasts, "the answer is over before the next rhythm opens")
        assertTrue(lasts < 7f, "and it is brief")
    }
}
