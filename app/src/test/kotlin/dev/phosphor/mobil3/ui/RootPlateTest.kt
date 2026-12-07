package dev.phosphor.mobil3.ui

import java.io.File
import org.junit.Test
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

    @Test fun theStatusLineIsShownOnlyWhenItSaysSomething() {
        assertFalse(RootPlatePolicy.statusShown(false, false, ""))
        assertFalse(RootPlatePolicy.statusShown(true, true, ""))
        assertFalse(RootPlatePolicy.statusShown(false, false, "Off · no helper is probed"))
        assertFalse(RootPlatePolicy.statusShown(false, false, "Off · root owner is retiring"))
        assertTrue(RootPlatePolicy.statusShown(false, true, "Checking existing KernelSU authorization · no audio capture"))
        assertTrue(RootPlatePolicy.statusShown(true, false, "Enabled · 16 kHz mono · duplicated mono"))
        assertTrue(RootPlatePolicy.statusShown(false, false, "Retry root capture, or explicitly choose standard capture"))
    }

    @Test fun theSwitchStandsInTheSourceRoomForEveryoneAndSaysWhatItIsFirst() {
        val room = ui("SourceRoom.kt")
        val detail = room.substringAfter("private fun SourceDetail(").substringBefore("internal object RootPlatePolicy")
        assertTrue("RootPlate(rootOn, rootBusy, frame, beam, reduced)" in detail)
        assertFalse("bestiaryFound" in room)
        // Off, a press opens the disclosure; only its confirming plate asks for the check.
        assertTrue("rootAsk = !rootAsk" in detail)
        assertTrue(Regex("""onConfirm = \{\s+rootAsk = false\s+actions\.setRootCapture\(true\)""").containsMatchIn(detail))
        assertTrue(detail.indexOf("setRootCapture(true)") == detail.lastIndexOf("setRootCapture(true)"))
        val disclosure = room.substringAfter("private fun RootDisclosure(")
        for (said in listOf(
            "not an Android recording prompt", "The app stays \" +\n                \"unprivileged",
            "KernelSU 32525 / UAPI 2 / flags 5", "16 kHz mono", "bypass NO_SYSTEM_CAPTURE",
            "\"PROFILE CONFIRMED · CHECK AUTHORIZATION\"", "\"NOT NOW\"", "\"ROOT MANAGER\"",
        )) assertTrue(said in disclosure, said)
        assertTrue("\"Root capture, for rooted phones, \$spoken\"" in room)
        assertTrue("\" · rooted phones\"" in room)
    }

    @Test fun theManualTellsOfTheSwitchAndHoldsNoKeyForIt() {
        val manual = ui("ManualSheet.kt")
        for (gone in listOf("onRootCapture", "onRootManager", "rootDisclosure", "CHECK AUTHORIZATION")) {
            assertFalse(gone in manual, gone)
        }
        assertTrue("SOURCE also has a ROOT CAPTURE switch" in manual)
        assertFalse("onRootCapture" in ui("PhosphorScreen.kt"))
    }
}
