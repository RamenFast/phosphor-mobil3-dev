package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.test.*

/** The bar's numbers, computed by the production layout. Not Compose measurement. */
class BarLayoutTest {
    private val uprightWidths = listOf(336f, 364f, 388f, 428f, 600f)
    private val sidewaysWidths = listOf(560f, 640f, 700f, 756f, 812f)

    private fun plans(strip: Boolean = true): List<BarPlan> =
        uprightWidths.map { BarLayout.plan(BarProfile.Upright, it, true, true, true, strip) } +
            sidewaysWidths.map { BarLayout.plan(BarProfile.Sideways, it, true, true, true, strip) }

    private fun name(p: BarPlan) = "${p.profile} ${p.width}"

    @Test fun everyFingerTargetIsAtLeastFortyFourDpBothWaysInBothProfiles() {
        assertEquals(44f, BarLayout.MIN_TOUCH)
        for (strip in listOf(true, false)) for (p in plans(strip)) {
            for (seat in BarSeat.entries) {
                val t = assertNotNull(p.touch(seat), "${name(p)} $seat")
                assertTrue(t.w >= BarLayout.MIN_TOUCH, "${name(p)} $seat is ${t.w} wide")
                assertTrue(t.h >= BarLayout.MIN_TOUCH, "${name(p)} $seat is ${t.h} tall")
            }
            p.strip?.let {
                assertTrue(it.h >= BarLayout.MIN_TOUCH, "${name(p)} strip is ${it.h} tall")
                assertTrue(it.w >= 100f, "${name(p)} strip is ${it.w} wide")
            }
        }
        assertEquals(SliderGeometry.HIT_LANE_DP.toFloat(), BarLayout.STRIP_TOUCH)
    }

    @Test fun noTwoTargetsShareGlassAndNoneHangsOffThePlate() {
        for (strip in listOf(true, false)) for (p in plans(strip)) {
            val boxes = BarSeat.entries.map { it.name to p.touch(it)!! } + listOfNotNull(p.strip?.let { "strip" to it })
            for ((i, a) in boxes.withIndex()) {
                assertTrue(a.second.x >= 0f && a.second.right <= p.width + 0.001f, "${name(p)} ${a.first} x")
                assertTrue(a.second.y >= 0f && a.second.bottom <= p.height + 0.001f, "${name(p)} ${a.first} y")
                for (b in boxes.drop(i + 1)) {
                    assertFalse(a.second.overlaps(b.second), "${name(p)} ${a.first} over ${b.first}")
                }
            }
            for (seat in BarSeat.entries) {
                val k = p.key(seat)!!
                val t = p.touch(seat)!!
                assertTrue(t.x <= k.x && t.right >= k.right - 0.001f, "${name(p)} $seat touch narrower than its key")
                assertTrue(t.y <= k.y && t.bottom >= k.bottom, "${name(p)} $seat touch shorter than its key")
                assertSame(seat, p.seatAt(k.cx, k.cy))
            }
            p.quiet?.let { q ->
                assertNull(p.seatAt(q.cx, q.cy), "${name(p)}: the quiet square answers to a key")
            }
        }
    }

    @Test fun theUprightRowFitsAPhoneThreeHundredSixtyDpWideWithEveryKeyShown() {
        // 360 dp of screen less the card's 12 dp margin on each side.
        val p = BarLayout.plan(BarProfile.Upright, 336f, true, true, true, true)
        val order = listOf(BarSeat.Tv, BarSeat.Tower, BarSeat.Prev, BarSeat.Play, BarSeat.Next, BarSeat.Faders)
        for ((a, b) in order.zipWithNext()) {
            assertTrue(p.key(a)!!.right <= p.key(b)!!.x, "$a runs into $b")
        }
        assertTrue(p.key(BarSeat.Faders)!!.right <= 336f)
        assertEquals(46f, p.key(BarSeat.Play)!!.w)
        assertEquals(98f + BarLayout.SEAT, p.height)
        // The quiet square keeps a place there.
        assertEquals(336f - BarLayout.UP_TRAIL, p.key(BarSeat.Faders)!!.right)
        assertTrue(p.quiet!!.w >= BarLayout.QUIET_MIN_W)
        assertTrue(p.quiet!!.x >= p.key(BarSeat.Next)!!.right && p.quiet!!.right <= p.key(BarSeat.Faders)!!.x)
        // The mock's own plate, 364 wide: every key where the drawing has it.
        val mock = BarLayout.plan(BarProfile.Upright, 364f, true, true, true, true)
        val xs = order.map { mock.key(it)!!.x }
        assertEquals(listOf(5f, 56f, 109f, 159f, 209f), xs.take(5))
        // The faders stood at 307, 11 dp from the plate's edge. Their ink then stood 5.4 dp further from
        // it than the TV's from the left edge (Ben, 2026-12-07: "move the settings a bit closer to match").
        assertEquals(1.8f, BarLayout.UP_TRAIL)
        assertTrue(kotlin.math.abs(xs[5] - 316.2f) < 0.001f, "faders at ${xs[5]}")
        assertTrue(kotlin.math.abs(mock.quiet!!.x - 266.6f) < 0.001f, "quiet at ${mock.quiet!!.x}")
        assertEquals(38f, mock.quiet!!.w)
        // The swipe-up mark is midway between the Next key and the faders' key at every width that has it.
        for (w in listOf(336f, 348f, 360f, 364f, 400f)) {
            val plan = BarLayout.plan(BarProfile.Upright, w, true, true, true, true)
            val middle = (plan.key(BarSeat.Next)!!.right + plan.key(BarSeat.Faders)!!.x) / 2f
            assertTrue(kotlin.math.abs(plan.quiet!!.cx - middle) < 0.001f, "$w: mark at ${plan.quiet!!.cx}, middle $middle")
        }
    }

