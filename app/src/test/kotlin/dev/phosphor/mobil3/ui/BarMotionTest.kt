package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The bar's stone motion, held against numbers worked out from the design mock's formulas.
 * Every expected value below is the mock's own arithmetic at the stated time. No Compose is executed.
 */
class BarMotionTest {
    private fun near(expected: Float, actual: Float, eps: Float = 1e-4f) =
        assertTrue(abs(expected - actual) <= eps, "expected $expected, got $actual")

    private fun samePose(a: StonePose, b: StonePose, eps: Float = 1e-4f) {
        near(a.x, b.x, eps); near(a.y, b.y, eps); near(a.sy, b.sy, eps); near(a.s, b.s, eps)
        near(a.rx, b.rx, eps); near(a.ry, b.ry, eps); near(a.rz, b.rz, eps)
        near(a.flash, b.flash, eps); near(a.phase, b.phase, eps); near(a.live, b.live, eps)
        near(a.gold, b.gold, eps)
        assertEquals(a.parts == null, b.parts == null)
    }

    private fun touch(kind: StoneKind) = StoneTouch(from = kind, to = kind)

    private fun frame(
        seat: BarSeat, touch: StoneTouch, t: Float, env: Float = 0f,
        beatAt: Float = BarMotion.NEVER, beatAcc: Float = 0f, playing: Boolean = false,
    ) = BarMotion.pose(seat, playing, touch, t, env, beatAt, beatAcc, reduced = false)

    @Test fun theCurvesMeetTheirEndpoints() {
        near(0f, BarMotion.clamp(-3f)); near(1f, BarMotion.clamp(7f)); near(0.4f, BarMotion.clamp(0.4f))
        near(0f, BarMotion.smooth(0f)); near(1f, BarMotion.smooth(1f)); near(0.5f, BarMotion.smooth(0.5f))
        near(0f, BarMotion.smooth(-1f)); near(1f, BarMotion.smooth(2f))
        near(0f, BarMotion.easeOut(0f)); near(1f, BarMotion.easeOut(1f)); near(0.875f, BarMotion.easeOut(0.5f))
        near(0f, BarMotion.easeIn(0f)); near(1f, BarMotion.easeIn(1f)); near(0.125f, BarMotion.easeIn(0.5f))
        near(0f, BarMotion.hop(0f, 0.4f)); near(0f, BarMotion.hop(1f, 0.4f)); near(0.4f, BarMotion.hop(0.5f, 0.4f))
        near(1.1f, BarMotion.stretch(0f, 0.1f)); near(1.1f, BarMotion.stretch(1f, 0.1f)); near(1f, BarMotion.stretch(0.5f, 0.1f))
        near(0.5f, BarMotion.dcos(0f, 0.5f, 4.4f, 0.1f)); near(0f, BarMotion.dsin(0f, 0.5f, 4.4f, 0.1f))
        near(0f, BarMotion.dcos(-0.01f, 0.5f, 4.4f, 0.1f)); near(0f, BarMotion.dsin(-0.01f, 0.5f, 4.4f, 0.1f))
        near((0.5 * exp(-1.0)).toFloat(), BarMotion.dcos(0.1f, 0.5f, 10f, 0.1f))
    }

    @Test fun aHoverCrouchesThenHopsAndLandsAtHold() {
        val crouch = BarMotion.rest().also { BarMotion.hoverPose(it, 0.03f, 1) }
        near(0.95f, crouch.sy)
        near(0f, crouch.y)
        val up = BarMotion.rest().also { BarMotion.hoverPose(it, 0.21f, 1) }
        near(0.47f, up.y)
        val landed = BarMotion.rest().also { BarMotion.hoverPose(it, 0.36f, 1) }
        near(BarMotion.HOLD, landed.y)
        near(0.88f, landed.sy)
        near(0.8f, landed.flash)
        val settled = BarMotion.rest().also { BarMotion.hoverPose(it, 1f, 1) }
        near(BarMotion.HOLD, settled.y)
        near(1.03f, settled.s)
        near(1f, settled.sy, 1e-3f)
    }

    @Test fun theHoverWobbleLeansTheLeftStoneOneWayAndTheOthersTheOther() {
        val left = BarMotion.rest().also { BarMotion.hoverPose(it, 0.5f, -1) }
        val right = BarMotion.rest().also { BarMotion.hoverPose(it, 0.5f, 1) }
        near(-1.20046f, left.rz)
        near(1.20046f, right.rz)
        near(2.94629f, left.ry)
        near(1.01769f, left.s)
        near(0.24912f, left.flash)
    }

