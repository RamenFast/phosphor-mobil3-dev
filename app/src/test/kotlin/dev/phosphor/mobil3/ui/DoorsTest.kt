package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The settings glass as numbers: the twelve doors, what each holds, and where a finger finds them. */
class DoorsTest {
    @Test fun theGlassIsAsTallAsTheTwelveAndRisesToThePaneForAPage() {
        for (wide in listOf(false, true)) for (w in listOf(320f, 364f, 412f, 756f, 900f)) {
            assertEquals(Doors.grid(wide, w).height, Doors.gridHeight(wide), 0.001f, "wide=$wide w=$w")
        }
        for (wide in listOf(false, true)) {
            assertEquals(Doors.gridHeight(wide), Doors.glassHeight(wide, 0f, 2000f), 0.001f)
            assertEquals(Doors.paneHeight(wide), Doors.glassHeight(wide, 1f, 2000f), 0.001f)
            assertTrue(Doors.gridHeight(wide) < Doors.paneHeight(wide))
            assertEquals(Doors.glassHeight(wide, 1f, 2000f), Doors.glassHeight(wide, 7f, 2000f), 0.001f)
        }
        assertEquals(414f, Doors.gridHeight(false), 0.001f)
        assertEquals(216f, Doors.gridHeight(true), 0.001f)
        val sheets = java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui/Sheets.kt").readText()
        assertTrue("contentHeight = { wide -> Doors.glassHeight(wide, page, glass.rowsDp) }" in sheets)
        assertFalse("contentHeight = { wide -> Doors.paneHeight(wide) }" in sheets)
    }

    private val uprightWidths = listOf(336f, 360f, 388f, 428f)
    private val sidewaysWidths = listOf(560f, 640f, 756f, 812f)

    @Test fun twelveDoorsInTheOrderOfTheMock() {
        assertEquals(
            listOf("TRACE", "ZOOM", "BRIGHT", "READOUT", "SCREEN", "CONTROLS", "AWAY", "RATE", "LOOK", "CAMERA", "BACKUP", "HELP"),
            SettingsDoor.entries.map { it.title },
        )
        for (d in SettingsDoor.entries) {
            assertEquals(d.name, d.title)
            assertTrue(d.holds.isNotBlank(), "${d.title} says what it holds")
        }
    }

    @Test fun everyOptionHasOneHome() {
        val rows = SettingsDoor.entries.flatMap { it.rows }
        assertEquals(35, rows.size)
        assertEquals(rows.size, rows.toSet().size, "an inventory row stands behind two doors")
        assertEquals(listOf(3, 7, 8, 9, 10), SettingsDoor.TRACE.rows)
        assertEquals(listOf(4, 5, 6), SettingsDoor.ZOOM.rows)
        assertEquals(listOf(12, 13, 14, 15), SettingsDoor.BRIGHT.rows)
        assertEquals(listOf(21, 22, 36, 40), SettingsDoor.READOUT.rows)
        assertEquals(listOf(23, 24, 25), SettingsDoor.SCREEN.rows)
        assertEquals(listOf(16, 19), SettingsDoor.CONTROLS.rows)
        assertEquals(listOf(17, 18, 20), SettingsDoor.AWAY.rows)
        assertEquals(listOf(26, 31), SettingsDoor.RATE.rows)
        assertEquals(listOf(54, 59, 65, 71, 76), SettingsDoor.LOOK.rows)
        assertEquals(listOf(48, 49), SettingsDoor.BACKUP.rows)
        assertEquals(listOf(51, 52), SettingsDoor.HELP.rows)
        // CAMERA is a reminder: two keys drawn dashed, nothing wired behind them.
        assertTrue(SettingsDoor.CAMERA.rows.isEmpty())
        assertEquals(listOf("RECORD A CLIP", "CAST TO A SCREEN"), SettingsDoor.CAMERA.unwired)
        assertEquals(listOf(SettingsDoor.CAMERA), SettingsDoor.entries.filter { it.unwired.isNotEmpty() })
        // The marks came after the inventory was counted, and they are real.
        assertEquals(listOf("SCOPE BORDER", "SONG BORDER", "LEFT · RIGHT MARKS"), SettingsDoor.READOUT.added)
        assertEquals(listOf("TRACK TIME"), SettingsDoor.CONTROLS.added)
        // No door is empty.
        for (d in SettingsDoor.entries) assertTrue(d.rows.size + d.added.size + d.unwired.size > 0, d.title)
    }

