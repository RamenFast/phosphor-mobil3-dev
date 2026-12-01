package dev.phosphor.mobil3.ui

import dev.phosphor.mobil3.settings.SettingsArchive
import org.junit.Test
import java.io.File
import kotlin.test.*

class HdrBeamPolicyTest {
    @Test fun aSavedBoostOutsideTheRangeIsBroughtInsideIt() {
        assertEquals(HdrBeamPolicy.MIN_BOOST, HdrBeamPolicy.boost(0f))
        assertEquals(3f, HdrBeamPolicy.boost(3f))
        assertEquals(HdrBeamPolicy.MAX_BOOST, HdrBeamPolicy.boost(40f))
        assertEquals(HdrBeamPolicy.DEFAULT_BOOST, HdrBeamPolicy.boost(Float.NaN))
        assertEquals(HdrBeamPolicy.DEFAULT_BOOST, HdrBeamPolicy.boost(Float.POSITIVE_INFINITY))
        assertFalse(HdrBeamPolicy.DEFAULT_ON)
    }

    @Test fun theSurfaceAsksForTheBoostWhenOnAndForNothingWhenOff() {
        assertEquals(4f, HdrBeamPolicy.surfaceRatio(true, 4f, 34))
        assertEquals(1f, HdrBeamPolicy.surfaceRatio(false, 4f, 34))
        assertEquals(HdrBeamPolicy.MAX_BOOST, HdrBeamPolicy.surfaceRatio(true, 99f, 36))
        assertNull(HdrBeamPolicy.surfaceRatio(true, 4f, 33))
        assertNull(HdrBeamPolicy.surfaceRatio(false, 4f, 29))
    }

    @Test fun theButtonSaysWhatTheRendererReports() {
        assertEquals("off", HdrBeamPolicy.chip(false, HdrBeamPolicy.STATE_ACTIVE))
        assertEquals("on", HdrBeamPolicy.chip(true, HdrBeamPolicy.STATE_ACTIVE))
        assertTrue(HdrBeamPolicy.chip(true, HdrBeamPolicy.STATE_NOT_OFFERED).contains("not offered"))
        assertTrue(HdrBeamPolicy.chip(true, HdrBeamPolicy.STATE_OFFERED).contains("starting"))
        assertTrue(HdrBeamPolicy.note(HdrBeamPolicy.STATE_NOT_OFFERED, 1f, 36).contains("does not offer"))
        assertTrue(HdrBeamPolicy.note(HdrBeamPolicy.STATE_ACTIVE, 2.44f, 36).contains("2.4 ×"))
        assertTrue(HdrBeamPolicy.note(HdrBeamPolicy.STATE_ACTIVE, Float.NaN, 36).contains("1.0 ×"))
        assertTrue(HdrBeamPolicy.note(HdrBeamPolicy.STATE_ACTIVE, 2f, 33).contains("cannot ask"))
    }

    @Test fun settingsExportCarriesBothKeysAndRejectsABoostOutsideTheRange() {
        val meta = listOf("dev.phosphor.mobil3", "2.0.0", "play", "2026-12-01T00:00:00Z")
        val ok = SettingsArchive.export(
            meta[0], meta[1], meta[2], meta[3],
            mapOf(HdrBeamPolicy.KEY_ON to true, HdrBeamPolicy.KEY_BOOST to 3f),
        )
        assertTrue(ok.json.contains("\"hdr_beam\""))
        assertTrue(ok.json.contains("\"hdr_boost\""))
        for (bad in listOf<Any>(0.5f, 9f, "3")) {
            assertFailsWith<SettingsArchive.ArchiveException> {
                SettingsArchive.export(
                    meta[0], meta[1], meta[2], meta[3],
                    mapOf(HdrBeamPolicy.KEY_BOOST to bad),
                )
            }
        }
    }

    @Test fun theActivityAppliesItOnLoadOnEverySurfaceAndTheSliderTurnsItOn() {
        val activity = File("src/main/kotlin/dev/phosphor/mobil3/MainActivity.kt").readText()
        val load = activity.substringAfter("ui.hdrBoost = dev.phosphor.mobil3.ui.HdrBeamPolicy.boost(")
        assertTrue(load.substringBefore("ui.viewLock").contains("applyHdrBeam()"))
        val surface = activity.substringAfter("override fun surfaceChanged(holder: SurfaceHolder")
            .substringBefore("override fun surfaceDestroyed")
        assertTrue(surface.contains("applyHdrSurfaceRatio()"))
        val slider = activity.substringAfter("override fun setHdrBoost(boost: Float) {")
            .substringBefore("\n    }\n")
        assertTrue(slider.contains("if (!ui.hdrBeam) {"))
        assertTrue(slider.contains("setHdrBeam(true)"))
        assertTrue(activity.contains("setExtendedRangeBrightness(control, ratio, ratio)"))
    }
}