    @Test fun theSidewaysPlateIsTheMocksAtTheMocksWidthAndKeepsItsShouldersOnANarrowerPhone() {
        val mock = BarLayout.plan(BarProfile.Sideways, 812f, true, true, true, true)
        assertEquals(74f + BarLayout.SEAT, mock.height)
        // The two ends mirror each other. The tower alone stands off its mirrored place, for its waves.
        assertEquals(listOf(39f, 97f, 155f), listOf(BarSeat.Prev, BarSeat.Play, BarSeat.Next).map { mock.key(it)!!.cx })
        assertEquals(listOf(155f, 92f, 39f), listOf(BarSeat.Tv, BarSeat.Tower, BarSeat.Faders).map { 812f - mock.key(it)!!.cx })
        assertEquals(50f, mock.key(BarSeat.Tower)!!.w)
        // The title and the wire run from the foot of one slope to the foot of the other.
        assertEquals(listOf(mock.outline[6], mock.outline[8]), listOf(mock.title!!.x, mock.title!!.right))
        assertEquals(212f, mock.title!!.x)
        assertEquals(388f, mock.title!!.w)
        assertEquals(listOf(212f, 600f), listOf(mock.wireX0, mock.wireX1))
        val phone = BarLayout.plan(BarProfile.Sideways, 700f, true, true, true, true)
        assertEquals(mock.key(BarSeat.Next)!!.x, phone.key(BarSeat.Next)!!.x)
        assertEquals(812f - mock.key(BarSeat.Tv)!!.x, 700f - phone.key(BarSeat.Tv)!!.x)
        assertEquals(276f, phone.title!!.w)
        assertNull(phone.quiet)
        assertSame(BarProfile.Sideways, BarLayout.profileFor(true, 700f))
        assertSame(BarProfile.Upright, BarLayout.profileFor(true, 559f))
        assertSame(BarProfile.Upright, BarLayout.profileFor(false, 900f))
    }

    // Ben, 2026-12-04: the title and the seek bar looked different sideways and upright.
    @Test fun theTitleAndTheWireAreTheSameSizesInBothProfiles() {
        val up = BarLayout.plan(BarProfile.Upright, 336f, true, true, true, true)
        val side = BarLayout.plan(BarProfile.Sideways, 700f, true, true, true, true)
        // The words are one size. Upright their plate is a pixel shorter, clear of the cut corners.
        assertEquals(BarLayout.TITLE_H, side.title!!.h)
        assertEquals(BarLayout.TITLE_H - 1f, up.title!!.h)
        assertEquals(up.wireY - up.title!!.bottom, side.wireY - side.title!!.bottom)
        assertEquals(up.strip!!.h, side.strip!!.h)
        for (p in listOf(up, side)) {
            val s = p.strip!!
            val t = p.title!!
            assertTrue(s.contains(t.x, t.y) && s.contains(t.right - 0.01f, t.bottom - 0.01f), "${name(p)} title outside its strip")
            assertTrue(p.wireY > t.bottom && p.wireY < s.bottom, "${name(p)} wire outside its strip")
            assertEquals(t.x, p.wireX0)
            assertEquals(t.right, p.wireX1, 0.001f)
            // Slim to look at: the drawn pair is well under the height a finger gets.
            assertTrue(p.wireY - t.y <= 24f)
        }
    }