    @Test fun threeRowsOfFourUprightAndTwoRowsOfSixSideways() {
        for (w in uprightWidths) {
            val g = Doors.grid(false, w)
            assertEquals(4, g.columns)
            assertEquals(3, g.tiles.map { it.y }.distinct().size, "upright $w rows")
        }
        for (w in sidewaysWidths) {
            val g = Doors.grid(true, w)
            assertEquals(6, g.columns)
            assertEquals(2, g.tiles.map { it.y }.distinct().size, "sideways $w rows")
        }
    }

    @Test fun everyDoorIsAFingerWideAndNoTwoShareGlass() {
        val plans = uprightWidths.map { Doors.grid(false, it) } + sidewaysWidths.map { Doors.grid(true, it) }
        for (g in plans) {
            val name = "${if (g.wide) "sideways" else "upright"} ${g.width}"
            assertEquals(12, g.tiles.size)
            val boxes = g.tiles
            for ((i, a) in boxes.withIndex()) {
                assertTrue(a.w >= BarLayout.MIN_TOUCH && a.h >= BarLayout.MIN_TOUCH, "$name box $i is ${a.w} by ${a.h}")
                assertTrue(a.x >= Doors.PAD - 0.001f && a.right <= g.width - Doors.PAD + 0.001f, "$name box $i hangs off the glass")
                assertTrue(a.y >= 0f && a.bottom <= g.height, "$name box $i y")
                for (b in boxes.drop(i + 1)) assertFalse(a.overlaps(b), "$name boxes share glass")
            }
            // The doors are the whole glass: it ends one pad under the last row, with no empty slots below.
            assertEquals(g.tiles.maxOf { it.bottom } + Doors.PAD, g.height, 0.001f)
            for (d in SettingsDoor.entries) {
                val t = g.tile(d)
                assertSame(d, g.doorAt(t.cx, t.cy))
            }
            assertNull(g.doorAt(1f, 1f))
        }
        // The mock's own numbers at its two drawing widths.
        val up = Doors.grid(false, 364f)
        assertEquals(81.5f, up.tile(SettingsDoor.TRACE).w, 0.001f)
        assertEquals(118f, up.tile(SettingsDoor.TRACE).h)
        assertEquals(38f, up.tile(SettingsDoor.TRACE).y)
        val side = Doors.grid(true, 756f)
        assertEquals(86f, side.tile(SettingsDoor.HELP).h)
        assertEquals(28f + 92f, side.tile(SettingsDoor.HELP).y, 0.001f)
    }

    @Test fun theGridFitsTheGlassItWasDrawnFor() {
        // Upright on a phone 780 dp tall, sideways on one 360 dp tall.
        assertTrue(Doors.grid(false, 364f).height <= 780f - 98f, "upright grid is ${Doors.grid(false, 364f).height}")
        assertTrue(Doors.grid(true, 756f).height <= 360f, "sideways grid is ${Doors.grid(true, 756f).height}")
    }

    @Test fun anOpenDoorKeepsItsWayBackOnTheLeftEdgeUnderTheThumb() {
        val up = Doors.page(false, 364f, 700f)
        assertEquals(0f, up.moonX)
        assertEquals(700f - 96f, up.moonY)
        assertEquals(56f, up.moonR)
        assertEquals(1, up.columns.size)
        assertEquals(16f, up.columns[0].x)
        assertEquals(364f - 16f, up.columns[0].right, 0.001f)
        val side = Doors.page(true, 756f, 340f)
        assertEquals(340f / 2f + 8f, side.moonY)
        assertEquals(54f, side.moonR)
        assertEquals(2, side.columns.size)
        assertEquals(88f, side.columns[0].x)
        assertEquals(24f, side.columns[1].x - side.columns[0].right, 0.001f)
        assertEquals(756f - 16f, side.columns[1].right, 0.001f)
        assertEquals(side.columns[0].w, side.columns[1].w, 0.001f)
        for (p in listOf(up, side)) {
            // The whole half-moon is inside what a finger can hit, and that is finger-sized.
            assertTrue(p.back.contains(p.moonR - 0.01f, p.moonY))
            assertTrue(p.back.contains(1f, p.moonY - p.moonR) && p.back.contains(1f, p.moonY + p.moonR - 0.01f))
            assertTrue(p.back.w >= BarLayout.MIN_TOUCH && p.back.h >= BarLayout.MIN_TOUCH)
            assertTrue(p.back.y >= 0f && p.back.bottom <= (if (p.wide) 340f else 700f))
        }
        // Sideways the rows start clear of the moon; upright the moon sits low, over the last of the page.
        assertTrue(side.columns[0].x > side.moonR + Doors.MOON_REACH)
    }