    @Test fun anUnhoverSetsTheStoneBackOnTheFloor() {
        val start = BarMotion.rest().also { BarMotion.unhoverPose(it, 0f) }
        near(BarMotion.HOLD, start.y)
        near(1.03f, start.s)
        val half = BarMotion.rest().also { BarMotion.unhoverPose(it, 0.11f) }
        near(0.1225f, half.y)
        near(1.015f, half.s)
        val down = BarMotion.rest().also { BarMotion.unhoverPose(it, 0.22f) }
        near(0f, down.y)
        near(0.93f, down.sy)
        val still = BarMotion.rest().also { BarMotion.unhoverPose(it, 0.5f) }
        near(0f, still.y)
        near(1f, still.sy, 1e-3f)
    }

    @Test fun playDashesForwardToAboutHalfAGlyphAtTheSwapAndComesHome() {
        val first = BarMotion.pressPose(StoneKind.Play, 0.06f, 0f)
        near(0f, first.x)
        near(0.86f, first.sy)
        near(0.9f, first.flash)
        near(-0.3f, first.phase)
        near(1f, first.live)
        near(0.48125f, BarMotion.pressPose(StoneKind.Play, 0.16f, 0f).x)
        near(-7f, BarMotion.pressPose(StoneKind.Play, 0.16f, 0f).rz)
        val top = BarMotion.pressPose(StoneKind.Play, 0.26f, 0f)
        near(0.55f, top.x)
        near(-14f, top.rz)
        near(0.275f, BarMotion.pressPose(StoneKind.Play, 0.38f, 0f).x)
        val home = BarMotion.pressPose(StoneKind.Play, 0.5f, 0f)
        near(0f, home.x)
        near(0f, home.rz)
        near(0.94f, home.sy)
        near(0f, home.live)
        near(0f, BarMotion.pressPose(StoneKind.Play, 0.8f, 0f).x)
        near(1f, BarMotion.pressPose(StoneKind.Play, 0.8f, 0f).sy, 5e-3f)
    }

    @Test fun pauseHopsItsTwoBarsOneAfterTheOther() {
        val a = BarMotion.pressPose(StoneKind.Pause, 0.1f, 0f).parts!!
        near(0.11611f, a[0][0]); near(1.1f, a[0][1])
        near(0f, a[1][0]); near(1f, a[1][1])
        val b = BarMotion.pressPose(StoneKind.Pause, 0.2f, 0f).parts!!
        near(0.38f, b[0][0]); near(1f, b[0][1])
        near(0f, b[1][0]); near(1.12f, b[1][1])
        val c = BarMotion.pressPose(StoneKind.Pause, 0.32f, 0f).parts!!
        near(0f, c[0][0]); near(0.84f, c[0][1])
        near(0.38f, c[1][0]); near(1f, c[1][1])
        near(0.9f, BarMotion.pressPose(StoneKind.Pause, 0.32f, 0f).flash)
        val d = BarMotion.pressPose(StoneKind.Pause, 0.5f, 0f).parts!!
        near(0f, d[0][0]); near(0f, d[1][0])
        near(0.98755f, d[0][1]); near(1.01428f, d[1][1])
    }

    @Test fun skipAndBackRollAFullTurnInOppositeDirectionsAndSettle() {
        val nextMid = BarMotion.pressPose(StoneKind.Next, 0.29f, 0f)
        val prevMid = BarMotion.pressPose(StoneKind.Prev, 0.29f, 0f)
        near(-180f, nextMid.rz); near(180f, prevMid.rz)
        near(0.35f, nextMid.x); near(-0.35f, prevMid.x)
        near(0.55f, nextMid.y); near(0.55f, prevMid.y)
        near(-360f, BarMotion.pressPose(StoneKind.Next, 0.519f, 0f).rz, 1e-2f)
        near(360f, BarMotion.pressPose(StoneKind.Prev, 0.519f, 0f).rz, 1e-2f)
        val nextDone = BarMotion.pressPose(StoneKind.Next, 0.52f, 0f)
        near(0f, nextDone.rz); near(0f, nextDone.x); near(0.86f, nextDone.sy); near(0.9f, nextDone.flash)
        near(0.7699f, BarMotion.pressPose(StoneKind.Next, 0.8f, 0f).rz)
        near(-0.7699f, BarMotion.pressPose(StoneKind.Prev, 0.8f, 0f).rz)
        near(-0.3f, BarMotion.pressPose(StoneKind.Next, 0.06f, 0f).phase)
        near(1.3f, BarMotion.pressPose(StoneKind.Prev, 0.06f, 0f).phase)
    }

