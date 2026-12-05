package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.*

/** The FACE & LIGHT room's numbers, computed by the production layout. Not Compose measurement. */
class FaceLightLayoutTest {
    private val uprightWidths = listOf(316f, 328f, 356f, 400f, 600f)
    private val sidewaysWidths = listOf(372f, 390f, 428f, 470f)
    private val eps = 0.001f

    private fun plans(): List<FaceLightPlan> =
        uprightWidths.map { FaceLightLayout.plan(it, false) } + sidewaysWidths.map { FaceLightLayout.plan(it, true) }

    private fun name(p: FaceLightPlan) = "${if (p.wide) "sideways" else "upright"} ${p.width}"

    private fun near(expected: Float, actual: Float, what: String, tol: Float = 0.01f) =
        assertTrue(abs(expected - actual) <= tol, "$what: expected $expected, got $actual")

    private fun assertBox(what: String, b: BarBox, x: Float, y: Float, w: Float, h: Float) {
        near(x, b.x, "$what x")
        near(y, b.y, "$what y")
        near(w, b.w, "$what w")
        near(h, b.h, "$what h")
    }

    private fun share(a: BarBox, b: BarBox): Boolean =
        a.x < b.right - eps && b.x < a.right - eps && a.y < b.bottom - eps && b.y < a.bottom - eps

    @Test fun everyKeyIsPresentExactlyOnce() {
        val counts = mapOf(
            RoomKey.Face to 5, RoomKey.FaceDie to 1, RoomKey.Ban to 1, RoomKey.Light to 9, RoomKey.LightDie to 1,
            RoomKey.Slot to 3, RoomKey.Count to 3, RoomKey.Sv to 1, RoomKey.Hue to 1, RoomKey.CycleSwitch to 1, RoomKey.Timer to 1,
            RoomKey.Track to 1, RoomKey.Leg to 1,
        )
        assertEquals(13, counts.size)
        assertEquals(RoomKey.entries.toSet(), counts.keys)
        for (p in plans()) {
            assertEquals(29, p.cells.size, name(p))
            for ((key, n) in counts) {
                val mine = p.cells.filter { it.key == key }
                assertEquals(n, mine.size, "${name(p)} $key")
                val first = if (key == RoomKey.Count) 1 else 0
                assertEquals((first until first + n).toList(), mine.map { it.index }.sorted(), "${name(p)} $key indices")
                for (c in mine) assertSame(c, p.cell(key, c.index))
            }
            assertFailsWith<IllegalArgumentException> { p.cell(RoomKey.Face, 5) }
            assertFailsWith<IllegalArgumentException> { p.cell(RoomKey.Count, 0) }
            assertFailsWith<IllegalArgumentException> { p.cell(RoomKey.Sv, 1) }
        }
    }

    @Test fun thePlanCarriesItsFormAndHeight() {
        for (w in uprightWidths) {
            val p = FaceLightLayout.plan(w, false)
            assertFalse(p.wide)
            assertEquals(w, p.width)
            assertEquals(FaceLightLayout.UPRIGHT_HEIGHT, p.height)
        }
        for (w in sidewaysWidths) {
            val p = FaceLightLayout.plan(w, true)
            assertTrue(p.wide)
            assertEquals(w, p.width)
            assertEquals(FaceLightLayout.WIDE_HEIGHT, p.height)
        }
        assertEquals(44f, FaceLightLayout.MIN_TOUCH)
    }

    @Test fun everyDrawnBoxIsInsideThePaneWithPadAtTheSides() {
        val pad = FaceLightLayout.PAD
        for (p in plans()) for (c in p.cells) {
            val b = c.box
            assertTrue(b.x >= pad - eps, "${name(p)} ${c.key}${c.index} left ${b.x}")
            assertTrue(b.right <= p.width - pad + eps, "${name(p)} ${c.key}${c.index} right ${b.right}")
            assertTrue(b.y >= FaceLightLayout.HEAD_BASELINE, "${name(p)} ${c.key}${c.index} top ${b.y}")
            assertTrue(b.bottom <= p.height - pad + eps, "${name(p)} ${c.key}${c.index} bottom ${b.bottom}")
            assertTrue(b.w > 0f && b.h > 0f, "${name(p)} ${c.key}${c.index} is empty")
        }
    }

