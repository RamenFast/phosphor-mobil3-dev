package dev.phosphor.mobil3.ui

import androidx.compose.ui.graphics.Color
import dev.phosphor.mobil3.ZoomRange
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The zoom range, the dial's tape, wire and music math, and the log settings rule. No Compose is executed. */
class ZoomDialMathTest {
    private fun near(expected: Float, actual: Float, eps: Float = 0.01f) =
        assertTrue(abs(expected - actual) <= eps, "expected $expected, got $actual")

    @Test fun rangeIsOneTenthToTwentyFiveAndClampsBothEnds() {
        assertEquals(0.1f, ZoomRange.MIN)
        assertEquals(25f, ZoomRange.MAX)
        assertEquals(25f, ZoomRange.clamp(99f))
        assertEquals(0.1f, ZoomRange.clamp(0.01f))
        assertEquals(7.5f, ZoomRange.clamp(7.5f))
        assertEquals(25f, ZoomRange.clamp(25f))
    }

    @Test fun everyOtherHomeOfTheRangeReadsTheSamePair() {
        val owner = phase8Source("ui/Gestures.kt").substringAfter("fun Modifier.stageGestures(")
        assertEquals(2, Regex("ZoomRange\\.clamp\\(").findAll(owner.substringBefore("private fun zoomTick")).count())
        assertFalse("coerceIn(0.1f, 7f)" in owner)
        assertTrue("gainValue = ZoomRange.clamp(g)" in phase8Source("MainActivity.kt"))
        assertTrue("\"gain\" to floatRange(ZoomRange.MIN, ZoomRange.MAX)" in phase8Source("settings/SettingsArchive.kt"))
        assertTrue("state.gain, ZoomRange.MIN, ZoomRange.MAX" in phase8Source("ui/Sheets.kt"))
    }

    @Test fun thePointerReadsTheZoomAndEqualRatiosTakeEqualTravel() {
        for (g in listOf(0.1f, 0.37f, 1f, 4.388f, 25f)) near(0f, ZoomDialMath.offset(g, g))
        near(ZoomDialMath.offset(2f, 1f), ZoomDialMath.offset(20f, 10f))
        near(ZoomDialMath.offset(2f, 1f), ZoomDialMath.offset(0.2f, 0.1f))
        // A doubling is 44 dp of tape.
        near(44.36f, ZoomDialMath.offset(2f, 1f))
    }

    @Test fun zoomingInRollsTheTapeUpAndLargerValuesWaitBelowThePointer() {
        assertTrue(ZoomDialMath.offset(2f, 1f) > 0f)
        assertTrue(ZoomDialMath.offset(0.5f, 1f) < 0f)
        assertTrue(ZoomDialMath.offset(2f, 1.5f) < ZoomDialMath.offset(2f, 1f))
    }

    @Test fun atHomeTheTapeShowsOneTenthToTenAndNothingIsDrawnPastAStop() {
        val span = ZoomDialMath.halfSpan(780f)
        val visible = ZoomDialMath.marks
            .filter { abs(ZoomDialMath.offset(it.value, 1f)) <= span }
            .map { it.value }
        assertEquals(0.1f, visible.first())
        assertEquals(10f, visible.last())
        near(0f, ZoomDialMath.offset(25f, ZoomRange.MAX))
        near(0f, ZoomDialMath.offset(0.1f, ZoomRange.MIN))
        assertTrue(ZoomDialMath.marks.none { ZoomDialMath.offset(it.value, ZoomRange.MAX) > 0.001f })
        assertTrue(ZoomDialMath.marks.none { ZoomDialMath.offset(it.value, ZoomRange.MIN) < -0.001f })
    }

