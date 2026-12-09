package dev.phosphor.mobil3

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** The decision is tested here. The restart itself and the closed door are device facts. */
class RootRestartTest {
    private fun source(path: String): String = listOf(File(path), File("app", path), File("..", path)).first { it.isFile }.readText()
    private fun main(name: String) = source("src/main/kotlin/dev/phosphor/mobil3/$name.kt")
    private val blocked = RootCapturePolicy.DOOR_BLOCKED

    @Test fun aBootGetsOneRestartByItselfAndAPressAlwaysGetsOne() {
        assertTrue(RootRestart.heals(blocked, boot = 7, tried = 6, byHand = false))
        assertTrue(RootRestart.heals(blocked, boot = 7, tried = -1, byHand = false))
        assertFalse(RootRestart.heals(blocked, boot = 7, tried = 7, byHand = false))
        assertTrue(RootRestart.heals(blocked, boot = 7, tried = 7, byHand = true))
    }

    @Test fun noOtherFailureRestartsTheApp() {
        for (cause in listOf(null, "", "ksu_fd_unavailable: Operation not permitted", "ksu_grant_root", "Root authorization or startup timed out")) {
            assertFalse(RootRestart.heals(cause, boot = 7, tried = 6, byHand = false))
            assertFalse(RootRestart.heals(cause, boot = 7, tried = 6, byHand = true))
        }
    }

    @Test fun theLauncherCatchesTheTrapAndSaysTheSameWord() {
        assertTrue(source("root-helper/native/src/lib.rs").contains("pub const DOOR_BLOCKED: &str = \"$blocked\";"))
        val setup = source("root-helper/native/src/platform.rs").substringAfter("fn setup()").substringBefore("pub fn run()")
        val caught = setup.indexOf("signal(31, door_trapped as *const () as usize);")
        val call = setup.indexOf("ARM64_SYS_REBOOT as c_long")
        val released = setup.indexOf("signal(31, 0);")
        val said = setup.indexOf("return Err(DOOR_BLOCKED.into());")
        assertTrue(caught in 0 until call && call < released && released < said)
        assertTrue(said < setup.indexOf("ksu_fd_unavailable"))
    }

    @Test fun theStatusLineCarriesTheWordTheActivityReads() {
        // RootCaptureSettings holds a main-thread Handler, so its line is read from source here.
        assertTrue(main("RootCaptureSettings").substringAfter("cause.contains(RootCapturePolicy.DOOR_BLOCKED) ->").substringBefore("\n        cause.contains(\"ksu_fd\")").contains("\$cause"))
        val activity = main("MainActivity")
        assertTrue(activity.contains("if (!cause.contains(RootCapturePolicy.DOOR_BLOCKED)) return false"))
        assertTrue(activity.contains("if (RootRestart.attempt(this, cause, rootDoorShown, after)) return true"))
        assertTrue(activity.contains("status.state == CaptureService.STATE_ERROR && rootDoorBlocked(status.fix, RootRestart.CAPTURE)"))
        assertTrue(activity.contains("RootCaptureSettings.takeDoorBlocked() && rootDoorBlocked(RootCapturePolicy.DOOR_BLOCKED, RootRestart.ENABLE)"))
    }

    @Test fun theRestartLivesInItsOwnProcessAndItsNotesStayOnTheDevice() {
        val entry = source("src/main/AndroidManifest.xml").substringAfter("android:name=\".RestartActivity\"").substringBefore("/>")
        assertTrue(entry.contains("android:process=\":restart\""))
        assertTrue(entry.contains("android:exported=\"false\""))
        val restart = main("RootRestart")
        assertTrue(restart.contains("PhosphorApplication.RUNTIME_PREFERENCES_NAME"))
        assertFalse(restart.contains("PhosphorApplication.PREFERENCES_NAME"))
        assertTrue(restart.indexOf("putInt(TRIED_BOOT, boot)") < restart.indexOf("activity.startActivity("))
        assertTrue(main("PhosphorApplication").contains("if (getProcessName().endsWith(\":restart\")) return"))
    }
}