    // Ben, 2027-01-01: "numerical time information could be to the left of the track/artist/player
    // button in a button of it's own".
    @Test fun theTimesKeyStandsAtTheHeadOfTheTitlesLineAndTakesOnlyItsOwnTap() {
        val small = TrackTime.width(225_000L, open = false)
        val open = TrackTime.width(225_000L, open = true)
        for (profile in BarProfile.entries) for (w in if (profile == BarProfile.Upright) uprightWidths else listOf(640f, 756f, 808f)) {
            val bare = BarLayout.plan(profile, w, true, true, true, true)
            assertNull(bare.time)
            assertFalse(bare.stripTapIsTime(0f, 0f))
            for (asked in listOf(small, open)) {
                val p = BarLayout.plan(profile, w, true, true, true, true, asked, small)
                val k = p.time!!
                val t = p.title!!
                val s = p.strip!!
                assertEquals(bare.title!!.x, k.x)
                assertEquals(bare.title!!.right, t.right, 0.001f)
                assertEquals(listOf(t.y, t.h), listOf(k.y, k.h))
                assertEquals(k.right + BarLayout.TIME_GAP, t.x, 0.001f)
                assertTrue(t.w >= BarLayout.TITLE_MIN_W, "${name(p)} title ${t.w}")
                // The wire under them does not move.
                assertEquals(listOf(bare.wireX0, bare.wireX1), listOf(p.wireX0, p.wireX1))
                assertTrue(p.stripTapIsTime(0f, 0f) && p.stripTapIsTime(k.cx - s.x, k.cy - s.y))
                assertFalse(p.stripTapIsTime(t.x - s.x, t.cy - s.y))
                assertFalse(p.stripTapIsTime(k.cx - s.x, p.wireY - s.y))
                assertTrue(k.right + BarLayout.TIME_GAP / 2f - s.x >= 42f, "a finger's width")
            }
        }
        // A middle too narrow for the length keeps the place, and one too narrow for that keeps the name.
        val snug = BarLayout.plan(BarProfile.Sideways, 590f, true, true, true, true, open, small)
        assertEquals(small, snug.time!!.w)
        assertNull(BarLayout.plan(BarProfile.Sideways, 560f, true, true, true, true, open, small).time)
        assertNull(BarLayout.plan(BarProfile.Upright, 336f, true, true, true, false, open, small).time)
    }

    @Test fun theTimeCountsWithoutMovingTheLineAndIsExactUnderAFinger() {
        assertEquals("1:23", TrackTime.here(83_456L, 225_000L))
        assertEquals(" / 3:45", TrackTime.whole(225_000L))
        assertEquals("1:23.456", TrackTime.exact(83_456L))
        assertEquals("0:00.000", TrackTime.exact(0L))
        assertEquals(" 9:59", TrackTime.here(599_999L, 601_000L))
        assertEquals("1:02:03.007", TrackTime.exact(3_723_007L))
        assertEquals("   0:05", TrackTime.here(5_000L, 3_723_000L))
        for (at in listOf(0L, 59_999L, 600_000L, 3_700_000L)) {
            assertEquals(TrackTime.brief(3_723_000L).length, TrackTime.here(at, 3_723_000L).length)
        }
    }

    @Test fun theTitleStandsClearOfThePlatesEdgeUprightAndSideways() {
        for (w in uprightWidths) {
            val up = BarLayout.plan(BarProfile.Upright, w, true, true, true, true)
            // Upright the plate's top edge is the strip's top.
            assertEquals(BarLayout.TITLE_TOP + 1f, up.title!!.y, name(up))
            // Both ends of the line stand inside the bevel, mitres and all.
            assertTrue(up.title!!.x > up.inner[2] && up.title!!.right < up.inner[4], name(up))
            assertTrue(up.title!!.y > up.inner[3], name(up))
        }
        for (w in sidewaysWidths) {
            val side = BarLayout.plan(BarProfile.Sideways, w, true, true, true, true)
            // Sideways the edge over the title is the floor of the notch between the shoulders.
            val notchFloor = side.height - BarLayout.SEAT - BarLayout.STRIP_H
            assertEquals(notchFloor, side.outline[7], name(side))
            assertEquals(BarLayout.TITLE_TOP, side.title!!.y - notchFloor, name(side))
        }
    }