    @Test fun noTwoDrawnBoxesOverlap() {
        for (p in plans()) for ((i, a) in p.cells.withIndex()) for (b in p.cells.drop(i + 1)) {
            assertFalse(share(a.box, b.box), "${name(p)} ${a.key}${a.index} over ${b.key}${b.index}")
        }
    }

    @Test fun noTwoTouchBoxesOverlap() {
        for (p in plans()) for ((i, a) in p.cells.withIndex()) for (b in p.cells.drop(i + 1)) {
            assertFalse(share(a.touch, b.touch), "${name(p)} ${a.key}${a.index} over ${b.key}${b.index}")
        }
    }

    @Test fun everyTouchBoxHoldsItsDrawnBoxAndStaysInThePane() {
        for (p in plans()) for (c in p.cells) {
            val k = c.box
            val t = c.touch
            val what = "${name(p)} ${c.key}${c.index}"
            assertTrue(t.x <= k.x + eps && t.y <= k.y + eps, "$what starts after its key")
            assertTrue(t.right >= k.right - eps && t.bottom >= k.bottom - eps, "$what ends before its key")
            assertTrue(t.x >= -eps && t.y >= -eps, "$what leaves the pane at the top or left")
            assertTrue(t.right <= p.width + eps && t.bottom <= p.height + eps, "$what leaves the pane at the bottom or right")
            assertTrue(t.y >= minOf(k.y, 30f) - eps, "$what grows above the head line")
        }
    }

    @Test fun theColourSquareDoesNotGrow() {
        for (p in plans()) {
            val c = p.cell(RoomKey.Sv)
            assertBox("${name(p)} Sv", c.touch, c.box.x, c.box.y, c.box.w, c.box.h)
        }
    }

    @Test fun uprightNumbersAtWidth356EqualTheMocks() {
        val p = FaceLightLayout.plan(356f, false)
        assertBox("Face0", p.cell(RoomKey.Face, 0).box, 14f, 58f, 49.667f, 44f)
        assertBox("Face4", p.cell(RoomKey.Face, 4).box, 14f + 4 * 55.667f, 58f, 49.667f, 44f)
        assertBox("FaceDie", p.cell(RoomKey.FaceDie).box, 14f + 5 * 55.667f, 58f, 49.667f, 44f)
        assertBox("Ban", p.cell(RoomKey.Ban).box, 224f, 34f, 118f, 18f)
        assertBox("Light0", p.cell(RoomKey.Light, 0).box, 14f, 140f, 60.8f, 28f)
        assertBox("Light4", p.cell(RoomKey.Light, 4).box, 14f + 4 * 66.8f, 140f, 60.8f, 28f)
        assertBox("Light5", p.cell(RoomKey.Light, 5).box, 14f, 174f, 60.8f, 28f)
        assertBox("LightDie", p.cell(RoomKey.LightDie).box, 14f + 4 * 66.8f, 174f, 60.8f, 28f)
        assertBox("Slot2", p.cell(RoomKey.Slot, 2).box, 14f + 62f + 72f, 212f, 30f, 28f)
        assertBox("Count1", p.cell(RoomKey.Count, 1).box, 14f + 328f - 96f, 215f, 32f, 22f)
        assertBox("Count3", p.cell(RoomKey.Count, 3).box, 14f + 328f - 32f, 215f, 32f, 22f)
        assertBox("Sv", p.cell(RoomKey.Sv).box, 14f, 248f, 328f, 68f)
        assertBox("Hue", p.cell(RoomKey.Hue).box, 14f, 322f, 328f, 12f)
        // Ben, 2026-12-05: the switch stands "to the left of timer and right of cycle".
        assertBox("CycleSwitch", p.cell(RoomKey.CycleSwitch).box, 50f, 346f, 22f, 22f)
        assertBox("Timer", p.cell(RoomKey.Timer).box, 76f, 346f, 50f, 22f)
        assertBox("Track", p.cell(RoomKey.Track).box, 126f, 346f, 50f, 22f)
        assertBox("Leg", p.cell(RoomKey.Leg).box, 190f, 346f, 152f, 22f)
    }

