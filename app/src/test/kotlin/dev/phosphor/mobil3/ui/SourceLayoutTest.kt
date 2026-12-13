package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.test.*

/** The SOURCE room's numbers, computed by the production layout. Not Compose measurement. */
class SourceLayoutTest {
    private val uprightWidths = listOf(326f, 356f, 400f, 600f)
    private val sidewaysWidths = listOf(372f, 390f, 428f, 470f)
    private val eps = 0.001f

    private fun plans(): List<SourcePlan> =
        uprightWidths.map { SourceLayout.plan(it, false) } + sidewaysWidths.map { SourceLayout.plan(it, true) }

    private fun name(p: SourcePlan) = "${if (p.wide) "sideways" else "upright"} ${p.width}"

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

    /** The one pair that may share glass: the Why inside the Permit. */
    private fun whyInPermit(a: SourceCell, b: SourceCell): Boolean =
        (a.key == SourceKey.Why && b.key == SourceKey.Permit) || (a.key == SourceKey.Permit && b.key == SourceKey.Why)

    /** The same rooms with LOCAL FILES chosen: the two file plates over the licence. */
    private fun filePlans(): List<SourcePlan> =
        uprightWidths.map { SourceLayout.plan(it, false, files = true) } + sidewaysWidths.map { SourceLayout.plan(it, true, files = true) }

    private fun sweepFiles(): List<SourcePlan> {
        val out = ArrayList<SourcePlan>()
        var w = SourceLayout.UPRIGHT_MIN_W
        while (w <= 900f) {
            out.add(SourceLayout.plan(w, false, files = true))
            w += 0.5f
        }
        w = SourceLayout.WIDE_MIN_W
        while (w <= 900f) {
            out.add(SourceLayout.plan(w, true, files = true))
            w += 0.5f
        }
        return out
    }

    /** The tower's box as the contract states it: nothing may grow into it. */
    private fun towerBox(p: SourcePlan): BarBox {
        val right = if (p.wide) 146f else 180f
        return BarBox(14f, 50f, right - 14f, p.cell(SourceKey.Live).box.y - 50f)
    }

    private fun sweep(): List<SourcePlan> {
        val out = ArrayList<SourcePlan>()
        var w = SourceLayout.UPRIGHT_MIN_W
        while (w <= 900f) {
            out.add(SourceLayout.plan(w, false))
            w += 0.5f
        }
        w = SourceLayout.WIDE_MIN_W
        while (w <= 900f) {
            out.add(SourceLayout.plan(w, true))
            w += 0.5f
        }
        return out
    }

    @Test fun sevenCellsInTheStatedOrder() {
        val order = listOf(
            SourceKey.Card to 0, SourceKey.Card to 1, SourceKey.Card to 2,
            SourceKey.Live to 0, SourceKey.Permit to 0, SourceKey.Why to 0, SourceKey.Startup to 0,
        )
        assertEquals(6, SourceKey.entries.size)
        // No file key stands inside the LOCAL FILES card any more (Ben, 2026-12-06: "doesn't have any sub
        // buttons in the button"). Chosen, its two plates follow the cards in the plan, in both forms.
        val fileOrder = order.take(3) + listOf(SourceKey.File to 0, SourceKey.File to 1) + order.drop(3)
        for (p in filePlans()) {
            assertEquals(9, p.cells.size, name(p))
            assertEquals(fileOrder, p.cells.map { it.key to it.index }, name(p))
        }
        for (p in plans()) {
            assertEquals(7, p.cells.size, name(p))
            assertEquals(order, p.cells.map { it.key to it.index }, name(p))
            assertFailsWith<IllegalArgumentException> { p.cell(SourceKey.File, 0) }
            for (c in p.cells) assertSame(c, p.cell(c.key, c.index))
            assertSame(p.cells[0], p.cell(SourceKey.Card))
            assertFailsWith<IllegalArgumentException> { p.cell(SourceKey.Card, 3) }
            assertFailsWith<IllegalArgumentException> { p.cell(SourceKey.Live, 1) }
            assertFailsWith<IllegalArgumentException> { p.cell(SourceKey.Why, -1) }
        }
    }