    @Test fun aKeyTheSourceCannotServeLeavesItsPlaceEmptyAndMovesNothing() {
        for (profile in BarProfile.entries) {
            val w = if (profile == BarProfile.Upright) 336f else 700f
            val all = BarLayout.plan(profile, w, true, true, true, true)
            val bare = BarLayout.plan(profile, w, false, true, false, true)
            assertNull(bare.key(BarSeat.Prev))
            assertNull(bare.touch(BarSeat.Next))
            assertNull(bare.seatAt(all.key(BarSeat.Prev)!!.cx, all.key(BarSeat.Prev)!!.cy))
            for (seat in listOf(BarSeat.Play, BarSeat.Tv, BarSeat.Tower, BarSeat.Faders)) {
                assertEquals(all.key(seat)!!.x, bare.key(seat)!!.x)
                assertEquals(all.touch(seat)!!.w, bare.touch(seat)!!.w)
            }
            assertEquals(all.height, bare.height)
        }
    }

    @Test fun withoutATitleOrAWireTheUprightPlateIsOnlyItsRowAndTheSidewaysPlateKeepsItsShape() {
        val up = BarLayout.plan(BarProfile.Upright, 336f, false, true, false, false)
        assertNull(up.strip)
        assertNull(up.title)
        assertEquals(62f + BarLayout.SEAT, up.height)
        assertEquals(62f + BarLayout.SEAT, up.touch(BarSeat.Play)!!.h)
        val side = BarLayout.plan(BarProfile.Sideways, 700f, false, true, false, false)
        assertNull(side.strip)
        assertEquals(74f + BarLayout.SEAT, side.height)
        assertContentEquals(
            BarLayout.plan(BarProfile.Sideways, 700f, true, true, true, true).outline, side.outline,
        )
    }

    // Ben, 2027-01-01: "floating on nothing rather than being on the bottom of the screen", then
    // "please still show the edge/frame, just please ensure there is not a gap there".
    @Test fun theFramesFootIsOnTheGlasssEdgeWhereverTheBarHasWalked() {
        for (p in plans()) for (walked in -2..2) {
            val edge = p.height - walked / 2.8125f
            val o = BarLayout.stood(p.outline, edge)
            val inner = BarLayout.inset(o, BarLayout.BEVEL)
            val ys = o.filterIndexed { i, _ -> i % 2 == 1 }
            assertEquals(edge, ys.max(), name(p))
            assertEquals(2, ys.count { it == edge })
            // The whole bevel along the foot is on the glass.
            assertEquals(edge - BarLayout.BEVEL, inner.filterIndexed { i, _ -> i % 2 == 1 }.max(), 0.001f)
            // Nothing above the two low corners moves.
            assertContentEquals(p.outline.copyOf(o.size - 8), o.copyOf(o.size - 8))
        }
        assertContentEquals(plans().first().outline, BarLayout.stood(plans().first().outline, plans().first().height))
    }

    // An S25's glass is rounded by 102 px at 450 dpi, and the plate stands 12 dp in from each side.
    @Test fun thePhonesRoundCornerLeavesTheFramesLowCornersWhole() {
        val r = 102f / 2.8125f
        val half = (12f + BarLayout.FOOT_CUT) / 2f // the middle of the cut, in from both edges
        assertTrue(kotlin.math.hypot(r - half, r - half) < r - 1f, "the cut itself")
        // Where the cut meets the glass's edge the curve takes less than a third of the bevel.
        val x = r - (12f + BarLayout.FOOT_CUT)
        assertTrue(r - kotlin.math.sqrt(r * r - x * x) < BarLayout.BEVEL / 3f)
        val console = phase8Source("ui/Console.kt")
        assertFalse("bottom = Dim.cardMarginBottom" in console)
        assertTrue("belowPx = { underBar - walk.value.y }" in console)
    }

    @Test fun theStonesStandOnOneFloorInsideTheirKeys() {
        for (p in plans()) {
            for (seat in listOf(BarSeat.Prev, BarSeat.Play, BarSeat.Next)) {
                val k = p.key(seat)!!
                val h = p.stoneHeight(seat)
                assertTrue(h in 30f..40f)
                assertEquals(p.floorY, p.stoneCenterY(seat) + h / 2f, 0.001f)
                assertTrue(p.stoneCenterY(seat) - h / 2f >= k.y && p.floorY <= k.bottom, "${name(p)} $seat")
            }
            assertTrue(p.stoneHeight(BarSeat.Play) > p.stoneHeight(BarSeat.Prev))
        }
    }