    @Test fun marksAreTheTapeBenChoseOnTheMockup() {
        val marks = ZoomDialMath.marks
        assertEquals(35, marks.size)
        assertEquals(marks.map { it.value }.sorted(), marks.map { it.value })
        assertEquals(marks.size, marks.map { it.value }.distinct().size)
        assertEquals(listOf("0.1", "0.5", "1", "2", "5", "10", "25"), marks.mapNotNull { it.label })
        assertEquals(listOf(1f), marks.filter { it.home }.map { it.value })
        assertEquals(ZoomRange.MIN, marks.first().value)
        assertEquals(ZoomRange.MAX, marks.last().value)
        assertEquals(14f, ZoomDialMath.tickLength(marks.first { it.home }))
        assertEquals(12f, ZoomDialMath.tickLength(marks.first { it.value == 5f }))
        assertEquals(7f, ZoomDialMath.tickLength(marks.first { it.value == 3f }))
        // No two neighbours closer than 6 dp: the densest decade still reads as ticks.
        val gaps = marks.zipWithNext { lo, hi -> ZoomDialMath.offset(hi.value, lo.value) }
        assertTrue(gaps.min() > 6f, "closest pair ${gaps.min()} dp")
    }

    @Test fun theSameWireUprightAndOnItsSide() {
        // dp frames of the S25: 384 x 832 upright, 832 x 384 on its side.
        near(150f, ZoomDialMath.halfSpan(832f))
        near(150f, ZoomDialMath.halfSpan(384f))
        near(134.4f, ZoomDialMath.halfSpan(320f))
    }

    @Test fun theTapeFadesTowardBothEnds() {
        assertEquals(1f, ZoomDialMath.fall(0f, 150f))
        near(0.5f, ZoomDialMath.fall(75f, 150f))
        near(0.5f, ZoomDialMath.fall(-75f, 150f))
        assertEquals(0f, ZoomDialMath.fall(150f, 150f))
        assertEquals(0f, ZoomDialMath.fall(400f, 150f))
        assertEquals(0f, ZoomDialMath.fall(10f, 0f))
    }

    @Test fun theWireLeansWithTheLevelAndStandsStillAtThePointer() {
        for (t in listOf(0f, 0.37f, 1.9f, 44.4f)) {
            for (level in listOf(0f, 0.22f, 1f)) {
                near(1f, ZoomDialMath.lean(0f, t, level, 150f), 0.0001f)
                for (off in listOf(-150f, -90f, -12f, 5f, 60f, 149f)) {
                    val lean = ZoomDialMath.lean(off, t, level, 150f)
                    assertTrue(lean >= 1f - 0.0001f && lean <= 1f + ZoomDialMath.SWAY_DP + 0.0001f, "lean $lean")
                    assertTrue(abs(ZoomDialMath.wave(off / 60f, t)) <= 1.0001f)
                }
            }
        }
        // Silence is a straight wire; a louder moment can only lean it further.
        for (off in listOf(-90f, 30f, 77f)) {
            near(1f, ZoomDialMath.lean(off, 2f, 0f, 150f), 0.0001f)
            assertTrue(ZoomDialMath.lean(off, 2f, 1f, 150f) >= ZoomDialMath.lean(off, 2f, 0.22f, 150f))
        }
    }

    @Test fun theBeatRunsOutAlongTheTicksAndDies() {
        near(1f, ZoomDialMath.pulse(0f, 0f, 1f))
        near(1f, ZoomDialMath.pulse(42f, 0.1f, 1f))
        near(1f, ZoomDialMath.pulse(-42f, 0.1f, 1f))
        assertTrue(ZoomDialMath.pulse(120f, 0.1f, 1f) < 0.001f)
        assertEquals(0f, ZoomDialMath.pulse(42f, 0.1f, 0f))
        // A tick is never brighter than full, and never lit where the tape has faded out.
        assertEquals(1f, ZoomDialMath.tickAlpha(true, 1f, 1f, 1f))
        assertEquals(0f, ZoomDialMath.tickAlpha(true, 0f, 1f, 1f))
        assertTrue(ZoomDialMath.tickAlpha(true, 0.8f, 0.5f, 0f) > ZoomDialMath.tickAlpha(false, 0.8f, 0.5f, 0f))
        assertTrue(ZoomDialMath.tickAlpha(false, 0.8f, 0.5f, 0.7f) > ZoomDialMath.tickAlpha(false, 0.8f, 0.5f, 0f))
    }

