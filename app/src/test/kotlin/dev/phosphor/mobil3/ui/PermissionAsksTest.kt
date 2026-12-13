package dev.phosphor.mobil3.ui

import java.io.File
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Ben, 2026-12-13: "Remove the \"grant\" box, when an event like that is triggered and a permission is needed
 * just pop up the android screen record prompt." Both boxes went: the notification-access row under the
 * plates, and the panel that stood before Android's recording question. The "?" panel stays.
 */
class PermissionAsksTest {
    private val root = sequenceOf(File("."), File(".."))
        .first { File(it, "rust/src/render.rs").isFile }

    private fun main(name: String) = File(root, "app/src/main/kotlin/dev/phosphor/mobil3/$name").readText()

    @Test fun everythingPlayingGoesStraightToAndroidsQuestion() {
        val room = main("ui/SourceRoom.kt")
        assertTrue(Regex("""val startCapture = \{\s+onFilesPicked\(false\)\s+actions\.startCapture\(\)\s+\}""").containsMatchIn(room))
        for (gone in listOf("CONSENT", "about to say", "\"CONTINUE\"", "asking", "captureConsentNeeded")) {
            assertFalse(gone in room, gone)
        }
        val why = room.substringAfter("private fun WhyPanel(").substringBefore("fun SourceDetail(")
        assertTrue("FlatKey(\"CLOSE\", rp, onClick = onClose)" in why)
        assertTrue("if (panel == SourcePanel.WHY) {" in room)
    }

    @Test fun theGrantRowIsGoneAndTheSwitchOpensOnceWhenCaptureFirstFlows() {
        val room = main("ui/SourceRoom.kt")
        for (gone in listOf("grant…", "NOTIFICATION ACCESS", "openCaptureMetadataSettings", "captureMetadataAccess")) {
            assertFalse(gone in room, gone)
        }
        val activity = main("MainActivity.kt")
        val flowing = activity.substringAfter("CaptureService.STATE_FLOWING -> {").substringBefore("}")
        assertTrue("askTrackNamesOnce()" in flowing)
        val once = activity.substringAfter("private fun askTrackNamesOnce() {").substringBefore("\n    }\n")
        assertTrue("if (!taskIsCurrent() || isInPictureInPictureMode) return" in once)
        assertTrue("if (ui.captureMetadataAccess || runtimePrefs().getBoolean(\"track_names_asked\", false)) return" in once)
        assertTrue(once.indexOf("putBoolean(\"track_names_asked\", true)") < once.indexOf("openCaptureMetadataSettings()"))
        assertTrue("\"track_names_asked\"," in main("PhosphorApplication.kt"))
        assertFalse("grant…" in main("ui/Manual.kt"))
    }
}