    @Test fun theBevelRunsInsideTheOutlineAndATapCanRunTheWholeTopEdge() {
        for (p in plans()) {
            val n = p.outline.size / 2
            assertEquals(p.outline.size, p.inner.size)
            for (i in 0 until n) {
                val x = p.inner[2 * i]
                val y = p.inner[2 * i + 1]
                assertTrue(x > 0f && x < p.width && y > 0f && y < p.height, "${name(p)} inner point $i")
                val moved = kotlin.math.hypot(x - p.outline[2 * i], y - p.outline[2 * i + 1])
                assertTrue(moved >= BarLayout.BEVEL - 0.001f && moved < BarLayout.BEVEL * 3f, "${name(p)} mitre $i = $moved")
            }
            // Straight edges move in by exactly the bevel: the bottom edge is the plainest witness.
            assertEquals(p.height - BarLayout.BEVEL, p.inner[2 * (n - 2) + 1], 0.001f)
            assertTrue(p.topLength > p.width - 2f * BarLayout.UP_CUT)
            assertEquals(p.outline[0], p.topX(0f), 0.001f)
            assertEquals(p.outline[1], p.topY(0f), 0.001f)
            assertEquals(p.outline[2 * (p.topCount - 1)], p.topX(p.topLength), 0.01f)
            assertTrue(p.topX(p.topLength + 1f).isNaN())
            assertTrue(p.topX(-1f).isNaN())
            var d = 0f
            while (d <= p.topLength) {
                val x = p.topX(d)
                assertTrue(abs(p.topDistanceAt(x) - d) < 0.05f, "${name(p)} at $d")
                d += 7.3f
            }
        }
    }

    // The strip is the seek lane: the gesture's inset track has to end on the drawn wire's ends.
    @Test fun theSeekLanesInsetTrackLandsOnTheWireAtEveryDensity() {
        for (p in plans()) for (density in listOf(1f, 2.625f, 3f)) {
            val s = p.strip!!
            val g = SliderGeometry(s.w * density, density)
            assertEquals(p.wireX0, s.x + g.start / density, 0.001f, "${name(p)} x0 at $density")
            assertEquals(p.wireX1, s.x + g.end / density, 0.001f, "${name(p)} x1 at $density")
        }
    }

    @Test fun aTapOnTheWordsIsTheTitlesAndATapOnTheWireSeeks() {
        for (p in plans()) {
            val s = p.strip!!
            val t = p.title!!
            assertTrue(p.stripTapIsTitle(0f), name(p))
            assertTrue(p.stripTapIsTitle(t.cy - s.y), name(p))
            assertTrue(p.stripTapIsTitle(t.bottom - s.y), name(p))
            assertFalse(p.stripTapIsTitle(p.wireY - s.y), name(p))
            assertFalse(p.stripTapIsTitle(s.h - 0.5f), name(p))
        }
        assertFalse(BarLayout.plan(BarProfile.Upright, 336f, true, true, true, false).stripTapIsTitle(0f))
    }

    @Test fun aFingerLiftsTheStoneAClickSetsItOffAndASlideAwaySetsItDown() {
        val touch = StoneTouch(from = StoneKind.Play, to = StoneKind.Play)
        touch.down(2f)
        assertTrue(touch.hov && touch.held)
        assertEquals(2f, touch.hovAt)
        touch.down(2.5f) // the same finger, still down: the hover began once
        assertEquals(2f, touch.hovAt)
        assertEquals(1f, BarMotion.pose(BarSeat.Play, false, touch, 3f, 0.5f, BarMotion.NEVER, 1f, false).pose.gold)
        touch.click(3f, StoneKind.Play)
        assertFalse(touch.hov || touch.held)
        assertEquals(3f, touch.pressAt)
        assertEquals(3f, touch.outAt)
        assertSame(StoneKind.Play, touch.from)
        // The glyph the stone turns into is whatever the player reports once the old one has had its move.
        touch.to = StoneKind.Pause
        assertSame(StoneKind.Play, BarMotion.pose(BarSeat.Play, true, touch, 3.1f, 0.5f, BarMotion.NEVER, 1f, false).kind)
        assertSame(StoneKind.Pause, BarMotion.pose(BarSeat.Play, true, touch, 3.3f, 0.5f, BarMotion.NEVER, 1f, false).kind)
        touch.to = StoneKind.Play // the player refused: the stone never claims a state it was not given
        assertSame(StoneKind.Play, BarMotion.pose(BarSeat.Play, false, touch, 3.3f, 0.5f, BarMotion.NEVER, 1f, false).kind)
        val away = StoneTouch(from = StoneKind.Next, to = StoneKind.Next)
        away.down(1f)
        away.leave(1.4f)
        assertFalse(away.hov || away.held)
        assertEquals(1.4f, away.outAt)
        assertEquals(BarMotion.NEVER, away.pressAt)
    }