    @Test fun thePlanCarriesItsFormAndHeight() {
        for (w in uprightWidths) {
            val p = SourceLayout.plan(w, false)
            assertFalse(p.wide)
            assertEquals(w, p.width)
            assertEquals(SourceLayout.UPRIGHT_HEIGHT, p.height)
        }
        for (w in sidewaysWidths) {
            val p = SourceLayout.plan(w, true)
            assertTrue(p.wide)
            assertEquals(w, p.width)
            assertEquals(SourceLayout.WIDE_HEIGHT, p.height)
        }
        assertEquals(376f, SourceLayout.UPRIGHT_HEIGHT)
        assertEquals(248f, SourceLayout.WIDE_HEIGHT)
        assertEquals(44f, SourceLayout.MIN_TOUCH)
        assertEquals(14f, SourceLayout.PAD)
        assertEquals(24f, SourceLayout.HEAD_BASELINE)
        assertEquals(326f, SourceLayout.UPRIGHT_MIN_W)
        assertEquals(372f, SourceLayout.WIDE_MIN_W)
    }

    @Test fun heightsLieFourteenUnderTheLastDrawnThing() {
        val up = SourceLayout.plan(356f, false)
        near(SourceLayout.UPRIGHT_HEIGHT, up.cell(SourceKey.Startup).box.bottom + SourceLayout.PAD, "upright height")
        val side = SourceLayout.plan(390f, true)
        near(SourceLayout.WIDE_HEIGHT, side.cell(SourceKey.Live).box.bottom + SourceLayout.PAD, "sideways height")
    }

    @Test fun theHostGrowsTheRoomInTheSameFrameThePlatesComeUp() {
        // Ben, 2026-12-13: "Flicker when "Open file" and "open folder" pops in on local files direct source
        // selection". The room told its host of the plates' row from a LaunchedEffect, so for three frames
        // (seen at 120 fps) the plan stood a row lower in a room a row short. The host reads it itself now.
        for (files in listOf(false, true)) {
            for (w in uprightWidths) near(SourceLayout.plan(w, false, files).height, SourceLayout.roomHeight(false, files), "upright $w $files")
            for (w in sidewaysWidths) near(SourceLayout.plan(w, true, files).height, SourceLayout.roomHeight(true, files), "sideways $w $files")
        }
        assertTrue("contentHeight = { wide -> SourceLayout.roomHeight(wide, filesOpen) + detailHeight }" in phase9Source("ui/PhosphorScreen.kt"))
        val room = phase9Source("ui/SourceRoom.kt")
        assertFalse("var filesPicked by remember" in room)
        assertTrue("LaunchedEffect(detailPx, lift, d) { onDetailHeight(detailPx / d - lift) }" in room)
        // EVERYTHING PLAYING already carrying still puts the plates away, as MICROPHONE does.
        assertTrue(Regex("""1 -> \{\s+onFilesPicked\(false\)\s+if \(!on\) startCapture\(\)""").containsMatchIn(room))
    }

    @Test fun theRoomTowersWavesLeaveToTheLeftAsTheKeysDo() {
        // Ben, 2026-12-13: "the wave signals off the top should match the direction the UI says it is in
        // the bottom". The key's waves leave at half a turn, to the left; the room's, up and to the left.
        assertTrue("val waveAim: Float = GlassMath.TAU / 2f," in phase9Source("ui/DoorKeyArt.kt"))
        val room = phase9Source("ui/SourceRoom.kt")
        assertTrue("waveAim = -0.8f * PI.toFloat()" in room)
        assertFalse("waveAim = -0.2f * PI.toFloat()" in room)
    }

