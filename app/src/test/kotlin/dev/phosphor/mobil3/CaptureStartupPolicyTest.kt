package dev.phosphor.mobil3

import dev.phosphor.mobil3.CaptureStartupPolicy.Open
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CaptureStartupPolicyTest {
    private fun open(
        idle: Boolean = true, onStartup: Boolean = false, last: String? = "none", consent: Boolean = true,
    ) = CaptureStartupPolicy.atOpen(idle, onStartup, last, consent)

    @Test fun aSourceAlreadyChosenIsLeftAlone() {
        for (last in listOf("capture", "mic", "none", null)) {
            assertEquals(Open.NOTHING, open(idle = false, onStartup = true, last = last, consent = false))
            assertEquals(Open.NOTHING, open(idle = false, onStartup = false, last = last))
        }
    }

    @Test fun recordOnStartupStartsCaptureWhateverCameLast() {
        for (last in listOf("capture", "mic", "none", "deck", null)) {
            assertEquals(Open.CAPTURE, open(onStartup = true, last = last, consent = true), "last=$last")
            assertEquals(Open.CAPTURE, open(onStartup = true, last = last, consent = false), "last=$last")
        }
    }

    @Test fun withoutItCaptureThatMustAskStaysQuiet() {
        assertEquals(Open.NOTHING, open(last = "capture", consent = true))
    }

    @Test fun withoutItCaptureThatAsksNothingComesBack() {
        assertEquals(Open.CAPTURE, open(last = "capture", consent = false))
    }

    @Test fun theMicComesBackAsBefore() {
        assertEquals(Open.MIC, open(last = "mic", consent = true))
        assertEquals(Open.MIC, open(last = "mic", consent = false))
    }

    @Test fun filesAndNothingStayExplicit() {
        for (last in listOf("none", "deck", "", null)) {
            assertEquals(Open.NOTHING, open(last = last, consent = false), "last=$last")
        }
    }

    @Test fun theActivityAsksThePolicyOncePerProcessAndSavesTheSwitchAtOnce() {
        val path = "src/main/kotlin/dev/phosphor/mobil3/MainActivity.kt"
        val activity = listOf(File(path), File("app", path)).first { it.isFile }.readText()
        val resume = activity.substringAfter("override fun onResume()").substringBefore("override fun onPictureInPictureModeChanged(")
        assertTrue("if (taskIsCurrent() && !lastSourceReopened) {" in resume)
        assertTrue("CaptureStartupPolicy.atOpen(" in resume)
        assertTrue("captureOnStartup = ui.captureOnStartup" in resume)
        val setter = activity.substringAfter("override fun setCaptureOnStartup(on: Boolean) {").substringBefore("override fun setFps(")
        assertTrue("prefs().edit { putBoolean(\"capture_on_startup\", on) }" in setter)
    }
}