    @Test fun uprightTouchBoxesGrowOnlyIntoFreeGlass() {
        val p = FaceLightLayout.plan(356f, false)
        // a face key is 44 tall and 49.667 wide: nothing to add
        val f = p.cell(RoomKey.Face, 0)
        assertBox("Face0 touch", f.touch, 14f, 58f, 49.667f, 44f)
        // BAN: 13 short in height; 4 free under the head line, 6 above the faces: half of each
        assertBox("Ban touch", p.cell(RoomKey.Ban).touch, 224f, 32f, 118f, 23f)
        // HUE: 6 free above (the square), 12 below (the cycle row)
        assertBox("Hue touch", p.cell(RoomKey.Hue).touch, 14f, 319f, 328f, 21f)
        // LEG: 12 free above (the rule), 14 free below (the pane's edge) and 11 needed
        assertBox("Leg touch", p.cell(RoomKey.Leg).touch, 190f, 340f, 152f, 35f)
    }

    @Test fun sidewaysNumbersAtWidth390EqualTheMocks() {
        val p = FaceLightLayout.plan(390f, true)
        for (i in 0 until 5) assertBox("Face$i", p.cell(RoomKey.Face, i).box, 14f, 36f + i * 35f, 66f, 30f)
        assertBox("FaceDie", p.cell(RoomKey.FaceDie).box, 14f, 36f + 5 * 35f, 66f, 30f)
        assertBox("Ban", p.cell(RoomKey.Ban).box, 14f, 248f, 66f, 18f)
        assertBox("Light0", p.cell(RoomKey.Light, 0).box, 94f, 36f, 51.6f, 26f)
        assertBox("Light5", p.cell(RoomKey.Light, 5).box, 94f, 67f, 51.6f, 26f)
        assertBox("LightDie", p.cell(RoomKey.LightDie).box, 94f + 4 * 57.6f, 67f, 51.6f, 26f)
        assertBox("Slot0", p.cell(RoomKey.Slot, 0).box, 94f + 62f, 102f, 30f, 28f)
        assertBox("Count1", p.cell(RoomKey.Count, 1).box, 94f + 282f - 96f, 105f, 32f, 22f)
        assertBox("Sv", p.cell(RoomKey.Sv).box, 94f, 138f, 282f, 60f)
        assertBox("Hue", p.cell(RoomKey.Hue).box, 94f, 203f, 282f, 11f)
        assertBox("CycleSwitch", p.cell(RoomKey.CycleSwitch).box, 130f, 224f, 22f, 22f)
        assertBox("Timer", p.cell(RoomKey.Timer).box, 156f, 224f, 50f, 22f)
        assertBox("Track", p.cell(RoomKey.Track).box, 206f, 224f, 50f, 22f)
        assertBox("Leg", p.cell(RoomKey.Leg).box, 270f, 224f, 106f, 22f)
    }

    @Test fun aWiderSidewaysPaneGivesAQuarterOfTheExtraToTheFaceColumn() {
        val p = FaceLightLayout.plan(428f, true)
        near(75.5f, p.cell(RoomKey.Face, 0).box.w, "face column")
        near(75.5f, p.cell(RoomKey.Ban).box.w, "ban width")
        val start = 14f + 75.5f + 14f
        near(start, p.cell(RoomKey.Light, 0).box.x, "colour block")
        near(start, p.cell(RoomKey.Sv).box.x, "square")
        near(428f - 14f, p.cell(RoomKey.Sv).box.right, "square right")
        near(start + 62f, p.cell(RoomKey.Slot, 0).box.x, "slot")
        near(66f, FaceLightLayout.plan(372f, true).cell(RoomKey.Face, 0).box.w, "narrow column")
    }

    @Test fun labelsAreTheMocksWords() {
        val up = FaceLightLayout.plan(356f, false).labels
        assertEquals(listOf("FACE", "COLOR", "CUSTOM", "colors", "CYCLE"), up.map { it.text })
        assertEquals(listOf(false, false, false, true, false), up.map { it.end })
        near(14f, up[0].x, "FACE x")
        near(47f, up[0].baseline, "FACE baseline")
        near(133f, up[1].baseline, "COLOR baseline")
        near(230f, up[2].baseline, "CUSTOM baseline")
        near(14f + 328f - 102f, up[3].x, "colors x")
        near(230f, up[3].baseline, "colors baseline")
        near(361f, up[4].baseline, "CYCLE baseline")
        val side = FaceLightLayout.plan(390f, true).labels
        assertEquals(listOf("CUSTOM", "CYCLE"), side.map { it.text })
        assertEquals(listOf(false, false), side.map { it.end })
        near(94f, side[0].x, "CUSTOM x")
        near(120f, side[0].baseline, "CUSTOM baseline")
        near(94f, side[1].x, "CYCLE x")
        near(239f, side[1].baseline, "CYCLE baseline")
    }