    @Test fun theFilePlatesStandWhereTheLicenceBeganAndTheLicenceARowLower() {
        val up = SourceLayout.plan(356f, false, files = true)
        assertBox("File0", up.cell(SourceKey.File, 0).box, 14f, 296f, 161f, 30f)
        assertBox("File1", up.cell(SourceKey.File, 1).box, 181f, 296f, 161f, 30f)
        assertBox("Live", up.cell(SourceKey.Live).box, 22f, 254f, 150f, 28f)
        assertBox("Permit", up.cell(SourceKey.Permit).box, 14f, 332f, 328f, 30f)
        assertBox("Why", up.cell(SourceKey.Why).box, 308f, 332f, 34f, 30f)
        assertBox("Startup", up.cell(SourceKey.Startup).box, 14f, 368f, 328f, 30f)
        near(412f, up.height, "upright height with files")
        val side = SourceLayout.plan(390f, true, files = true)
        assertBox("File0", side.cell(SourceKey.File, 0).box, 160f, 164f, 105f, 28f)
        assertBox("File1", side.cell(SourceKey.File, 1).box, 271f, 164f, 105f, 28f)
        assertBox("Live", side.cell(SourceKey.Live).box, 14f, 208f, 132f, 26f)
        assertBox("Permit", side.cell(SourceKey.Permit).box, 160f, 198f, 216f, 28f)
        assertBox("Why", side.cell(SourceKey.Why).box, 342f, 198f, 34f, 28f)
        assertBox("Startup", side.cell(SourceKey.Startup).box, 160f, 232f, 216f, 28f)
        near(274f, side.height, "sideways height with files")
        // the cards and the tower do not move
        for (row in 0..2) for (wide in listOf(false, true)) {
            val w = if (wide) 390f else 356f
            val a = SourceLayout.plan(w, wide).cell(SourceKey.Card, row).box
            val b = SourceLayout.plan(w, wide, files = true).cell(SourceKey.Card, row).box
            assertBox("card $row", b, a.x, a.y, a.w, a.h)
        }
    }

    @Test fun uprightNumbersAtWidths326And400EqualTheMocks() {
        // the mock's srcLayout, not wide, X = 0, Y = 0: the card width is Wd - 210, the two rows Wd - 28, the why at Wd - 48
        for ((w, card, row, why) in listOf(listOf(326f, 116f, 298f, 278f), listOf(400f, 190f, 372f, 352f))) {
            val p = SourceLayout.plan(w, false)
            assertBox("$w Card0", p.cell(SourceKey.Card, 0).box, 196f, 62f, card, 44f)
            assertBox("$w Card1", p.cell(SourceKey.Card, 1).box, 196f, 114f, card, 44f)
            assertBox("$w Card2", p.cell(SourceKey.Card, 2).box, 196f, 166f, card, 44f)
            assertBox("$w Live", p.cell(SourceKey.Live).box, 22f, 254f, 150f, 28f)
            assertBox("$w Permit", p.cell(SourceKey.Permit).box, 14f, 296f, row, 30f)
            assertBox("$w Why", p.cell(SourceKey.Why).box, why, 296f, 34f, 30f)
            assertBox("$w Startup", p.cell(SourceKey.Startup).box, 14f, 332f, row, 30f)
        }
    }

    @Test fun sidewaysNumbersAtWidths372And428EqualTheMocks() {
        // the mock's srcLayout, wide: the card width is Wd - 174, the why at Wd - 48
        for ((w, card, why) in listOf(listOf(372f, 198f, 324f), listOf(428f, 254f, 380f))) {
            val p = SourceLayout.plan(w, true)
            assertBox("$w Card0", p.cell(SourceKey.Card, 0).box, 160f, 40f, card, 34f)
            assertBox("$w Card1", p.cell(SourceKey.Card, 1).box, 160f, 80f, card, 34f)
            assertBox("$w Card2", p.cell(SourceKey.Card, 2).box, 160f, 120f, card, 34f)
            assertBox("$w Live", p.cell(SourceKey.Live).box, 14f, 208f, 132f, 26f)
            assertBox("$w Permit", p.cell(SourceKey.Permit).box, 160f, 164f, card, 28f)
            assertBox("$w Why", p.cell(SourceKey.Why).box, why, 164f, 34f, 28f)
            assertBox("$w Startup", p.cell(SourceKey.Startup).box, 160f, 198f, card, 28f)
        }
    }

    @Test fun theTowerStandsWhereTheMocksTowerBoxPutsIt() {
        for (w in uprightWidths) {
            val t = SourceLayout.plan(w, false).tower
            near(97f, t.cx, "upright cx")
            near(155f, t.cy, "upright cy")
            near(194f / 30f, t.scale, "upright scale")
        }
        for (w in sidewaysWidths) {
            val t = SourceLayout.plan(w, true).tower
            near(80f, t.cx, "sideways cx")
            near(128f, t.cy, "sideways cy")
            near(5.2f, t.scale, "sideways scale")
        }
    }

