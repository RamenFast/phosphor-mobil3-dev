package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The settings glass's own motion, as numbers: arriving, flashing, clearing, and the half-moon that leads back. */
class GlassOfDoorsTest {
    @Test fun aTapFlashesAndFades() {
        assertEquals(1f, GlassOfDoors.flash(0f, GlassOfDoors.TILE_FLASH_S), 1e-6f)
        assertEquals(1f, GlassOfDoors.flash(-1f, GlassOfDoors.TILE_FLASH_S), 1e-6f, "a clock that stepped back shows a fresh tap, not a blaze")
        assertTrue(GlassOfDoors.flash(GlassOfDoors.TILE_FLASH_S, GlassOfDoors.TILE_FLASH_S) < 0.37f)
        assertTrue(GlassOfDoors.flash(0f - GlassOfDoors.NEVER, GlassOfDoors.QUICK_FLASH_S) < 1e-9f, "nothing tapped, nothing lit")
    }

    @Test fun theDoorsAndAPageArriveInAThirdOfASecond() {
        assertEquals(0f, GlassOfDoors.arrive(0f, false), 1e-6f)
        assertEquals(1f, GlassOfDoors.arrive(GlassOfDoors.ARRIVE_S, false), 1e-6f)
        assertEquals(1f, GlassOfDoors.arrive(0f - GlassOfDoors.NEVER, false), 1e-6f)
        assertEquals(1f, GlassOfDoors.arrive(0f, true), 1e-6f, "reduced motion cuts")
        assertEquals(0.25f, GlassOfDoors.gridAlpha(0f), 1e-6f)
        assertEquals(1f, GlassOfDoors.gridAlpha(1f), 1e-6f)
        assertEquals(0.2f, GlassOfDoors.pageAlpha(0f), 1e-6f)
        assertEquals(1f, GlassOfDoors.pageAlpha(1f), 1e-6f)
    }

    @Test fun theGlassClearsUnderAHeldSliderAndComesBack() {
        // One frame at sixty a second is the mock's own step.
        assertEquals(0.22f, GlassOfDoors.clearStep(0f, true, 1f / 60f), 1e-4f)
        // Two short frames are one long one: the rate does not depend on the display.
        val two = GlassOfDoors.clearStep(GlassOfDoors.clearStep(0f, true, 1f / 120f), true, 1f / 120f)
        assertEquals(0.22f, two, 1e-4f)
        assertEquals(0.4f, GlassOfDoors.clearStep(0.4f, true, 0f), 1e-6f)
        var clear = 0f
        repeat(30) { clear = GlassOfDoors.clearStep(clear, true, 1f / 60f) }
        assertTrue(clear > 0.99f, "half a second and the scope shows through ($clear)")
        repeat(30) { clear = GlassOfDoors.clearStep(clear, false, 1f / 60f) }
        assertTrue(clear < 0.01f, "let go, the glass is back ($clear)")
        assertEquals(1f, GlassOfDoors.dim(0f), 1e-6f)
        assertEquals(0.1f, GlassOfDoors.dim(1f), 1e-6f)
        assertEquals(1f, GlassOfDoors.paneAlpha(0f), 1e-6f)
        assertEquals(0.07f, GlassOfDoors.paneAlpha(1f), 1e-6f)
    }

    @Test fun everyIconAndNameStandsInsideItsTile() {
        for (wide in listOf(false, true)) for (width in if (wide) listOf(560f, 640f, 756f, 812f) else listOf(336f, 360f, 388f, 428f)) {
            val plan = Doors.grid(wide, width)
            val half = GlassOfDoors.iconSize(wide) / 2f
            for (door in SettingsDoor.entries) {
                val q = plan.tile(door)
                val cy = q.y + GlassOfDoors.iconDrop(wide)
                assertTrue(cy - half >= q.y + 4f, "${door.title}'s icon touches its tile's top at $width")
                assertTrue(q.cx - half >= q.x + 4f && q.cx + half <= q.right - 4f, "${door.title}'s icon is wider than its tile at $width (${q.w})")
                val baseline = q.bottom - GlassOfDoors.nameRise(wide)
                assertTrue(baseline - 10f >= cy + half, "${door.title}'s name stands in its icon at $width")
                assertTrue(baseline < q.bottom)
            }
            val quickLabel = plan.quick.first().y - GlassOfDoors.quickLabelRise(wide)
            assertTrue(quickLabel - 10f > plan.tiles.last().bottom, "QUICK is written over the last row of doors at $width")
            assertTrue(GlassOfDoors.titleY(wide) < plan.tiles.first().y)
        }
    }

