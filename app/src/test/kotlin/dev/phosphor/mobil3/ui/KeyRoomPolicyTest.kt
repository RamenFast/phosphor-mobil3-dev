package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyRoomPolicyTest {
    @Test fun uprightTheRoomTakesTheGlassLessItsMargins() {
        // The phone the room was drawn on: 384 dp across, a 356 dp room.
        assertEquals(356f, KeyRoomPolicy.uprightWidth(384f, FaceLightLayout.UPRIGHT_MIN_W))
        assertEquals(332f, KeyRoomPolicy.uprightWidth(360f, FaceLightLayout.UPRIGHT_MIN_W))
        // A small phone gives up margin before the room gives up a key.
        assertEquals(FaceLightLayout.UPRIGHT_MIN_W, KeyRoomPolicy.uprightWidth(320f, FaceLightLayout.UPRIGHT_MIN_W))
        // On a tablet the room stays a room.
        assertEquals(KeyRoomPolicy.UPRIGHT_MAX_W, KeyRoomPolicy.uprightWidth(800f, FaceLightLayout.UPRIGHT_MIN_W))
    }

    @Test fun sidewaysTheScopeKeepsAWholeSquare() {
        // 832 x 384 dp: a 384 dp square for the scope, and 428 for the room inside its margins.
        assertEquals(428f, KeyRoomPolicy.wideWidth(832f, 384f, FaceLightLayout.WIDE_MIN_W))
        assertEquals(
            832f,
            384f + KeyRoomPolicy.wideWidth(832f, 384f, FaceLightLayout.WIDE_MIN_W) + 2f * KeyRoomPolicy.WIDE_MARGIN,
        )
        // A stubby glass: the room keeps the width its keys need and the square gives.
        assertEquals(FaceLightLayout.WIDE_MIN_W, KeyRoomPolicy.wideWidth(640f, 360f, FaceLightLayout.WIDE_MIN_W))
        assertEquals(KeyRoomPolicy.WIDE_MAX_W, KeyRoomPolicy.wideWidth(1280f, 600f, FaceLightLayout.WIDE_MIN_W))
    }

    @Test fun everyWidthTheHostCanAskForIsOneTheRoomCanLayOut() {
        for (glass in listOf(300f, 320f, 360f, 384f, 412f, 600f, 900f)) {
            val w = KeyRoomPolicy.uprightWidth(glass, FaceLightLayout.UPRIGHT_MIN_W)
            assertTrue(w >= FaceLightLayout.UPRIGHT_MIN_W, "upright $glass")
            val plan = FaceLightLayout.plan(w, wide = false)
            assertTrue(plan.cells.all { it.box.x >= 0f && it.box.right <= w + 0.001f }, "upright $glass keys")
        }
        for ((glassW, glassH) in listOf(640f to 360f, 780f to 360f, 832f to 384f, 915f to 412f, 1280f to 800f)) {
            val w = KeyRoomPolicy.wideWidth(glassW, glassH, FaceLightLayout.WIDE_MIN_W)
            assertTrue(w >= FaceLightLayout.WIDE_MIN_W, "sideways $glassW")
            val plan = FaceLightLayout.plan(w, wide = true)
            assertTrue(plan.cells.all { it.box.x >= 0f && it.box.right <= w + 0.001f }, "sideways $glassW keys")
        }
    }

    @Test fun aPressStampedOnAnotherClockIsNoPress() {
        // The bar's clock starts again each time the bar comes up. A stamp kept from the showing
        // before reads as far ahead of it, and once drew a key a thousand times too bright.
        assertEquals(0f, BarMotion.flash(0f, 400f))
        assertEquals(1f, BarMotion.flash(400f, 400f))
        assertEquals(0f, BarMotion.flash(401f, 400f))
        // So the bar's memory lives and dies with one showing of the console, and the screen
        // holds only a link to whichever bar is up.
        val console = phase9Source("ui/Console.kt").substringAfter("fun Console(")
        assertTrue("val bar = remember { BarState() }" in console)
        assertTrue("link?.bar = bar" in console)
        val screen = phase9Source("ui/PhosphorScreen.kt")
        assertFalse("BarState()" in screen)
        assertTrue("val barLink = remember { BarLink() }" in screen)
    }

    @Test fun aRoomIsNotASheet() {
        // A sheet hides the bar; a key's room keeps it, since the same key closes it.
        val screen = phase9Source("ui/PhosphorScreen.kt")
        assertTrue("visible = consoleShown && sheet == Sheet.NONE," in screen)
        assertTrue("if (keyRoom == KeyRoom.FACE_LIGHT) keyRoomClose++ else keyRoom = KeyRoom.FACE_LIGHT" in screen)
        assertTrue("onSrc = { if (keyRoom == KeyRoom.SOURCE) keyRoomClose++ else keyRoom = KeyRoom.SOURCE }" in screen)
        assertTrue("LaunchedEffect(sheet) { if (sheet != Sheet.NONE) keyRoom = KeyRoom.NONE }" in screen)
        assertTrue("onSettings = { if (keyRoom == KeyRoom.SETTINGS) keyRoomClose++ else keyRoom = KeyRoom.SETTINGS }" in screen)
        // SOURCE left the sheets when the tower key got its room; ROOM left when its tiles went behind the LOOK door;
        // SETTINGS left when the faders key got its room (Ben, 2026-12-05: the mock's look, honestly). The manual left last, when it became
        // HELP's page on that glass (Ben, 2026-12-08: "getting the theme working is #1 priority with that").
        assertEquals(listOf("NONE"), Sheet.entries.map { it.name })
        assertEquals(listOf("NONE", "FACE_LIGHT", "SOURCE", "SETTINGS"), KeyRoom.entries.map { it.name })
    }

    @Test fun aRoomTallerThanItsPaneFadesAtTheEdgeItRunsPast() {
        val room = java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui/KeyRoomHost.kt").readText()
        // One scroll state: the fade reads the same one the room scrolls by.
        assertTrue("Box(Modifier.roomFade(scroll).verticalScroll(scroll, overscrollEffect = null)) {" in room)
        val fade = room.substringAfter("internal fun Modifier.roomFade(scroll: ScrollState)").substringBefore("internal object KeyRoomPolicy")
        // The room's drawings keep their own layer unless there is somewhere to scroll.
        assertTrue("if (scroll.canScrollForward || scroll.canScrollBackward) {" in fade)
        assertTrue(fade.indexOf("CompositingStrategy.Offscreen") < fade.indexOf("CompositingStrategy.Auto"))
        assertEquals(2, Regex("blendMode = BlendMode.DstIn").findAll(fade).count())
        // The same reach as a settings page's columns.
        assertEquals(30f, KeyRoomPolicy.MORE_FADE)
        assertTrue("private const val MORE_FADE = 30f" in java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui/SettingsGlass.kt").readText())
    }
}