    @Test fun everyDrawnBoxIsInsideThePaneWithPadAtTheSides() {
        val pad = SourceLayout.PAD
        for (p in sweep() + sweepFiles()) for (c in p.cells) {
            val b = c.box
            val what = "${name(p)} ${c.key}${c.index}"
            assertTrue(b.x >= pad - eps, "$what left ${b.x}")
            assertTrue(b.right <= p.width - pad + eps, "$what right ${b.right}")
            assertTrue(b.y >= SourceLayout.HEAD_BASELINE, "$what top ${b.y}")
            assertTrue(b.bottom <= p.height - pad + eps, "$what bottom ${b.bottom}")
            assertTrue(b.w > 0f && b.h > 0f, "$what is empty")
        }
    }

    @Test fun noTwoDrawnBoxesOverlapExceptTheWhyInsideThePermit() {
        for (p in plans() + filePlans()) for ((i, a) in p.cells.withIndex()) for (b in p.cells.drop(i + 1)) {
            if (whyInPermit(a, b)) {
                val outer = a.key == SourceKey.Permit
                val permit = if (outer) a.box else b.box
                val why = if (outer) b.box else a.box
                assertTrue(why.x >= permit.x && why.right <= permit.right && why.y >= permit.y && why.bottom <= permit.bottom, "${name(p)} why leaves the permit")
            } else {
                assertFalse(share(a.box, b.box), "${name(p)} ${a.key}${a.index} over ${b.key}${b.index}")
            }
        }
    }

    @Test fun noTwoTouchBoxesOverlapExceptTheWhyInsideThePermitAtEveryHalfDp() {
        val all = sweep()
        assertEquals((900f - 326f) * 2 + 1 + (900f - 372f) * 2 + 1, all.size.toFloat())
        for (p in all + sweepFiles()) for ((i, a) in p.cells.withIndex()) for (b in p.cells.drop(i + 1)) {
            if (whyInPermit(a, b)) continue
            assertFalse(share(a.touch, b.touch), "${name(p)} ${a.key}${a.index} over ${b.key}${b.index}")
        }
    }