    @Test fun withNoEarTheGlassIsLitWhileSoundFlowsAndReportsNoBeat() {
        val s = BarSignal()
        assertEquals(BarSignal.DARK, s.env)
        var t = 0f
        repeat(240) {
            t += 1f / 120f
            s.step(1f / 120f, t, flowing = true)
        }
        assertEquals(BarSignal.LIT, s.env, 0.01f)
        assertEquals(2f, s.sig, 0.01f)
        assertTrue(s.ph > 0f && s.rxAt > 0f)
        assertEquals(BarMotion.NEVER, s.beatAt)
        val sig = s.sig
        repeat(240) {
            t += 1f / 120f
            s.step(1f / 120f, t, flowing = false)
        }
        assertEquals(BarSignal.DARK, s.env, 0.01f)
        assertEquals(sig, s.sig)
        s.snap(true)
        assertEquals(BarSignal.LIT, s.env)
        // No beat was heard, so no stone hops: the pose at rest has no lift whenever it is asked.
        val still = StoneTouch(from = StoneKind.Prev, to = StoneKind.Prev)
        for (i in 0..40) {
            assertEquals(0f, BarMotion.pose(BarSeat.Prev, true, still, i * 0.37f, s.env, s.beatAt, s.beatAcc, false).pose.y)
        }
    }

    @Test fun aLongFrameIsAPauseAndTheFirstFrameMovesNothing() {
        assertEquals(0f, FrameStep.delta(0L, 5_000_000_000L))
        assertEquals(1f / 120f, FrameStep.delta(1_000_000_000L, 1_008_333_333L), 0.0001f)
        assertEquals(FrameStep.MAX_STEP_S, FrameStep.delta(1_000_000_000L, 9_000_000_000L))
        assertEquals(0f, FrameStep.delta(2_000_000_000L, 1_000_000_000L))
        assertTrue(FrameStep.WAKE_S > 0.46f + 0.35f) // a press swaps its glyph at .46 s and its flash lasts .35
    }

    @Test fun theBurnInWalkStaysWithinTwoPixelsAndClosesItsOrbit() {
        var moves = 0
        for (s in 0 until BurnIn.PERIOD_S) {
            val here = BurnIn.at(s)
            assertTrue(abs(here.x) <= 2 && abs(here.y) <= 2, "second $s")
            if (BurnIn.at(s + 1) != here) moves++
        }
        assertEquals(BurnIn.at(0), BurnIn.at(BurnIn.PERIOD_S))
        // It moves, and far less often than once a second: nothing has to ask it every frame.
        assertTrue(moves in 1..BurnIn.PERIOD_S / 2, "moves $moves")
    }

    @Test fun aCalmClockDrawsEveryOtherFrameOfA120HzScreenUntilATouch() {
        val frame = 8_333_333L
        val at = 1_000_000_000L
        assertEquals(false, FrameStep.due(at, at + frame))
        assertTrue(FrameStep.due(at, at + 2 * frame))
        assertTrue(FrameStep.due(at, at + 11_111_111L)) // a 90 Hz screen keeps every frame
        assertTrue(FrameStep.due(at, at + 16_666_667L)) // and a 60 Hz one
        assertTrue(FrameStep.due(at, at)) // the frame another clock has just drawn

        val clock = BarClock()
        var now = 50_000_000_000L
        fun drawn(frames: Int, calm: Boolean): Int {
            var n = 0
            repeat(frames) {
                now += frame
                clock.step(now, calm)
                if (clock.shownAt == now) n++
            }
            return n
        }
        clock.step(now, true)
        assertEquals(120, drawn(120, true)) // born busy: the room's arrival has every frame
        drawn(60, true)
        assertEquals(60, drawn(120, true)) // at rest under a room
        assertEquals(120, drawn(120, false)) // no room: every frame, as before
        drawn(2, true)
        clock.nudge()
        assertEquals(120, drawn(120, true)) // a touch brings every frame back
        // time itself never skips: 542 frames of a 120th
        assertEquals((120 + 60 + 120 + 120 + 2 + 120) / 120f, clock.now(), 0.01f)
    }
}
