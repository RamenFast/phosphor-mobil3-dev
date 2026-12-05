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
        val pane = IntRect(42, 1300, 1038, 2000)
        assertEquals(IntRect(0, 0, 1080, 1300), ScopeAside.beside(1080, 2340, pane, min))
    }

    @Test fun sidewaysTheScopeStandsLeftOfTheRoom() {
        // The room leaves the scope a whole square (KeyRoomPolicy.wideWidth), and a little more.
        val pane = IntRect(1110, 60, 2310, 900)
        assertEquals(IntRect(0, 0, 1110, 1080), ScopeAside.beside(2340, 1080, pane, min))
    }

    @Test fun aChromeTurnedToGravityNeedsNoCaseOfItsOwn() {
        // The glass stays upright while the chrome turns: the pane lands at the glass's own foot.
        val pane = IntRect(180, 1230, 1020, 2310)
        assertEquals(IntRect(0, 0, 1080, 1230), ScopeAside.beside(1080, 2340, pane, min))
        // Turned the other way it lands at the glass's head, and the scope takes the foot.
        val head = IntRect(60, 30, 900, 1110)
        assertEquals(IntRect(0, 1110, 1080, 2340), ScopeAside.beside(1080, 2340, head, min))
    }

    @Test fun aPaneOnTheLeftSendsTheScopeRight() {
        val pane = IntRect(30, 60, 1230, 900)
        assertEquals(IntRect(1230, 0, 2340, 1080), ScopeAside.beside(2340, 1080, pane, min))
    }

    @Test fun theScopeStaysWholeWhenNoStripIsLargeEnough() {
        assertNull(ScopeAside.beside(1080, 2340, null, min))
        // A room that fills the glass but for slivers.
        assertNull(ScopeAside.beside(1080, 2340, IntRect(42, 200, 1038, 2300), min))
        // One side short by a pixel is still too short; at the length it is a seat.
        assertNull(ScopeAside.beside(1080, 2340, IntRect(0, 287, 1080, 2340), min))
        assertEquals(IntRect(0, 0, 1080, 288), ScopeAside.beside(1080, 2340, IntRect(0, 288, 1080, 2340), min))
        // No glass yet, or a pane with no size.
        assertNull(ScopeAside.beside(0, 0, IntRect(0, 0, 10, 10), min))
        assertNull(ScopeAside.beside(1080, 2340, IntRect(500, 500, 500, 900), min))
    }

    @Test fun aPaneHangingOffTheGlassIsCutToIt() {
        // KeyRoomHost lets a room wider than a narrow window overhang its sides.
        val pane = IntRect(-40, 1300, 1120, 2400)
        assertEquals(IntRect(0, 0, 1080, 1300), ScopeAside.beside(1080, 2340, pane, min))
    }

    @Test fun theLargestStripWinsByArea() {
        // A small pane in a corner: the strip beside it is larger than the strip above it.
        val pane = IntRect(1740, 780, 2340, 1080)
        assertEquals(IntRect(0, 0, 1740, 1080), ScopeAside.beside(2340, 1080, pane, min))
    }

    @Test fun onlyAKeysRoomSendsTheScopeAsideAndTheRendererIsToldOnceItIsStill() {
        val room = source("app/src/main/kotlin/dev/phosphor/mobil3/ui/KeyRoomHost.kt")
        assertTrue("modifier = Modifier.scopeStepsAside(openState.targetState)," in room)
        // The settings glass stands over the scope and clears while a slider is held.
        assertFalse("scopeStepsAside" in source("app/src/main/kotlin/dev/phosphor/mobil3/ui/Sheets.kt"))

        val screen = source("app/src/main/kotlin/dev/phosphor/mobil3/ui/PhosphorScreen.kt")
        assertTrue("LocalScopeAside provides scopeAside," in screen)
        assertTrue("if (scopeRect != null && scopeSeat != null) delay(ScopeAside.SETTLE_MS)" in screen)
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
