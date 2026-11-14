package dev.phosphor.mobil3.ui

import androidx.compose.ui.geometry.Offset
import dev.phosphor.mobil3.ZoomRange
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The zoom range, the dial's scale math and the log settings rule. No Compose is executed. */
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

    @Test fun thePointerReadsTheZoomAndTheWholeRangeSpansTheSweep() {
        for (g in listOf(0.1f, 0.37f, 1f, 4.388f, 25f)) near(0f, ZoomDialMath.angle(g, g))
        near(ZoomDialMath.SWEEP_DEG, ZoomDialMath.angle(ZoomRange.MAX, ZoomRange.MIN))
        // Equal ratios take equal travel anywhere on the tape.
        near(ZoomDialMath.angle(2f, 1f), ZoomDialMath.angle(20f, 10f))
        near(ZoomDialMath.angle(2f, 1f), ZoomDialMath.angle(0.2f, 0.1f))
    }

    @Test fun zoomingInRollsTheScaleUpAndLargerValuesWaitBelowThePointer() {
        assertTrue(ZoomDialMath.angle(2f, 1f) > 0f)
        assertTrue(ZoomDialMath.angle(0.5f, 1f) < 0f)
        assertTrue(ZoomDialMath.angle(2f, 1.5f) < ZoomDialMath.angle(2f, 1f))
        val below = ZoomDialMath.point(360f, 390f, 150f, 260f, ZoomDialMath.angle(2f, 1f), 1f)
        assertTrue(below.y > 390f && below.x < 360f)
    }

    @Test fun atHomeTheTapeShowsOneFifthToFiveAndTheStopsArriveAtTheEnds() {
        val visible = ZoomDialMath.marks
            .filter { abs(ZoomDialMath.angle(it.value, 1f)) <= ZoomDialMath.VISIBLE_DEG }
            .map { it.value }
        assertEquals(0.2f, visible.first())
        assertEquals(5f, visible.last())
        near(0f, ZoomDialMath.angle(25f, ZoomRange.MAX))
        near(0f, ZoomDialMath.angle(0.1f, ZoomRange.MIN))
        // At either stop nothing is drawn past it.
        assertTrue(ZoomDialMath.marks.none { ZoomDialMath.angle(it.value, ZoomRange.MAX) > 0.001f })
        assertTrue(ZoomDialMath.marks.none { ZoomDialMath.angle(it.value, ZoomRange.MIN) < -0.001f })
    }

    @Test fun marksAreTheApprovedTape() {
        val marks = ZoomDialMath.marks
        assertEquals(24, marks.size)
        assertEquals(marks.map { it.value }.sorted(), marks.map { it.value })
        assertEquals(listOf("0.1", "0.2", "0.5", "1", "2", "5", "10", "20", "25"), marks.mapNotNull { it.label })
        assertEquals(listOf(0.1f, 25f), marks.filter { it.kind == ZoomDialMath.Tick.Stop }.map { it.value })
        assertEquals(listOf(1f), marks.filter { it.home }.map { it.value })
        assertTrue(marks.all { it.value in ZoomRange.MIN..ZoomRange.MAX })
        assertTrue(marks.all { (it.kind == ZoomDialMath.Tick.Minor) == (it.label == null) })
    }

    @Test fun ovalIsTallInPortraitAndNearAHalfCircleInLandscape() {
        // dp frames of the S25: 360 x 780 upright, 780 x 360 on its side.
        near(150f, ZoomDialMath.semiMajor(150f, 360f))
        near(260f, ZoomDialMath.semiMinor(260f, 780f))
        near(165.6f, ZoomDialMath.semiMinor(260f, 360f))
        near(134.4f, ZoomDialMath.semiMajor(150f, 320f))
    }

    @Test fun ticksKeepOneLengthAllTheWayRoundTheOval() {
        val a = 150f
        val b = 260f
        for (deg in listOf(-88f, -60f, -15f, 0f, 33f, 88f)) {
            for (length in listOf(7f, 14f, 24f)) {
                val rim = ZoomDialMath.point(0f, 0f, a, b, deg, 1f)
                val end = ZoomDialMath.point(0f, 0f, a, b, deg, ZoomDialMath.inset(a, b, deg, length))
                near(length, (rim - end).getDistance())
            }
        }
    }

    @Test fun labelsClearTheFiguresAndFadeAtTheEnds() {
        assertEquals(0f, ZoomDialMath.labelAlpha(0f))
        assertEquals(0f, ZoomDialMath.labelAlpha(12f))
        assertEquals(0f, ZoomDialMath.labelAlpha(-12f))
        assertEquals(1f, ZoomDialMath.labelAlpha(20f))
        assertEquals(1f, ZoomDialMath.labelAlpha(-66f))
        near(0.5f, ZoomDialMath.labelAlpha(77f))
        assertEquals(0f, ZoomDialMath.labelAlpha(88f))
        assertEquals(0f, ZoomDialMath.labelAlpha(120f))
    }

    @Test fun spokesRideWithTheScaleAndStartJustAboveTheTop() {
        for (g in listOf(0.1f, 0.5f, 1f, 3.3f, 25f)) {
            val first = ZoomDialMath.firstSpoke(g)
            assertTrue(first <= -90f && first > -90f - ZoomDialMath.SPOKE_STEP_DEG, "gain $g → $first")
        }
        near(-90f, ZoomDialMath.firstSpoke(1f))
    }

    @Test fun figuresReadTwoDecimalsUnderTenAndOneAbove() {
        assertEquals("2.26", ZoomDialMath.figures(2.256f))
        assertEquals("0.10", ZoomDialMath.figures(0.1f))
        assertEquals("12.3", ZoomDialMath.figures(12.34f))
        assertEquals("25.0", ZoomDialMath.figures(25f))
        assertEquals("MAX", ZoomDialMath.caption(25f))
        assertEquals("MIN", ZoomDialMath.caption(0.1f))
        assertEquals("ZOOM", ZoomDialMath.caption(1f))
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

    @Test fun oneDialServesTheDragAndThePinchAndLeavesOnlyAfterTheFingersLift() {
        val gestures = phase8Source("ui/Gestures.kt")
        val owner = gestures.substringAfter("fun Modifier.stageGestures(").substringBefore("private fun zoomTick")
        assertEquals(2, Regex("ribbon\\.showZoom\\(gain\\)").findAll(owner).count())
        assertFalse("\"× %.2f\"" in owner)
        assertTrue("ribbon.releaseZoom()" in owner.substringAfter("} finally {"))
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
        assertTrue("delay(ZoomDialMath.HIDE_AFTER_MS)" in dial)
        assertEquals(600L, ZoomDialMath.HIDE_AFTER_MS)
        // No colour of its own: every stroke comes from the room's palette.
        assertFalse(Regex("Color\\(0x|Color\\.(Black|White|Red)").containsMatchIn(dial))
        assertEquals(1, Regex("ZoomDial\\(ribbon, p\\)").findAll(phase8Source("ui/PhosphorScreen.kt")).count())
    }

    @Test fun pointIsOnTheOval() {
        val at: Offset = ZoomDialMath.point(360f, 390f, 150f, 260f, 0f, 1f)
        near(210f, at.x)
        near(390f, at.y)
        val top = ZoomDialMath.point(360f, 390f, 150f, 260f, -90f, 1f)
        near(360f, top.x)
        near(130f, top.y)
    }
}