    @Test fun tapeFiguresClearTheBigFiguresRow() {
        assertFalse(ZoomDialMath.labelShows(0f))
        assertFalse(ZoomDialMath.labelShows(18f))
        assertFalse(ZoomDialMath.labelShows(-18f))
        assertTrue(ZoomDialMath.labelShows(18.5f))
        assertTrue(ZoomDialMath.labelShows(-44f))
    }

    @Test fun figuresReadTwoDecimalsUnderTenAndOneAbove() {
        assertEquals("2.26×", ZoomDialMath.figures(2.256f))
        assertEquals("0.10×", ZoomDialMath.figures(0.1f))
        assertEquals("12.3×", ZoomDialMath.figures(12.34f))
        assertEquals("25.0×", ZoomDialMath.figures(25f))
        assertEquals(22f, ZoomDialMath.FIGURE_DP)
    }

    @Test fun everyStrokeIsTheBeamAtSomeHeat() {
        val beam = Color(0.2f, 0.8f, 0.4f, 1f)
        assertEquals(beam, ZoomDialMath.hot(beam, 0f))
        val hot = ZoomDialMath.hot(beam, 0.5f)
        near(0.6f, hot.red)
        near(0.9f, hot.green)
        near(0.7f, hot.blue)
        near(1f, ZoomDialMath.hot(beam, 1f).red)
    }

    /** Feeds [seconds] of frames at 120 a second; [read] gives the level for each frame's time. */
    private fun play(signal: DialSignal, seconds: Float, from: Float = 0f, read: (Float) -> Float): Int {
        var beats = 0
        val dt = 1f / 120f
        var t = from
        while (t < from + seconds) {
            val before = signal.age
            signal.step(read(t), dt)
            if (signal.age < before) beats++
            t += dt
        }
        return beats
    }

    @Test fun silenceIsARestingWireWithNoBeat() {
        val signal = DialSignal()
        assertEquals(0, play(signal, 3f) { 0f })
        assertEquals(DialSignal.REST, signal.level)
        assertTrue(signal.env < 0.001f)
        near(3f, signal.time, 0.02f)
        // A broken read is silence, not a crash or a stuck wire.
        signal.step(Float.NaN, 1f / 120f)
        assertEquals(DialSignal.REST, signal.level)
    }

    @Test fun aKickEveryHalfSecondIsABeatEveryHalfSecond() {
        // 60 ms of kick over a quiet bed, and every other frame arrives empty, as it does
        // when the screen runs faster than the audio buffers land.
        var frame = 0
        val kick = { t: Float ->
            frame++
            if (frame % 2 == 0) 0f else if (t % 0.5f < 0.06f) 0.30f else 0.05f
        }
        val signal = DialSignal()
        assertEquals(8, play(signal, 4f, read = kick))
        // The same pattern eight times quieter still moves the wire the whole way.
        val quiet = DialSignal()
        frame = 0
        var top = 0f
        var bottom = 1f
        play(quiet, 4f) { t -> kick(t) / 8f }
        play(quiet, 1f, from = 4f) { t ->
            top = max(top, quiet.level)
            bottom = min(bottom, quiet.level)
            kick(t) / 8f
        }
        assertTrue(top > 0.95f, "top $top")
        assertTrue(bottom < 0.5f, "bottom $bottom")
    }

    @Test fun aSteadyToneLeansTheWireButIsOneBeat() {
        val signal = DialSignal()
        assertEquals(1, play(signal, 4f) { 0.2f })
        near(1f, signal.level, 0.001f)
        // The music stops: the wire comes back to rest inside a second.
        play(signal, 1f, from = 4f) { 0f }
        near(DialSignal.REST, signal.level, 0.01f)
    }

    @Test fun theDialReadsTheMusicOnlyWhileItIsUpAndThroughOneDoor() {
        val dial = phase8Source("ui/ZoomDial.kt")
        val gate = dial.indexOf("if (!composed) return")
        assertTrue(gate > 0 && dial.indexOf("withFrameNanos {") > gate)
        assertTrue("if (reduced) return@LaunchedEffect" in dial)
        assertFalse("PhosphorNative" in dial)
        assertTrue("override fun dialLevel(): Float = PhosphorNative.levelSinceLastRead()" in phase8Source("MainActivity.kt"))
        assertEquals(1, Regex("levelSinceLastRead\\(\\)").findAll(phase8Source("MainActivity.kt")).count())
    }