    @Test fun thePlaySeatSwapsToPauseAtPointTwoSixAndPauseBackToPlayAtPointFourSix() {
        val go = StoneTouch(pressAt = 10f, from = StoneKind.Play, to = StoneKind.Pause)
        assertEquals(StoneKind.Play, frame(BarSeat.Play, go, 10.25f).kind)
        assertEquals(StoneKind.Pause, frame(BarSeat.Play, go, 10.27f).kind)
        val stop = StoneTouch(pressAt = 10f, from = StoneKind.Pause, to = StoneKind.Play)
        val before = frame(BarSeat.Play, stop, 10.45f, playing = true)
        assertEquals(StoneKind.Pause, before.kind)
        assertNotNull(before.pose.parts)
        near(1.0356f, before.pose.parts!![0][1]); near(0.86123f, before.pose.parts!![1][1])
        near(0.97147f, before.pose.flash)
        near(0.896f, before.pose.gold)
        val after = frame(BarSeat.Play, stop, 10.47f, playing = true)
        assertEquals(StoneKind.Play, after.kind)
        assertNull(after.pose.parts)
        near(0.9233f, after.pose.sy)
        near(2.40091f, after.pose.rz, 2e-3f)
        near(0.85485f, after.pose.gold)
        near(0.5f, frame(BarSeat.Play, stop, 10.6f, playing = true).pose.gold)
    }

    @Test fun theSeatsDrawTheirOwnGlyphsAndPlayShowsTheOppositeOfTheState() {
        assertEquals(StoneKind.Prev, BarMotion.kindOf(BarSeat.Prev, true))
        assertEquals(StoneKind.Next, BarMotion.kindOf(BarSeat.Next, false))
        assertEquals(StoneKind.Pause, BarMotion.kindOf(BarSeat.Play, true))
        assertEquals(StoneKind.Play, BarMotion.kindOf(BarSeat.Play, false))
        assertEquals(StoneKind.Tv, BarMotion.kindOf(BarSeat.Tv, false))
        assertEquals(StoneKind.Tower, BarMotion.kindOf(BarSeat.Tower, true))
        assertEquals(StoneKind.Faders, BarMotion.kindOf(BarSeat.Faders, true))
    }

    @Test fun aHoverFeedsThePoseAndTheGoldComesInAndGoesOut() {
        val hover = StoneTouch(hov = true, hovAt = 10f, from = StoneKind.Prev, to = StoneKind.Prev)
        val early = frame(BarSeat.Prev, hover, 10.1f).pose
        near(0.20356f, early.y); near(1.07333f, early.sy); near(0.5f, early.gold)
        near(1f, frame(BarSeat.Prev, hover, 10.5f).pose.gold)
        near(-1.20046f, frame(BarSeat.Prev, hover, 10.5f).pose.rz)
        val out = StoneTouch(outAt = 10f, from = StoneKind.Next, to = StoneKind.Next)
        val down = frame(BarSeat.Next, out, 10.1f).pose
        near(0.12685f, down.y); near(1.01704f, down.s); near(0.648f, down.gold)
        val gone = frame(BarSeat.Next, out, 10.5f).pose
        near(0f, gone.y); near(0f, gone.gold)
        val held = StoneTouch(held = true, from = StoneKind.Next, to = StoneKind.Next)
        near(1f, frame(BarSeat.Next, held, 30f).pose.gold)
    }

    @Test fun aStoneWithNoTouchAndNoLevelIsTheRestingPose() {
        for (seat in BarSeat.values()) {
            val f = frame(seat, touch(StoneKind.Prev), t = 42.5f, env = 0f)
            samePose(BarMotion.rest(), f.pose)
        }
    }

