package dev.phosphor.mobil3.ui

import org.junit.Test
import java.io.File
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
        // A preset other than the one on glass fades in over one leg (Ben, 2026-12-13: "the transitions
        // are abrupt rather than smooth like with custom colors"). The fade is sent before the beam's own
        // colours leave, so it starts from the colour on the glass.
        assertTrue("val presetOnGlass = if (ui.customCount == 0) ui.beamIndex else -1" in roll)
        assertTrue("val index = dev.phosphor.mobil3.ui.rollBeamExcluding(presetOnGlass)" in roll)
        assertTrue(roll.indexOf("PhosphorNative.fadeBeamColor(index)") in 0 until roll.indexOf("applyCustomBeam(ui.customColors, 0)"))
        assertFalse("applyBeam(" in roll)
    }

    @Test fun theRendererFadesARolledPresetInOverOneLegAndAHandPickCutsAtOnce() {
        // Source evidence of the native path, not native execution: the S25 shows the fade.
        fun repo(path: String) = listOf(File(path), File("../$path")).first { it.isFile }.readText()
        assertTrue("Java_dev_phosphor_mobil3_PhosphorNative_fadeBeamColor" in repo("rust/src/jni_glue.rs"))
        assertTrue("external fun fadeBeamColor(index: Int)" in phase9Source("PhosphorNative.kt"))
        val render = repo("rust/src/render.rs")
        val fade = render.substringAfter("Cmd::FadeBeamColor(i) => {").substringBefore("Cmd::SetTargetFps")
        assertTrue("Some((shown, std::time::Instant::now()))" in fade)
        assertTrue("if reduced_motion {" in fade)
        val pick = render.substringAfter("Cmd::SetBeamColor(i) => {").substringBefore("Cmd::FadeBeamColor")
        assertTrue("preset_fade = None;" in pick)
        val preset = render.substringAfter("// A preset, or the colour die's fade into one.").substringBefore("// The graticule follows")
        assertTrue("let t = t0.elapsed().as_secs_f32() / cycle_secs;" in preset)
        assertTrue("fade_theme(from, to, smoothstep(t))" in preset)
        assertTrue("shown = theme;" in preset)
        assertTrue("BEAM_RGB.store(pack_rgb(theme.beam_color), Ordering::Relaxed);" in preset)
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