    @Test fun theSettingsRuleSpendsEqualTravelOnEqualRatios() {
        val unit = SliderGeometry(1f, 0f)
        near(0f, unit.logFraction(0.1f, 0.1f, 25f))
        near(1f, unit.logFraction(25f, 0.1f, 25f))
        near(1f, unit.logFraction(99f, 0.1f, 25f))
        // 1x sits well inside the track instead of in its first 4 %.
        near(0.417f, unit.logFraction(1f, 0.1f, 25f), 0.001f)
        near(
            unit.logFraction(2f, 0.1f, 25f) - unit.logFraction(1f, 0.1f, 25f),
            unit.logFraction(20f, 0.1f, 25f) - unit.logFraction(10f, 0.1f, 25f),
            0.0001f,
        )
        for (g in listOf(0.1f, 0.73f, 1f, 4.388f, 25f)) {
            near(g, unit.logValueAt(unit.logFraction(g, 0.1f, 25f), 0.1f, 25f), g * 0.0005f)
        }
        assertEquals(0.1f, unit.logValueAt(0f, 0.1f, 25f))
        assertEquals(25f, unit.logValueAt(1f, 0.1f, 25f))
    }

    @Test fun aRestingThumbHoldsTheDialAndATapBringsItUpBesideTheBar() {
        val ribbon = RibbonState()
        ribbon.visible = true
        ribbon.holdZoom(2.25f)
        assertEquals(2.25f, ribbon.zoom)
        assertTrue(ribbon.zoomVisible && ribbon.zoomHeld)
        assertTrue(ribbon.visible, "a resting thumb does not wipe the lock note")
        ribbon.releaseZoom()
        assertTrue(ribbon.zoomVisible)
        assertFalse(ribbon.zoomHeld)

        // Up for a finger, up beside the bar, down with neither.
        assertTrue(ZoomDialMath.up(zoomVisible = true, rides = false))
        assertTrue(ZoomDialMath.up(zoomVisible = false, rides = true))
        assertFalse(ZoomDialMath.up(zoomVisible = false, rides = false))
        // It rides the bar a tap called up, not a bar that never leaves, not over a room or sheet.
        assertTrue(ZoomDialMath.rides(barShown = true, barAlways = false, covered = false))
        assertFalse(ZoomDialMath.rides(barShown = false, barAlways = false, covered = false))
        assertFalse(ZoomDialMath.rides(barShown = true, barAlways = true, covered = false))
        assertFalse(ZoomDialMath.rides(barShown = true, barAlways = false, covered = true))
        // The figure is the measured zoom unless a finger is setting it.
        assertTrue(ZoomDialMath.follows(held = false, autoGain = false))
        assertTrue(ZoomDialMath.follows(held = false, autoGain = true))
        assertTrue(ZoomDialMath.follows(held = true, autoGain = true))
        assertFalse(ZoomDialMath.follows(held = true, autoGain = false))

        val screen = phase8Source("ui/PhosphorScreen.kt")
        assertTrue("if (ZoomDialMath.follows(ribbon.zoomHeld, state.autoGain)) ribbon.zoom = state.gain" in screen)
        val call = screen.substringAfter("ZoomDial(\n").substringBefore("// Layer 2: sheets.")
        assertTrue("rides = ZoomDialMath.rides(" in call)
        assertTrue("consoleShown, state.controlsAlwaysVisible," in call)
        assertTrue("sheet != Sheet.NONE || keyRoom != KeyRoom.NONE," in call)
        val dial = phase8Source("ui/ZoomDial.kt")
        assertTrue("val up = ZoomDialMath.up(ribbon.zoomVisible, rides)" in dial)
        assertTrue("targetValue = if (up) 1f else 0f" in dial)
        // Ben, 2026-12-05: the dial "fade[s] slower" than the bar. It now moves at the
        // console's own two speeds, read from the same two numbers.
        assertTrue("if (up) motionSpec(reduced, Motion.summon) else motionSpec(reduced, Motion.settle)" in dial)
        assertFalse("tween(" in dial)
        assertTrue("enter = fadeIn(motionSpec(reduced, Motion.summon))" in screen)
        assertTrue("exit = fadeOut(motionSpec(reduced, Motion.settle))" in screen)
    }