    // Ben, 2026-12-08: "Even when there is deadspace/space above the back arrow that isn't covered
    // by anything, the rooms inside settings often have deadspace there."
    @Test fun aPageStandsAsTallAsItsRowsAndTheMoonSitsRightUnderTheLastOfThem() {
        for (rows in listOf(0f, 40f, 89f, 200f, 300f)) {
            val h = Doors.pageHeight(false, rows)
            assertTrue(h < Doors.UP_PANE_H, "rows=$rows")
            val page = Doors.page(false, 364f, h)
            val column = page.columns[0]
            // What the finger hits to go back starts where the rows end, with the slack between.
            assertEquals(column.y + rows + Doors.PAGE_FIT_SLACK, page.back.y, 0.001f, "rows=$rows")
            // The rows and the rest under them fill the column exactly: nothing to scroll, nothing over.
            assertEquals(column.h, rows + Doors.PAGE_FIT_SLACK + page.footRest, 0.001f, "rows=$rows")
            assertEquals(h, Doors.glassHeight(false, 1f, rows), 0.001f)
        }
        // A long page is the whole pane and scrolls, as before; less than nothing is nothing.
        assertEquals(Doors.UP_PANE_H, Doors.pageHeight(false, 381f), 0.001f)
        assertEquals(Doors.UP_PANE_H, Doors.pageHeight(false, 5000f), 0.001f)
        assertEquals(Doors.pageHeight(false, 0f), Doors.pageHeight(false, -7f), 0.001f)
        assertTrue(Doors.pageHeight(false, 0f) < Doors.gridHeight(false))
        // Sideways the pane is short already: it stays whole.
        for (rows in listOf(0f, 89f, 5000f)) assertEquals(Doors.SIDE_PANE_H, Doors.pageHeight(true, rows), 0.001f)
        val glass = java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui/SettingsGlass.kt").readText()
        assertTrue("onSizeChanged { if (page.columns.size == 1) state.rowsDp = it.height / d }" in glass)
    }

    // Ben, 2026-12-08: "it can just fade that stuff that's really close to it, and still let the
    // person interact / see what's to the right of it."
    @Test fun uprightTheRowsPassBesideTheMoonAndFadeOnlyRoundIt() {
        val up = Doors.page(false, 364f, 700f)
        val rows = up.columns[0]
        // The rows run to the pane's foot, past the moon, not to a band that ends over it.
        assertEquals(700f - Doors.UP_PAGE_FOOT, rows.bottom, 0.001f)
        assertTrue(rows.bottom > up.moonY + up.moonR)
        // The last row can still be drawn up clear of the moon and of what a finger hits to go back.
        assertEquals(up.back.y, rows.bottom - up.footRest, 0.001f)
        // The fade is the moon's own: gone at its rim, whole again well inside the page's left third.
        assertTrue(up.moonHides > up.moonR && up.moonClears > up.moonHides)
        assertTrue(up.moonClears <= 364f / 4f, "the fade reaches ${up.moonClears} of 364")
        // Right of what a finger hits to go back, the row is the row's own to press.
        assertTrue(rows.right - up.back.right > 0.75f * rows.w)
        val side = Doors.page(true, 756f, 340f)
        assertEquals(0f, side.footRest)
        assertEquals(0f, side.moonClears)
        val glass = java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui/SettingsGlass.kt").readText()
        assertTrue("if (page.footRest > 0f) Spacer(Modifier.height(page.footRest.dp))" in glass)
        assertTrue("blendMode = BlendMode.DstOut," in glass)
    }

    @Test fun theFadersKeyBringsBackTheDoorHeLeftAndOnlyTheMoonLeadsBackToTheTwelve() {
        assertNull(Doors.reopens(null), "nothing was open: the twelve doors")
        for (d in SettingsDoor.entries) assertSame(d, Doors.reopens(d))
        assertNull(Doors.afterMoon())
    }
}
