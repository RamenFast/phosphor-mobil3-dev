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
}