    @Test fun theIdleBreathFollowsTheLevel() {
        val f = frame(BarSeat.Prev, touch(StoneKind.Prev), t = 3f, env = 0.5f, beatAcc = 0.5f)
        near(0.994f, f.pose.sy)
        near(-0.18141f, f.pose.rz)
        near(0f, f.pose.y)
    }

    @Test fun theBeatLiftsAStoneShortlyAfterItsStaggerAndItHasRungOutASecondLater() {
        // beat at t = 20, level 1, a light beat (acc .5): the hop is 0.1 + 0.14 * 0.5 = 0.17 tall
        for (seat in listOf(BarSeat.Prev, BarSeat.Play, BarSeat.Next)) {
            val kind = BarMotion.kindOf(seat, false)
            val top = frame(seat, touch(kind), 20.12f + BarMotion.stagger(seat), env = 1f, beatAt = 20f, beatAcc = 0.5f)
            near(0.17f, top.pose.y, 1e-3f)
            val late = frame(seat, touch(kind), 21f + BarMotion.stagger(seat), env = 1f, beatAt = 20f, beatAcc = 0.5f)
            near(0f, late.pose.y)
            val none = frame(seat, touch(kind), 21f + BarMotion.stagger(seat), env = 1f)
            near(none.pose.sy, late.pose.sy, 2e-4f)
        }
        near(0.11215f, frame(BarSeat.Prev, touch(StoneKind.Prev), 20.05f, 1f, 20f, 0.5f).pose.y)
        near(0.01387f, frame(BarSeat.Play, touch(StoneKind.Play), 20.05f, 1f, 20f, 0.5f).pose.y)
        near(0f, frame(BarSeat.Next, touch(StoneKind.Next), 20.05f, 1f, 20f, 0.5f).pose.y)
    }

    @Test fun theOneIsTheBigBeatAndTwistsPrevOneWayAndNextTheOther() {
        val prev = frame(BarSeat.Prev, touch(StoneKind.Prev), 20.12f, 1f, 20f, 1f).pose
        val next = frame(BarSeat.Next, touch(StoneKind.Next), 20.21f, 1f, 20f, 1f).pose
        near(0.24f, prev.y, 1e-3f); near(0.24f, next.y, 1e-3f)
        near(-2.94956f, prev.rz, 2e-3f); near(1.42504f, next.rz, 2e-3f)
    }

    @Test fun aHoveredStoneDoesNotHopOnTheBeat() {
        val hover = StoneTouch(hov = true, hovAt = 5f, from = StoneKind.Next, to = StoneKind.Next)
        val on = frame(BarSeat.Next, hover, 20.21f, 1f, 20f, 1f).pose
        val off = frame(BarSeat.Next, hover, 20.21f, 1f).pose
        near(off.y, on.y)
    }

    @Test fun theBeatReachesTheStonesLeftToRight() {
        val prev = BarMotion.stagger(BarSeat.Prev)
        val play = BarMotion.stagger(BarSeat.Play)
        val next = BarMotion.stagger(BarSeat.Next)
        assertTrue(prev < play && play < next)
        near(0f, prev); near(0.045f, play); near(0.09f, next)
        // 50 ms after the beat, the left stone is highest and the right one has not moved
        val y = BarSeat.values().take(3).map {
            frame(it, touch(BarMotion.kindOf(it, false)), 20.05f, 1f, 20f, 1f).pose.y
        }
        assertTrue(y[0] > y[1] && y[1] > y[2], "$y")
    }

    @Test fun theDoorKeysDoNotBreatheOrHop() {
        for (seat in listOf(BarSeat.Tv, BarSeat.Tower, BarSeat.Faders)) {
            val f = frame(seat, touch(BarMotion.kindOf(seat, false)), 20.1f, 1f, 20f, 1f)
            samePose(BarMotion.rest(), f.pose)
            assertEquals(BarMotion.kindOf(seat, false), f.kind)
        }
    }

    @Test fun swingStaysInsideMinusOneAndOneForEverySeat() {
        for (seat in BarSeat.values()) {
            var lo = 9f
            var hi = -9f
            var spread = 0f
            for (i in 0..2400) {
                val t = i * 0.05f
                val s = BarMotion.swing(seat, t)
                assertTrue(s >= -1.0001f && s <= 1.0001f, "$seat at $t gave $s")
                lo = minOf(lo, s); hi = maxOf(hi, s)
                spread = maxOf(spread, abs(BarMotion.swing(seat, t + BarMotion.period(seat)) - s))
            }
            assertTrue(lo < -0.9f && hi > 0.9f, "$seat swept $lo..$hi")
            assertTrue(spread > 0.05f, "$seat repeats exactly")
        }
    }