    @Test fun everyTouchBoxHoldsItsDrawnBoxStaysUnderTheHeadLineAndInsideThePane() {
        for (p in sweep() + sweepFiles()) for (c in p.cells) {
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

    @Test fun touchBoxesStayClearOfTheTowersBox() {
        for (p in sweep() + sweepFiles()) {
            val tower = towerBox(p)
            for (c in p.cells) assertFalse(share(c.touch, tower), "${name(p)} ${c.key}${c.index} reaches the tower")
        }
    }

    @Test fun touchBoxesGrowOnlyIntoFreeGlassSoTheirHeightsDoNotDependOnWidth() {
        // upright: y, height
        val up = listOf(
            Triple(SourceKey.Card, 0, 62f to 44f), Triple(SourceKey.Card, 1, 114f to 44f), Triple(SourceKey.Card, 2, 166f to 44f),
            // LIVE: 0 free above (the tower's box ends on its top edge), 14 below
            Triple(SourceKey.Live, 0, 254f to 35f),
            // PERMIT: 14 free above, 6 below
            Triple(SourceKey.Permit, 0, 289f to 40f), Triple(SourceKey.Why, 0, 289f to 40f),
            // STARTUP: 6 free above, 14 below
            Triple(SourceKey.Startup, 0, 329f to 40f),
        )
        val side = listOf(
            // a card is 34 tall: 5 short on each side; 10 free over the first, 6 between cards, 10 under the last
            Triple(SourceKey.Card, 0, 35f to 42f), Triple(SourceKey.Card, 1, 77f to 40f), Triple(SourceKey.Card, 2, 117f to 42f),
            Triple(SourceKey.Live, 0, 208f to 33f),
            Triple(SourceKey.Permit, 0, 159f to 36f), Triple(SourceKey.Why, 0, 159f to 36f),
            Triple(SourceKey.Startup, 0, 195f to 39f),
        )
        for (p in sweep()) for ((key, index, yh) in if (p.wide) side else up) {
            val t = p.cell(key, index).touch
            near(yh.first, t.y, "${name(p)} $key$index touch y")
            near(yh.second, t.h, "${name(p)} $key$index touch h")
        }
    }

    @Test fun aCardsTouchBoxIsItsDrawnBoxSideways() {
        // the cards are wide enough already: nothing grows left or right
        for (p in sweep()) for (c in p.cells) {
            if (c.key == SourceKey.Why) continue
            near(c.box.x, c.touch.x, "${name(p)} ${c.key}${c.index} touch x")
            near(c.box.w, c.touch.w, "${name(p)} ${c.key}${c.index} touch w")
        }
    }

    @Test fun theWhyTouchBoxIsItsDrawnBoxWidenedByFiveWithThePermitsTopAndHeight() {
        for (p in sweep()) {
            val why = p.cell(SourceKey.Why)
            val permit = p.cell(SourceKey.Permit)
            val what = name(p)
            near(why.box.x - 5f, why.touch.x, "$what why x")
            near(44f, why.touch.w, "$what why w")
            near(permit.touch.y, why.touch.y, "$what why y")
            near(permit.touch.h, why.touch.h, "$what why h")
        }
    }

    @Test fun atFindsAWhyInsideTheRingsBoxAndAPermitLeftOfIt() {
        val p = SourceLayout.plan(356f, false)
        val why = p.cell(SourceKey.Why)
        val permit = p.cell(SourceKey.Permit)
        // the ring's box: x 308..342, y 296..326; its touch box: x 303..347, y 289..329
        assertSame(why, p.at(why.box.cx, why.box.cy))
        assertSame(why, p.at(308.5f, 300f))
        assertSame(why, p.at(303.5f, 311f))
        assertSame(why, p.at(346.5f, 311f))
        assertSame(why, p.at(325f, 289.5f))
        assertSame(why, p.at(325f, 328.5f))
        // left of the ring's glass the Permit answers
        assertSame(permit, p.at(302.5f, 311f))
        assertSame(permit, p.at(150f, 311f))
        assertSame(permit, p.at(14.5f, 296f))
        // the Permit ends at the pane's pad; right of the Why's glass nothing answers
        assertNull(p.at(347.5f, 311f))
        val side = SourceLayout.plan(390f, true)
        // why x 342..376, y 164..192; touch x 337..381, y 159..195
        assertSame(side.cell(SourceKey.Why), side.at(359f, 178f))
        assertSame(side.cell(SourceKey.Why), side.at(337.5f, 160f))
        assertSame(side.cell(SourceKey.Permit), side.at(336.5f, 178f))
    }

    @Test fun atFindsACellFromAPointInItsTouchBoxAndNothingInAGap() {
        for (p in plans()) for (c in p.cells) {
            assertSame(c, p.at(c.box.cx, c.box.cy), "${name(p)} ${c.key}${c.index} centre")
            assertSame(c, p.at(c.touch.x + 0.01f, c.touch.y + 0.01f), "${name(p)} ${c.key}${c.index} touch corner")
        }
        val p = SourceLayout.plan(356f, false)
        val permit = p.cell(SourceKey.Permit)
        assertSame(permit, p.at(permit.box.x + 20f, permit.box.cy))
        // inside LIVE's grown glass but outside its drawn box
        assertSame(p.cell(SourceKey.Live), p.at(100f, 286f))
        // on the tower, which is not a cell
        assertNull(p.at(97f, 155f))
        // between two cards, which do not grow sideways and already reach 44
        assertNull(p.at(196f, 109f))
        // between the cards and the plinth, right of the plinth
        assertNull(p.at(300f, 260f))
        // above the first card, under the head line
        assertNull(p.at(300f, 40f))
        // outside the pane
        assertNull(p.at(-5f, -5f))
        assertNull(p.at(400f, 500f))
    }

    @Test fun cordIsTheMocksFourPointsForEachRow() {
        // the mock's bz (838): [c.x, my], [c.x - 22 - 5j, my + 8], [fx + 16 + 11 (2 - j), fy + 5], [fx, fy]
        val out = FloatArray(8)
        val cards = listOf(BarBox(196f, 62f, 146f, 44f), BarBox(196f, 114f, 146f, 44f), BarBox(196f, 166f, 146f, 44f))
        val expected = listOf(
            floatArrayOf(196f, 84f, 174f, 92f, 138f, 255f, 100f, 250f),
            floatArrayOf(196f, 136f, 169f, 144f, 127f, 255f, 100f, 250f),
            floatArrayOf(196f, 188f, 164f, 196f, 116f, 255f, 100f, 250f),
        )
        for (row in 0 until 3) {
            SourceLayout.cord(cards[row], row, 100f, 250f, out)
            for (i in 0 until 8) near(expected[row][i], out[i], "row $row point ${i / 2} ${if (i % 2 == 0) "x" else "y"}", 0.0001f)
        }
        // another card and another foot, through the plan's own box
        val c = SourceLayout.plan(390f, true).cell(SourceKey.Card, 2).box
        SourceLayout.cord(c, 2, 83.5f, 200.25f, out)
        val my = 120f + 17f
        val want = floatArrayOf(160f, my, 160f - 22f - 10f, my + 8f, 83.5f + 16f, 205.25f, 83.5f, 200.25f)
        for (i in 0 until 8) near(want[i], out[i], "wide row 2 value $i", 0.0001f)
    }

    @Test fun cordsLeaveTheirCardsLeftEdgeAndEndAtTheFoot() {
        val out = FloatArray(8)
        for (p in plans()) for (row in 0 until 3) {
            val box = p.cell(SourceKey.Card, row).box
            SourceLayout.cord(box, row, p.tower.cx, p.tower.cy + 60f, out)
            near(box.x, out[0], "${name(p)} row $row starts at the card's left edge", 0.0001f)
            near(box.cy, out[1], "${name(p)} row $row starts at the card's middle", 0.0001f)
            near(p.tower.cx, out[6], "${name(p)} row $row ends at the foot x", 0.0001f)
            near(p.tower.cy + 60f, out[7], "${name(p)} row $row ends at the foot y", 0.0001f)
            assertTrue(out[2] < out[0], "${name(p)} row $row leaves to the left")
        }
    }

    @Test fun cordAtGivesTheEndsAndTheMiddle() {
        val cord = FloatArray(8)
        val pt = FloatArray(2)
        SourceLayout.cord(BarBox(196f, 62f, 146f, 44f), 0, 100f, 250f, cord)
        SourceLayout.cordAt(cord, 0f, pt)
        near(196f, pt[0], "u 0 x", 0.0001f)
        near(84f, pt[1], "u 0 y", 0.0001f)
        // (p0 + 3 p1 + 3 p2 + p3) / 8
        SourceLayout.cordAt(cord, 0.5f, pt)
        near(154f, pt[0], "u 0.5 x", 0.0001f)
        near(171.875f, pt[1], "u 0.5 y", 0.0001f)
        SourceLayout.cordAt(cord, 1f, pt)
        near(100f, pt[0], "u 1 x", 0.0001f)
        near(250f, pt[1], "u 1 y", 0.0001f)
        // a straight cord is walked evenly in x at a quarter
        val line = floatArrayOf(0f, 0f, 10f, 10f, 20f, 20f, 30f, 30f)
        SourceLayout.cordAt(line, 0.25f, pt)
        near(7.5f, pt[0], "line x", 0.0001f)
        near(7.5f, pt[1], "line y", 0.0001f)
    }

    @Test fun waveConstantsAreTheContractsNumbers() {
        assertEquals(0.9f, SourceWaves.TRAVEL_S)
        assertEquals(1.2f, SourceWaves.GLINT_S)
        assertEquals(0.35f, SourceWaves.GLINT_TAU_S)
        assertEquals(listOf(9.1f, 12.7f, 15.3f), SourceWaves.PERIOD_S.toList())
        assertEquals(listOf(2.0f, 6.5f, 11.0f), SourceWaves.OFFSET_S.toList())
    }

    /** The first moment row's wave sets out: its clock reads 0 there. */
    private fun start(row: Int): Float = SourceWaves.PERIOD_S[row] - SourceWaves.OFFSET_S[row]

    @Test fun strayUTravelsFromZeroToOneInNineTenthsOfASecond() {
        for (row in 0 until 3) {
            val t0 = start(row)
            val period = SourceWaves.PERIOD_S[row]
            assertEquals(-1f, SourceWaves.strayU(t0 - 0.01f, row), "row $row just before")
            near(0.01f / 0.9f, SourceWaves.strayU(t0 + 0.01f, row), "row $row just after", 0.002f)
            near(0.5f, SourceWaves.strayU(t0 + 0.45f, row), "row $row half way", 0.002f)
            near(0.89f / 0.9f, SourceWaves.strayU(t0 + 0.89f, row), "row $row last moment", 0.002f)
            assertEquals(-1f, SourceWaves.strayU(t0 + 0.91f, row), "row $row just done")
            assertEquals(-1f, SourceWaves.strayU(t0 + 5f, row), "row $row resting")
            // the clock repeats, forward and (before 0) backward
            near(0.5f, SourceWaves.strayU(t0 + 3f * period + 0.45f, row), "row $row three periods on", 0.002f)
            near(0.5f, SourceWaves.strayU(t0 - period + 0.45f, row), "row $row a period back", 0.002f)
            near(0.5f, SourceWaves.strayU(t0 - 4f * period + 0.45f, row), "row $row four periods back", 0.002f)
            for (i in 0..100) {
                val u = SourceWaves.strayU(t0 + 0.0089f * i, row)
                assertTrue(u >= 0f && u < 1f, "row $row u $u at step $i")
            }
        }
        // at t = 0 each row's clock reads its own offset, and only an offset under 0.9 would travel
        for (row in 0 until 3) assertEquals(-1f, SourceWaves.strayU(0f, row), "row $row at 0")
    }

    @Test fun glintIsOneFallingToZeroAfterTheWaveArrives() {
        for (row in 0 until 3) {
            val t0 = start(row)
            val arrive = t0 + 0.9f
            val period = SourceWaves.PERIOD_S[row]
            assertEquals(0f, SourceWaves.glint(t0 - 0.01f, row), "row $row before")
            assertEquals(0f, SourceWaves.glint(t0 + 0.45f, row), "row $row while travelling")
            assertEquals(0f, SourceWaves.glint(t0 + 0.89f, row), "row $row last travelling moment")
            near(exp(-0.01f / 0.35f), SourceWaves.glint(arrive + 0.01f, row), "row $row on arrival", 0.005f)
            near(exp(-1f), SourceWaves.glint(arrive + 0.35f, row), "row $row one tau", 0.005f)
            near(exp(-1.19f / 0.35f), SourceWaves.glint(arrive + 1.19f, row), "row $row last moment", 0.005f)
            assertEquals(0f, SourceWaves.glint(arrive + 1.21f, row), "row $row just done")
            assertEquals(0f, SourceWaves.glint(arrive + 5f, row), "row $row resting")
            near(exp(-1f), SourceWaves.glint(arrive + 2f * period + 0.35f, row), "row $row two periods on", 0.005f)
            near(exp(-1f), SourceWaves.glint(arrive - 3f * period + 0.35f, row), "row $row three periods back", 0.005f)
            var last = 1.01f
            for (i in 1..119) {
                val g = SourceWaves.glint(arrive + 0.01f * i, row)
                assertTrue(g > 0f && g < last, "row $row glint $g at step $i is not falling")
                last = g
            }
        }
    }

    @Test fun strayUAndGlintNeverShareAMoment() {
        // the glint begins where the travel ends
        for (row in 0 until 3) for (i in 0 until 6000) {
            val t = i * 0.01f + 0.005f
            assertFalse(SourceWaves.strayU(t, row) >= 0f && SourceWaves.glint(t, row) > 0f, "row $row at $t")
        }
    }

    @Test fun rowsTravelAtTheSameTimeOnlyAtThreeShortMomentsInTheFirstMinute() {
        // The clocks do overlap. Sampled at the middle of every tenth of a second (every edge lies on a tenth),
        // two rows travel together at 19.6-19.8 (rows 1, 2), 34.9-35.3 (rows 0, 2) and 44.3-44.4 (rows 0, 1).
        val together = ArrayList<Int>()
        for (n in 0 until 600) {
            val t = (n + 0.5f) / 10f
            val travelling = (0 until 3).count { SourceWaves.strayU(t, it) >= 0f }
            assertTrue(travelling <= 2, "three rows travel at $t")
            if (travelling == 2) together.add(n)
        }
        assertEquals(listOf(196, 197, 349, 350, 351, 352, 443), together)
        // the pairs
        fun pairAt(n: Int): List<Int> = (0 until 3).filter { SourceWaves.strayU((n + 0.5f) / 10f, it) >= 0f }
        assertEquals(listOf(1, 2), pairAt(196))
        assertEquals(listOf(0, 2), pairAt(350))
        assertEquals(listOf(0, 1), pairAt(443))
        // row 0 hands over to row 1 at 7.1 with no overlap: row 1 ends where row 0 starts
        assertEquals(listOf(1), pairAt(70))
        assertEquals(listOf(0), pairAt(71))
    }
}