    @Test fun theTwelveIconsNeverMoveAsOne() {
        val scratch = FloatArray(2)
        val p = FloatArray(2)
        val seen = HashSet<Int>()
        for (door in SettingsDoor.entries) {
            val late = door.ordinal * GlassOfDoors.STAGGER_S
            assertTrue(seen.add((late * 100).toInt()))
        }
        // Two doors with the same kind of motion would still be out of step: the figure a stagger apart.
        DoorIcons.figure(1f, p)
        DoorIcons.figure(1f + GlassOfDoors.STAGGER_S * 1.5f, scratch)
        assertTrue(abs(p[0] - scratch[0]) + abs(p[1] - scratch[1]) > 0.1f)
    }

    @Test fun theMoonSendsThreeRingsAndNineRaysTowardThePage() {
        for (k in 0..400) {
            val t = k * 0.05f
            val phases = (0 until GlassOfDoors.RINGS).map { GlassOfDoors.ringPhase(t, it) }
            for (w in phases) {
                assertTrue(w >= 0f && w < 1f)
                assertTrue(GlassOfDoors.ringAlpha(w) in 0f..0.55f)
                assertTrue(GlassOfDoors.ringRadius(w) in 1.04f..1.84f)
            }
            val sorted = phases.sorted()
            assertTrue(sorted[1] - sorted[0] > 0.3f && sorted[2] - sorted[1] > 0.3f, "the rings bunch at t=$t: $sorted")
            assertTrue(GlassOfDoors.moonPulse(t) in 0f..1f)
            for (i in 0 until GlassOfDoors.RAYS) {
                val l = GlassOfDoors.rayReach(t, i)
                assertTrue(l > GlassOfDoors.RAY_FROM && l <= 1.28f + 1e-5f, "ray $i reaches $l")
            }
        }
        for (i in 0 until GlassOfDoors.RAYS) {
            val a = GlassOfDoors.rayAngle(i)
            assertTrue(kotlin.math.cos(a) > 0f, "ray $i points off the glass")
        }
        assertEquals(0f, GlassOfDoors.rayAngle(4), 1e-6f)
        // A ring is born faint enough to read as leaving the moon's rim, and is gone when it arrives.
        assertEquals(0f, GlassOfDoors.ringAlpha(1f), 1e-6f)
        assertTrue(GlassOfDoors.ringRadius(1f) < GlassOfDoors.MOON_GLOW_REACH)
    }

    @Test fun theMoonsIconAndArrowStandInsideIt() {
        for (wide in listOf(false, true)) {
            val page = Doors.page(wide, if (wide) 756f else 388f, if (wide) 340f else 760f)
            val r = page.moonR
            val ix = r * GlassOfDoors.MOON_ICON_IN
            val half = GlassOfDoors.MOON_ICON / 2f
            // The icon's far corner and the arrow's ends, measured from the moon's middle.
            val corner = kotlin.math.hypot(ix + half, GlassOfDoors.MOON_ICON_RISE + half)
            assertTrue(corner < r, "the icon leaves the moon ($corner of $r)")
            val arrow = kotlin.math.hypot(ix + 10f, GlassOfDoors.MOON_ARROW_DROP + 6f)
            assertTrue(arrow < r, "the arrow leaves the moon ($arrow of $r)")
            assertTrue(ix - half > 0f && ix - 10f > 0f, "they stand on the glass, not past its edge")
            assertTrue(page.back.contains(ix, page.moonY) && page.back.contains(ix, page.moonY + GlassOfDoors.MOON_ARROW_DROP))
        }
    }

    @Test fun theGlassRemembersItsDoorAndItsTaps() {
        val s = DoorGlassState()
        assertNull(s.open)
        s.enter(SettingsDoor.BRIGHT, 2f)
        assertSame(SettingsDoor.BRIGHT, s.open)
        assertEquals(2f, s.openedAt)
        assertEquals(2f, s.tileFlashAt[SettingsDoor.BRIGHT.ordinal])
        assertEquals(GlassOfDoors.NEVER, s.tileFlashAt[SettingsDoor.ZOOM.ordinal])
        s.held = true
        s.step(1f / 60f)
        assertEquals(0.22f, s.clear, 1e-4f)
        s.leave(3f)
        assertNull(s.open, "the half-moon leads back to the twelve")
        assertEquals(3f, s.backAt)
        assertEquals(3f, s.backFlashAt)
        assertTrue(!s.held, "a page that is gone holds no slider")
        s.snap()
        assertEquals(0f, s.clear)
        s.touchQuick(4, 5f)
        s.touchQuick(9, 5f)
        assertEquals(5f, s.quickFlashAt[4])
        assertSame(SettingsDoor.LOOK, DoorGlassState(Doors.reopens(SettingsDoor.LOOK)).open, "the faders key brings back the page he left")
    }