    @Test fun atFindsACellFromAPointInItsTouchBoxAndNothingInAGap() {
        for (p in plans()) for (c in p.cells) {
            assertSame(c, p.at(c.box.cx, c.box.cy), "${name(p)} ${c.key}${c.index} centre")
            assertSame(c, p.at(c.touch.x + 0.01f, c.touch.y + 0.01f), "${name(p)} ${c.key}${c.index} touch corner")
        }
        val p = FaceLightLayout.plan(356f, false)
        // inside BAN's grown glass but outside its drawn box
        assertSame(p.cell(RoomKey.Ban), p.at(230f, 32.5f))
        // between two face keys, which do not grow sideways
        assertNull(p.at(66.667f, 80f))
        // between the face row and the first colour row
        assertNull(p.at(30f, 120f))
        // above BAN's glass, under the head line
        assertNull(p.at(230f, 31f))
        // outside the pane
        assertNull(p.at(-5f, -5f))
        assertNull(p.at(400f, 500f))
    }

    @Test fun legScaleRoundTripsAndClamps() {
        for (v in listOf(0.1f, 1f, 3f, 60f)) {
            val back = FaceLightLayout.uToLeg(FaceLightLayout.legToU(v))
            near(v, back, "round trip of $v", 0.001f)
        }
        near(0f, FaceLightLayout.legToU(0.1f), "u at 0.1", 0.0001f)
        near(1f, FaceLightLayout.legToU(60f), "u at 60", 0.0001f)
        assertEquals(0f, FaceLightLayout.legToU(0.01f))
        assertEquals(0f, FaceLightLayout.legToU(0f))
        assertEquals(0f, FaceLightLayout.legToU(-3f))
        assertEquals(1f, FaceLightLayout.legToU(1000f))
        near(0.1f, FaceLightLayout.uToLeg(-1f), "u below 0", 0.0001f)
        near(60f, FaceLightLayout.uToLeg(2f), "u above 1", 0.0001f)
        near(0.1f, FaceLightLayout.uToLeg(0f), "u 0", 0.0001f)
        near(60f, FaceLightLayout.uToLeg(1f), "u 1", 0.0001f)
        near(2.4f, FaceLightLayout.uToLeg(0.5f), "u 0.5", 0.0001f)
        for (i in 0..100) {
            val v = FaceLightLayout.uToLeg(i / 100f)
            assertTrue(v >= 0.1f - eps && v <= 60f + eps, "leg $v out of range")
            assertTrue(abs(v * 10f - (v * 10f).roundToInt()) < 0.01f, "leg $v has more than one decimal")
        }
    }

    @Test fun legAtXMeasuresFromTheCellsLeftEdge() {
        for (w in listOf(106f, 152f, 222f)) {
            near(0.1f, FaceLightLayout.legAtX(26f, w), "left end of $w", 0.0001f)
            near(60f, FaceLightLayout.legAtX(w - 40f, w), "right end of $w", 0.0001f)
            near(0.1f, FaceLightLayout.legAtX(-20f, w), "before the rail of $w", 0.0001f)
            near(60f, FaceLightLayout.legAtX(w + 20f, w), "after the rail of $w", 0.0001f)
            near(2.4f, FaceLightLayout.legAtX(26f + (w - 66f) / 2f, w), "middle of $w", 0.0001f)
        }
        val leg = FaceLightLayout.plan(356f, false).cell(RoomKey.Leg).box
        near(0.1f, FaceLightLayout.legAtX(26f, leg.w), "leg cell left end", 0.0001f)
        near(60f, FaceLightLayout.legAtX(leg.w - 40f, leg.w), "leg cell right end", 0.0001f)
    }
}
