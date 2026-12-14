package dev.phosphor.mobil3.ui

import java.io.File
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TowerSpinTest {

    @Test fun theGiveFollowsTheFingerAtFirstAndNeverPassesItsLimit() {
        assertEquals(0.1f, TowerSpring.give(0.1f), 0.001f)
        var last = -Float.MAX_VALUE
        for (i in -400..400) {
            val g = TowerSpring.give(i / 20f)
            assertTrue(g >= last)
            assertTrue(abs(g) <= TowerSpring.LIMIT)
            last = g
        }
        for (p in listOf(-5f, -1f, 0f, 0.4f, 3f)) assertEquals(p, TowerSpring.ungive(TowerSpring.give(p)), 0.01f)
        // Its own sway and the most a finger adds keep the face toward the eye (0.36 rad a unit).
        assertTrue(0.36f * (0.6f + TowerSpring.LIMIT) < 1.2f)
    }

    @Test fun letGoItSwingsPastHomeAndBackAndThenStandsStill() {
        val x0 = 2f
        var low = 0f
        var t = 0f
        while (t < 1f) {
            low = minOf(low, TowerSpring.x(x0, 0f, t, calm = false))
            t += 0.005f
        }
        // Past home by about 0.4 of the pull, and no further out than where it was let go.
        assertEquals(-0.4f * x0, low, 0.03f)
        t = 0f
        while (t < 6f) {
            assertTrue(abs(TowerSpring.x(x0, 0f, t, calm = false)) <= x0 + 1e-4f)
            t += 0.01f
        }
        assertEquals(0f, TowerSpring.x(x0, 0f, 4f, calm = false))
        // A flick carries on the way it was going before the spring turns it.
        assertTrue(TowerSpring.x(0f, 5f, 0.05f, calm = false) > 0f)
    }

    @Test fun withMotionReducedItComesHomeWithoutASwingInsideOneWake() {
        var last = 2f
        var t = 0f
        while (t <= FrameStep.WAKE_S) {
            val x = TowerSpring.x(2f, 9f, t, calm = true)
            assertTrue(x >= 0f && x <= last + 1e-6f, "t=$t x=$x")
            last = x
            t += 0.01f
        }
        assertEquals(0f, TowerSpring.x(2f, 9f, FrameStep.WAKE_S, calm = true))
    }

    @Test fun aDragTurnsItAndAReleaseHandsItToTheSpring() {
        val spin = TowerSpin()
        spin.drag(60f)
        assertEquals(0f, spin.offset(0f), "a drag with no finger down moves nothing")
        spin.grab(10f)
        spin.drag(TowerSpring.DP_PER_UNIT)
        val held = TowerSpring.give(1f)
        assertEquals(held, spin.offset(10f), 1e-5f)
        assertEquals(held, spin.offset(99f), 1e-5f, "held, it waits for the finger")
        spin.release(11f, 0f, reduced = false)
        assertEquals(held, spin.offset(11f), 1e-5f)
        assertTrue(spin.offset(11.4f) < 0f, "past home on the way back")
        assertEquals(0f, spin.offset(16f))
        spin.release(20f, 500f, reduced = false)
        assertEquals(0f, spin.offset(20.2f), "a second release without a finger changes nothing")
    }

    @Test fun aFingerCatchesItMidSwingWhereItIs() {
        val spin = TowerSpin()
        spin.grab(0f)
        spin.drag(-90f)
        spin.release(1f, -300f, reduced = false)
        val there = spin.offset(1.3f)
        spin.grab(1.3f)
        assertEquals(there, spin.offset(1.3f), 1e-4f)
        // And it turns on from there, not from where the last pull began.
        spin.drag(30f)
        assertEquals(TowerSpring.give(TowerSpring.ungive(there) + 0.5f), spin.offset(2f), 1e-3f)
    }

    @Test fun sourceOnlyTheRoomTurnsItsTowerFromItsOwnBox() {
        val room = File("src/main/kotlin/dev/phosphor/mobil3/ui/SourceRoom.kt").readText()
        assertTrue("BarMotion.swing(BarSeat.Tower, s.t)) + spin.offset(s.t)," in room)
        val box = room.substringAfter("val towerBox = plan.towerBox").substringBefore("for (row in 0..2)")
        assertTrue(".offset(towerBox.x.dp, towerBox.y.dp)" in box)
        assertTrue(".size(towerBox.w.dp, towerBox.h.dp)" in box)
        // Sideways only: the room's scroll and its pull to close keep the vertical.
        assertTrue("detectHorizontalDragGestures(" in box)
        assertFalse("detectDragGestures(" in box)
        assertTrue("spin.release(frame.now(), tracker.calculateVelocity().x / density, reduced)" in box)
        assertTrue("spin.release(frame.now(), 0f, reduced)" in box)
        // With motion reduced the clock sleeps; each move wakes it, so the turn is drawn.
        assertEquals(4, Regex(Regex.escape("frame.nudge()")).findAll(box).count())
        val layout = File("src/main/kotlin/dev/phosphor/mobil3/ui/SourceLayout.kt").readText()
        assertTrue("return SourcePlan(wide, width, height, cells, towerSpot(wide), towerBox)" in layout)
    }

    @Test fun theTowerBoxIsClearOfEveryCellInBothForms() {
        for (wide in listOf(false, true)) for (files in listOf(false, true)) {
            val plan = SourceLayout.plan(if (wide) 560f else 380f, wide, files)
            for (cell in plan.cells) assertFalse(cell.touch.overlaps(plan.towerBox), "$wide $files ${cell.key} ${cell.index}")
            assertTrue(plan.towerBox.w > 100f && plan.towerBox.h > 100f)
        }
    }
}
