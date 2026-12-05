package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The colour die's wiring, read from the sources: stored, archived, rolled per track, disarmed by a hand. */
class LightDieTest {
    @Test fun theDieStartsDisarmedAndIsStoredAndArchivedOnce() {
        assertFalse(ScopeUiState().lightRandomArmed)
        val activity = phase9Source("MainActivity.kt")
        assertEquals(1, Regex(Regex.escape("putBoolean(\"light_random_armed\", ui.lightRandomArmed)")).findAll(activity).count())
        assertEquals(1, Regex(Regex.escape("ui.lightRandomArmed = p.getBoolean(\"light_random_armed\", false)")).findAll(activity).count())
        val archive = phase9Source("settings/SettingsArchive.kt")
        assertEquals(1, Regex(Regex.escape("\"light_random_armed\" to Spec(Kind.BOOLEAN)")).findAll(archive).count())
    }

    @Test fun anArmedDieRollsNowAndThenWithTheCycleClockAmongThePresets() {
        val activity = phase9Source("MainActivity.kt")
        val track = activity.substringAfter("private fun acceptTrackTitle(").substringBefore("private fun armAndRollRandomMode(")
        // Since 2026-12-05 the CYCLE row's clock decides when: TRACK is each new song.
        assertTrue("if (onTrack && ui.lightRandomArmed) rollLight()" in track)
        val tap = activity.substringAfter("override fun tapLightRandom() {").substringBefore("override fun setFps(")
        assertTrue("ui.lightRandomArmed = !ui.lightRandomArmed" in tap)
        assertTrue("if (ui.lightRandomArmed) rollLight()" in tap)
        val roll = activity.substringAfter("private fun rollLight() {").substringBefore("override fun tapLightRandom()")
        // Its own colours leave the beam first, then a preset other than the one on glass is worn.
        assertTrue("val presetOnGlass = if (ui.customCount == 0) ui.beamIndex else -1" in roll)
        assertTrue(roll.indexOf("applyCustomBeam(ui.customColors, 0)") < roll.indexOf("applyBeam(dev.phosphor.mobil3.ui.rollBeamExcluding(presetOnGlass))"))
        assertTrue(roll.indexOf("applyCustomBeam(ui.customColors, 0)") >= 0)
    }

    @Test fun aColourChosenByHandDisarmsTheDieAndARollDoesNot() {
        val activity = phase9Source("MainActivity.kt")
        val pick = activity.substringAfter("override fun setBeam(index: Int) {").substringBefore("private fun rollLight()")
        assertTrue("ui.lightRandomArmed = false" in pick)
        val custom = activity.substringAfter("override fun setCustomBeam(").substringBefore("private fun applyCustomBeam(")
        assertTrue("if (count > 0) ui.lightRandomArmed = false" in custom)
        val roll = activity.substringAfter("private fun rollLight() {").substringBefore("override fun tapLightRandom()")
        assertFalse("setBeam(" in roll.replace("applyBeam(", ""))
        assertFalse("setCustomBeam(" in roll)
        assertTrue("fun tapLightRandom()" in phase9Source("ui/PhosphorScreen.kt"))
    }
}