    @Test fun theGlassComingDownKeepsTheDoorAndLetsEveryStampGo() {
        val s = DoorGlassState()
        s.enter(SettingsDoor.HELP, 41f)
        s.touchQuick(2, 40f)
        s.held = true
        s.step(1f / 60f)
        s.rest()
        assertSame(SettingsDoor.HELP, s.open, "closing the glass keeps the door")
        assertEquals(GlassOfDoors.NEVER, s.openedAt)
        assertEquals(GlassOfDoors.NEVER, s.tileFlashAt[SettingsDoor.HELP.ordinal])
        assertEquals(GlassOfDoors.NEVER, s.quickFlashAt[2])
        assertEquals(0f, s.clear)
        // A clock that starts over at nothing finds the page already arrived, not waiting on an old stamp.
        assertEquals(1f, GlassOfDoors.arrive(0f - s.openedAt, reduced = false), 1e-6f)
    }

    @Test fun theRowUnderTheFingerStaysLitWhileTheGlassClears() {
        val s = DoorGlassState()
        s.enter(SettingsDoor.TRACE, 0f)
        s.hold(1, true)
        assertTrue(s.held)
        assertEquals(1, s.heldRow)
        repeat(120) { s.step(1f / 60f) }
        assertEquals(1f, GlassOfDoors.rowAlpha(1f, s.clear, held = true), 1e-6f)
        assertTrue(GlassOfDoors.rowAlpha(1f, s.clear, held = false) < 0.12f, "the other rows step aside")
        assertTrue(GlassOfDoors.paneAlpha(s.clear) < 0.09f, "and the pane lets the scope through")
        s.hold(0, false)
        assertTrue(s.held, "another row letting go does not end this hold")
        s.hold(1, false)
        assertTrue(!s.held)
        assertEquals(1, s.heldRow, "the row stays lit while the rest come back")
        s.leave(5f)
        assertEquals(DoorGlassState.NO_ROW, s.heldRow)
        // A slider reports through the lane it is drawn in, and the page gives every row its own ear.
        val lane = java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui/Controls.kt").readText()
            .substringAfter("internal fun SliderLane(").substringBefore("// ── Haptics map")
        assertTrue("onStart = { held = true; hold(true); onStart(it) }" in lane)
        assertTrue("onCommit = { onChange(it); held = false; hold(false) }" in lane)
        assertTrue("onCancel = { held = false; hold(false) }" in lane)
        val glass = java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui/SettingsGlass.kt").readText()
        assertTrue("CompositionLocalProvider(LocalSliderHold provides holds[k], LocalGlassDress provides dress) {" in glass)
    }

    // One home for every option (Ben, 2026-12-01: "Menus/submenus could be organized into better categories").
    @Test fun everyRowStandsBehindExactlyOneDoor() {
        val sheets = java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui/Sheets.kt").readText()
        val sheet = sheets.substringAfter("fun SettingsRoom(").substringBefore("interface SheetActions")
        val homes = sheet.substringAfter("val rows: List<@Composable () -> Unit> = when (open) {").substringBefore("if (open == null)")
        for (door in SettingsDoor.entries) {
            // HELP's page is the manual's rows (ui/Manual.kt) with the sticker as their foot, since 2026-12-08.
            assertEquals(1, Regex("SettingsDoor\\.${door.name} -> (?:listOf|manualRows)\\(").findAll(homes).count(), "${door.name} has one page")
        }
        val pieces = Regex("""\n        val (\w+): @Composable \(\) -> Unit = \{""").findAll(sheet).map { it.groupValues[1] }.toList()
        assertEquals(24, pieces.size, "the rows of the old sheet, cut where the doors divide them, the camera's two keys, SCREEN's note, and LOOK's four")
        for (piece in pieces) {
            assertEquals(1, Regex("[(, ]$piece[,)]").findAll(homes).count(), "$piece stands behind one door")
        }
    }
}