    @Test fun theSixPeriodsAreEachStonesOwnSlowClock() {
        val seats = listOf(BarSeat.Prev, BarSeat.Play, BarSeat.Next, BarSeat.Tv, BarSeat.Tower, BarSeat.Faders)
        assertEquals(listOf(8.3f, 7.1f, 9.4f, 10.3f, 8.9f, 11.2f), seats.map { BarMotion.period(it) })
        assertEquals(listOf(0f, 2.1f, 4.4f, 1.2f, 3.3f, 5.1f), seats.map { BarMotion.phaseOf(it) })
        // at t = 0 the swing is the mix at the seat's starting phase
        near(0.68106364f, BarMotion.swing(BarSeat.Play, 0f), 1e-4f)
    }

    @Test fun yawAndPitchFollowTheSwingAndHoldStillWhenReduced() {
        near(0.36f, BarMotion.yaw(BarSeat.Tower, 12.3f, reduced = true))
        near(-0.26f, BarMotion.pitch(BarSeat.Tower, 12.3f, reduced = true))
        near(0.36f * BarMotion.swing(BarSeat.Next, 5f), BarMotion.yaw(BarSeat.Next, 5f, reduced = false))
        near(-0.26f, BarMotion.pitch(BarSeat.Prev, 0f, reduced = false))
        near(-0.21f, BarMotion.pitch(BarSeat.Prev, 2.75f, reduced = false))
    }

    @Test fun reducedMotionReturnsTheRestingPoseWhateverTheFingerAndTheMusicDo() {
        val busy = StoneTouch(hov = true, hovAt = 10f, pressAt = 10f, from = StoneKind.Play, to = StoneKind.Pause)
        val f = BarMotion.pose(BarSeat.Play, true, busy, 10.1f, 1f, 10f, 1f, reduced = true)
        assertEquals(StoneKind.Pause, f.kind)
        samePose(BarMotion.rest(), f.pose)
        busy.held = true
        near(1f, BarMotion.pose(BarSeat.Play, false, busy, 10.1f, 1f, 10f, 1f, reduced = true).pose.gold)
        assertEquals(StoneKind.Play, BarMotion.pose(BarSeat.Play, false, busy, 10.1f, 1f, 10f, 1f, reduced = true).kind)
    }

    @Test fun aPressFlashFallsFromOneToNothingInThreeHundredFiftyMilliseconds() {
        near(1f, BarMotion.flash(5f, 5f))
        near(0.5f, BarMotion.flash(5.175f, 5f))
        near(0f, BarMotion.flash(5.35f, 5f))
        near(0f, BarMotion.flash(6f, 5f))
        near(0f, BarMotion.flash(5f, BarMotion.NEVER))
    }

    @Test fun theGlintIsOffThePlateForMostOfItsCycleAndInsideTheSlackWhenOn() {
        val width = 400f
        var on = 0
        val n = 5400
        for (i in 0 until n) {
            val x = BarMotion.glintX(i * 0.01f, width) ?: continue
            on++
            assertTrue(x >= -60f - 1e-3f && x <= width + 60f + 1e-3f, "glint at $x")
        }
        assertTrue(on > n * 0.15 && on < n * 0.22, "on for $on of $n samples")
        assertNull(BarMotion.glintX(1f, width))
        assertNull(BarMotion.glintX(4.5f, width))
        near(-56.23f, BarMotion.glintX(3.25f, width)!!, 0.01f)
        near(200f, BarMotion.glintX(3.7f, width)!!, 0.01f)
        near(width + 60f, BarMotion.glintX(4.1999f, width)!!, 0.5f)
    }

    @Test fun theGlintLightsAPointByItsDistanceFromTheStrip() {
        near(0f, BarMotion.glintAt(120f, null, 30f))
        near(1f, BarMotion.glintAt(200f, 200f, 30f))
        near(exp(-1f), BarMotion.glintAt(230f, 200f, 30f))
        near(BarMotion.glintAt(170f, 200f, 30f), BarMotion.glintAt(230f, 200f, 30f))
        near(0f, BarMotion.glintAt(500f, 200f, 30f), 1e-6f)
    }
}
