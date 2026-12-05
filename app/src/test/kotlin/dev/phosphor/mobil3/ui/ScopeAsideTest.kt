package dev.phosphor.mobil3.ui

import androidx.compose.ui.unit.IntRect
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the scope stands while a key's room is open, on a 1080 by 2340 glass at density 3. */
class ScopeAsideTest {
    private val min = 288 // ScopeAside.MIN_SIDE_DP at density 3

    private val root = sequenceOf(File("."), File(".."))
        .first { File(it, "rust/src/render.rs").isFile }

    private fun source(path: String) = File(root, path).readText()

    @Test fun uprightTheScopeStandsAboveTheRoom() {
        val pane = IntRect(42, 1041, 1038, 2096)
        assertEquals(IntRect(0, 0, 1080, 1041), ScopeAside.seat(1080, 2340, pane, wide = false, min))
    }

    @Test fun sidewaysTheScopeStandsLeftOfTheRoom() {
        // The room leaves the scope a whole square (KeyRoomPolicy.wideWidth), and a little more.
        val pane = IntRect(1110, 60, 2310, 900)
        assertEquals(IntRect(0, 0, 1110, 1080), ScopeAside.seat(2340, 1080, pane, wide = true, min))
    }

    @Test fun theBarsSideOfTheRoomIsNeverASeat() {
        // Seen on a phone, 2026-12-05: SOURCE with a queue reached from y 150 to y 2014, and the
        // largest strip of glass left was the one under it, where the bar stands.
        val tall = IntRect(42, 150, 1038, 2014)
        assertNull(ScopeAside.seat(1080, 2340, tall, wide = false, min))
        // Sideways a pane that reaches the left edge leaves no seat, however much is free above it.
        assertNull(ScopeAside.seat(2340, 1080, IntRect(0, 700, 2340, 1000), wide = true, min))
    }

    @Test fun theScopeStaysWholeWhenTheSeatIsTooSmall() {
        assertNull(ScopeAside.seat(1080, 2340, null, wide = false, min))
        // One side short by a pixel is too short; at the length it is a seat.
        assertNull(ScopeAside.seat(1080, 2340, IntRect(0, 287, 1080, 2340), wide = false, min))
        assertEquals(
            IntRect(0, 0, 1080, 288),
            ScopeAside.seat(1080, 2340, IntRect(0, 288, 1080, 2340), wide = false, min),
        )
        assertNull(ScopeAside.seat(2340, 1080, IntRect(287, 0, 2340, 1080), wide = true, min))
        assertEquals(
            IntRect(0, 0, 288, 1080),
            ScopeAside.seat(2340, 1080, IntRect(288, 0, 2340, 1080), wide = true, min),
        )
        // No chrome yet, or a pane with no size.
        assertNull(ScopeAside.seat(0, 0, IntRect(0, 0, 10, 10), wide = false, min))
        assertNull(ScopeAside.seat(1080, 2340, IntRect(500, 500, 500, 900), wide = false, min))
    }

    @Test fun aPaneHangingOffTheChromeIsCutToIt() {
        // KeyRoomHost lets a room wider than a narrow window overhang its sides.
        assertEquals(
            IntRect(0, 0, 1080, 1300),
            ScopeAside.seat(1080, 2340, IntRect(-40, 1300, 1120, 2400), wide = false, min),
        )
        assertNull(ScopeAside.seat(2340, 1080, IntRect(-40, 60, 1200, 900), wide = true, min))
    }

    @Test fun onlyAKeysRoomSendsTheScopeAsideAndTheRendererIsToldOnceItIsStill() {
        val room = source("app/src/main/kotlin/dev/phosphor/mobil3/ui/KeyRoomHost.kt")
        // The settings glass is a room that takes the glass whole: it stands over the scope and
        // clears while a slider is held, so it sends the scope nowhere.
        assertTrue("val scopeStep = if (whole) null else rememberScopeStep(openState.targetState, wide)" in room)
        assertTrue(".then(scopeStep?.chrome ?: Modifier)" in room)
        assertTrue("modifier = scopeStep?.pane ?: Modifier," in room)
        val sheets = source("app/src/main/kotlin/dev/phosphor/mobil3/ui/Sheets.kt")
        assertFalse("ScopeStep" in sheets)
        val settings = sheets.substringAfter("internal fun SettingsRoom(").substringBefore("interface SheetActions")
        assertTrue("whole = true," in settings)
        assertTrue("GlassOfDoors.paneAlpha(glass.clear)" in settings)

        val screen = source("app/src/main/kotlin/dev/phosphor/mobil3/ui/PhosphorScreen.kt")
        assertTrue("LocalScopeAside provides scopeAside," in screen)
        assertTrue(
            "if (scopeSeat != null) delay(if (scopeRect != null) ScopeAside.SETTLE_MS else ScopeAside.OPEN_MS)" in screen,
        )
        assertTrue(ScopeAside.OPEN_MS < ScopeAside.SETTLE_MS)
        assertTrue("ChannelMarksOverlay(state, p, Modifier.inScopeRect(scopeRect))" in screen)
        // The effect that tells the renderer is composed before picture-in-picture cuts the chrome.
        assertTrue(screen.indexOf("currentActions.setScopeRect(") < screen.indexOf("if (state.pip) return@Box"))

        val activity = source("app/src/main/kotlin/dev/phosphor/mobil3/MainActivity.kt")
        assertTrue("PhosphorNative.setScopeRect(x, y, width, height)" in activity)
        assertTrue(
            "external fun setScopeRect(x: Int, y: Int, width: Int, height: Int)" in
                source("app/src/main/kotlin/dev/phosphor/mobil3/PhosphorNative.kt"),
        )
        assertTrue("Java_dev_phosphor_mobil3_PhosphorNative_setScopeRect" in source("rust/src/jni_glue.rs"))
    }
}