    @Test fun aTapHandsTheDialToTheBarWithNoPauseOfItsOwn() {
        // A short tap never raised the dial: nothing to hide, nothing scheduled.
        val quick = RibbonState()
        quick.dropZoom()
        assertFalse(quick.zoomVisible || quick.zoomHeld)
        assertEquals(0L, quick.zoomTouchMs)
        // A slow tap raised it. Lifted, it waits only for the bar's answer.
        val slow = RibbonState()
        slow.holdZoom(1.5f)
        slow.dropZoom()
        assertTrue(slow.zoomVisible)
        assertFalse(slow.zoomHeld)
        assertEquals(0L, slow.zoomPauseMs)
        assertTrue(slow.zoomTouchMs > 0L)
        // With double-tap armed the bar answers late, and the dial waits exactly that long.
        val armed = RibbonState()
        armed.tapAnswerMs = 300L
        armed.holdZoom(1.5f)
        armed.dropZoom()
        assertEquals(300L, armed.zoomPauseMs)
        // A zoom that lifts keeps its full pause, and takes it back after a tap.
        armed.showZoom(2f)
        armed.releaseZoom()
        assertEquals(ZoomDialMath.HIDE_AFTER_MS, armed.zoomPauseMs)
        // A tap during that pause cuts it to the bar's answer.
        armed.dropZoom()
        assertEquals(300L, armed.zoomPauseMs)
        assertTrue(armed.zoomVisible)

        val screen = phase8Source("ui/PhosphorScreen.kt")
        assertTrue("if (state.doubleTapPlayback) LocalViewConfiguration.current.doubleTapTimeoutMillis else 0L" in screen)
        assertTrue("SideEffect { ribbon.tapAnswerMs = tapAnswerMs }" in screen)
        assertTrue("delay(ribbon.zoomPauseMs)" in phase8Source("ui/ZoomDial.kt"))
    }

    @Test fun oneDialServesTheDragAndThePinchAndLeavesOnlyAfterTheFingersLift() {
        val gestures = phase8Source("ui/Gestures.kt")
        val owner = gestures.substringAfter("fun Modifier.stageGestures(").substringBefore("private fun zoomTick")
        assertEquals(2, Regex("ribbon\\.showZoom\\(gain\\)").findAll(owner).count())
        assertFalse("\"× %.2f\"" in owner)
        assertTrue("else ribbon.releaseZoom()" in owner.substringAfter("} finally {"))
        val ribbon = RibbonState()
        ribbon.visible = true
        ribbon.showZoom(3.5f)
        assertEquals(3.5f, ribbon.zoom)
        assertTrue(ribbon.zoomVisible && ribbon.zoomHeld)
        assertFalse(ribbon.visible)
        ribbon.releaseZoom()
        assertTrue(ribbon.zoomVisible)
        assertFalse(ribbon.zoomHeld)
        val dial = phase8Source("ui/ZoomDial.kt")
        assertTrue("if (ribbon.zoomVisible && !ribbon.zoomHeld)" in dial)
        assertTrue("delay(ribbon.zoomPauseMs)" in dial)
        assertEquals(600L, ZoomDialMath.HIDE_AFTER_MS)
        assertEquals(600L, ribbon.zoomPauseMs)
        // No colour of its own: every stroke is the room's live beam colour, and there is no
        // ground plate left to hide the scope.
        assertFalse(Regex("Color\\(0x|Color\\.(Black|White|Red)").containsMatchIn(dial))
        assertFalse("p.surface" in dial || "p.ink" in dial)
        val screen = phase8Source("ui/PhosphorScreen.kt")
        assertEquals(1, Regex("ZoomDial\\(").findAll(screen).count())
        assertTrue("ribbon, p, actions::dialLevel," in screen.substringAfter("ZoomDial("))
    }
}
