package dev.phosphor.mobil3.ui

import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * ROOT CAPTURE is a labelled switch in the SOURCE room, not a secret in the manual (Ben, 2026-12-06: "keep it
 * and make the root capture a clear supported feature ... we'll just lable it clearly and see").
 */
class RootPlateTest {
    private val root = sequenceOf(File("."), File(".."))
        .first { File(it, "rust/src/render.rs").isFile }

    private fun ui(name: String) = File(root, "app/src/main/kotlin/dev/phosphor/mobil3/ui/$name").readText()

    @Test fun thePlateSaysItsStateInOneWordAndTheCauseIsSpokenNotWritten() {
        assertEquals("OFF", RootPlatePolicy.word(false, false, ""))
        assertEquals("OFF", RootPlatePolicy.word(false, false, "Off · no helper is probed"))
        assertEquals("OFF", RootPlatePolicy.word(false, false, "Off · root owner is retiring"))
        assertEquals("CHECK", RootPlatePolicy.word(false, true, "Checking existing KernelSU authorization · no audio capture"))
        assertEquals("ON", RootPlatePolicy.word(true, false, "Enabled · 48 kHz stereo"))
        val refused = "Unsupported provider/profile: unsupported_provider: Info { version: 32687, flags: 5, features: 5, " +
            "uapi_version: 5 }. This build requires KernelSU 32525/UAPI 2 or 32687/UAPI 5, flags 5, and an existing Default/inherited profile. " +
            "Use standard capture instead"
        assertEquals("REFUSED", RootPlatePolicy.word(false, false, refused))
        assertEquals("DENIED", RootPlatePolicy.word(false, false, "Authorization unavailable: ksu_grant. In the existing KernelSU manager, verify"))
        assertEquals("FAILED", RootPlatePolicy.word(false, false, "Retry root capture, or explicitly choose standard capture"))
        assertEquals("off", RootPlatePolicy.spoken(false, false, ""))
        assertEquals("checking", RootPlatePolicy.spoken(false, true, "Checking"))
        assertEquals("on", RootPlatePolicy.spoken(true, false, "Enabled"))
        assertEquals("refused. $refused", RootPlatePolicy.spoken(false, false, refused))
        // Ben, 2026-12-06, on a screenshot with the paragraphs under the plates circled: "Remove all that
        // unnecessary text please ... we don't ever want text bloat in the final application."
        val detail = ui("SourceRoom.kt").substringAfter("private fun SourceDetail(").substringBefore("internal object RootPlatePolicy")
        for (gone in listOf("captureStatus", "captureFix", "rootCaptureStatus, if", "Standard capture uses", "Root input:", "comes back by itself")) {
            assertFalse(gone in detail, gone)
        }
    }

    @Test fun theSwitchStandsInTheSourceRoomForEveryoneAndSaysWhatItIsFirst() {
        val room = ui("SourceRoom.kt")
        val detail = room.substringAfter("private fun SourceDetail(").substringBefore("internal object RootPlatePolicy")
        assertTrue("RootPlate(rootOn, rootBusy, state.rootCaptureStatus, frame, beam, reduced)" in detail)
        assertFalse("bestiaryFound" in room)
        // Off, a press opens the disclosure; only its confirming plate asks for the check.
        assertTrue("rootAsk = !rootAsk" in detail)
        assertTrue(Regex("""onConfirm = \{\s+rootAsk = false\s+actions\.setRootCapture\(true\)""").containsMatchIn(detail))
        assertTrue(detail.indexOf("setRootCapture(true)") == detail.lastIndexOf("setRootCapture(true)"))
        val disclosure = room.substringAfter("private fun RootDisclosure(").substringBefore("fun LinkCard(")
        for (said in listOf("drawTurtle(", "“this is fine”", "\"TURN ON\"", "\"NOT NOW\"", "\"ROOT MANAGER\"")) {
            assertTrue(said in disclosure, said)
        }
        // Ben, 2026-12-13: with the box open ROOT MANAGER stood twice. The box keeps its own only while the
        // row under it (root capture running, not live) shows none, so a failed check still leaves a door.
        assertTrue("manager = !(state.captureRoot && !state.live)" in detail)
        assertTrue("if (manager) WordPlate(\"ROOT MANAGER\"" in disclosure)
        // The condition mirrors the row's: it stands for rootOn || captureRoot and holds its manager while not live.
        assertTrue("if (rootOn || state.captureRoot) {" in detail)
        assertTrue(Regex("""if \(!state\.live\) \{[^}]*"RETRY ROOT"[\s\S]*?"ROOT MANAGER"""").containsMatchIn(detail))
        // Ben's 👍 on 2026-12-13: the KernelSU paragraphs go, under the no-text-bloat rule above. If the Play
        // declaration, made once root capture works, needs words in the app, they are written then.
        for (gone in listOf("Prose(", "KernelSU", "Default/inherited profile", "NO_SYSTEM_CAPTURE", "PROFILE CONFIRMED")) {
            assertFalse(gone in disclosure, gone)
        }
        assertTrue("\"Root capture, for rooted phones, \$spoken\"" in room)
        assertTrue("\" · rooted phones\"" in room)
    }

    @Test fun theManualTellsOfTheSwitchAndHoldsNoKeyForIt() {
        val manual = ui("Manual.kt")
        for (gone in listOf("onRootCapture", "onRootManager", "rootDisclosure", "CHECK AUTHORIZATION")) {
            assertFalse(gone in manual, gone)
        }
        assertTrue("SOURCE also has a ROOT CAPTURE switch" in manual)
        assertFalse("onRootCapture" in ui("PhosphorScreen.kt"))
    }
}
