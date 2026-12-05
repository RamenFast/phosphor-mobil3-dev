package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CycleClockTest {
    // Ben, 2026-12-05: "when random color is selected \"cycle timer/track\" greys out.
    // People should be able to have random faces, colors, given that they clicked the
    // random die and set cycle to something they like."
    @Test fun anArmedDieGivesTheClockWorkAsTwoColoursDo() {
        assertFalse(CycleClock.alive(customCount = 0, lightDie = false, faceDie = false))
        assertFalse(CycleClock.alive(customCount = 1, lightDie = false, faceDie = false))
        assertTrue(CycleClock.alive(customCount = 2, lightDie = false, faceDie = false))
        assertTrue(CycleClock.alive(customCount = 0, lightDie = true, faceDie = false))
        assertTrue(CycleClock.alive(customCount = 0, lightDie = false, faceDie = true))
        assertTrue(CycleClock.runs(on = true, customCount = 0, lightDie = true, faceDie = false))
        assertFalse(CycleClock.runs(on = false, customCount = 3, lightDie = true, faceDie = true))
        assertFalse(CycleClock.runs(on = true, customCount = 1, lightDie = false, faceDie = false))
    }

    @Test fun offHoldsEverythingTimerAndTrackEachMoveOnTheirOwnBeat() {
        // The engine walks by itself only on a running timer.
        assertFalse(CycleClock.nativePerTrack(on = true, perTrack = false))
        assertTrue(CycleClock.nativePerTrack(on = true, perTrack = true))
        assertTrue(CycleClock.nativePerTrack(on = false, perTrack = false))
        assertTrue(CycleClock.nativePerTrack(on = false, perTrack = true))
        // A new song steps only a running TRACK clock.
        assertTrue(CycleClock.stepsOnTrack(on = true, perTrack = true))
        assertFalse(CycleClock.stepsOnTrack(on = true, perTrack = false))
        assertFalse(CycleClock.stepsOnTrack(on = false, perTrack = true))
        // The dice take the timer only while one is armed and the clock runs on TIMER.
        assertTrue(CycleClock.diceOnTimer(on = true, perTrack = false, lightDie = true, faceDie = false))
        assertTrue(CycleClock.diceOnTimer(on = true, perTrack = false, lightDie = false, faceDie = true))
        assertFalse(CycleClock.diceOnTimer(on = true, perTrack = false, lightDie = false, faceDie = false))
        assertFalse(CycleClock.diceOnTimer(on = true, perTrack = true, lightDie = true, faceDie = true))
        assertFalse(CycleClock.diceOnTimer(on = false, perTrack = false, lightDie = true, faceDie = true))
        assertEquals(3000L, CycleClock.legMs(3f))
        assertEquals(100L, CycleClock.legMs(0.01f))
        assertEquals(60000L, CycleClock.legMs(600f))
    }

    @Test fun aPhoneFromBeforeTheSwitchKeepsItsDiceRollingWithEachSong() {
        // Only dice to move, no switch stored yet: the old per-song roll is kept.
        assertTrue(CycleClock.inheritedPerTrack(false, storedPerTrack = false, customCount = 0, lightDie = true, faceDie = false))
        assertTrue(CycleClock.inheritedPerTrack(false, storedPerTrack = false, customCount = 1, lightDie = false, faceDie = true))
        // Colours of one's own already use the row: its stored choice stands.
        assertFalse(CycleClock.inheritedPerTrack(false, storedPerTrack = false, customCount = 2, lightDie = false, faceDie = true))
        // No die armed, or the switch already stored: the stored choice stands.
        assertFalse(CycleClock.inheritedPerTrack(false, storedPerTrack = false, customCount = 0, lightDie = false, faceDie = false))
        assertFalse(CycleClock.inheritedPerTrack(true, storedPerTrack = false, customCount = 0, lightDie = true, faceDie = true))
        assertTrue(CycleClock.inheritedPerTrack(true, storedPerTrack = true, customCount = 0, lightDie = false, faceDie = false))
    }

    @Test fun theRowAndTheActivityBothAskTheOneClock() {
        val light = phase8Source("ui/LightSheet.kt")
        assertTrue("val alive = CycleClock.alive(state.customCount, state.lightRandomArmed, state.randomModeArmed)" in light)
        assertTrue("val cycles = alive && state.cycleOn" in light)
        assertTrue("onClick = { onCycleOn(!state.cycleOn) }" in light)
        assertEquals(2, Regex("if \\(!state\\.cycleOn\\) onCycleOn\\(true\\)").findAll(light).count())
        assertFalse("enabled = cycles" in light)
        val main = phase8Source("MainActivity.kt")
        assertTrue("if (CycleClock.stepsOnTrack(ui.cycleOn, ui.cyclePerTrack)) PhosphorNative.cycleAdvance()" in main)
        assertTrue("if (onTrack && ui.randomModeArmed) rollRandomMode()" in main)
        assertTrue("if (onTrack && ui.lightRandomArmed) rollLight()" in main)
        assertTrue("PhosphorNative.setBeamCycle(seconds, CycleClock.nativePerTrack(ui.cycleOn, perTrack))" in main)
        assertTrue("prefs().edit { putBoolean(\"cycle_on\", on) }" in main)
        assertTrue("tick.removeCallbacks(diceLeg)" in main.substringAfter("override fun onStop()").substringBefore("override fun "))
        assertEquals(4, Regex("armDiceClock\\(\\)\n").findAll(main.substringAfter("class MainActivity")).count() - 1)
    }
}
