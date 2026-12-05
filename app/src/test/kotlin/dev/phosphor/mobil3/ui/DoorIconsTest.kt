package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The twelve door icons as numbers: each stays in its square, each has one part that moves, and each can hold still. */
class DoorIconsTest {
    /** A pen that only measures: how far from the middle anything reached, and what the beam wrote. */
    private class Measure : IconPen {
        var reach = 0f
        var cream = 0
        var beamMarks = 0
        var brightestBeam = 0f
        val beam = StringBuilder()
        val tail = ArrayList<Float>()
        var rings = 0
        var litPanes = 0

        private fun see(x: Float, y: Float) {
            assertTrue(x.isFinite() && y.isFinite(), "a mark at $x, $y")
            reach = max(reach, max(abs(x), abs(y)))
        }

        private fun note(ink: IconInk, alpha: Float, what: String) {
            assertTrue(alpha in 0f..1f, "alpha $alpha")
            when (ink) {
                IconInk.CREAM -> cream++
                IconInk.BEAM -> {
                    beamMarks++
                    brightestBeam = max(brightestBeam, alpha)
                    beam.append(what).append(';')
                }
                IconInk.DARK -> Unit
            }
        }

        override fun line(x0: Float, y0: Float, x1: Float, y1: Float, ink: IconInk, alpha: Float, weight: Float) {
            see(x0, y0); see(x1, y1)
            if (ink == IconInk.BEAM) tail.add(alpha)
            note(ink, alpha, "l %.3f %.3f %.3f %.3f %.2f".format(x0, y0, x1, y1, alpha))
        }

        override fun arc(cx: Float, cy: Float, r: Float, from: Float, sweep: Float, ink: IconInk, alpha: Float, weight: Float) {
            assertTrue(r > 0f && sweep > 0f)
            if (sweep >= GlassMath.TAU) {
                see(cx - r, cy - r); see(cx + r, cy + r)
            } else {
                // An open arc is measured along itself, not by its whole circle.
                for (k in 0..48) {
                    val a = from + sweep * k / 48f
                    see(cx + kotlin.math.cos(a) * r, cy + kotlin.math.sin(a) * r)
                }
            }
            if (ink == IconInk.BEAM) rings++
            note(ink, alpha, "a %.3f %.3f %.3f %.2f".format(cx, cy, r, alpha))
        }

        override fun box(x: Float, y: Float, w: Float, h: Float, ink: IconInk, alpha: Float) {
            assertTrue(w > 0f && h > 0f)
            see(x, y); see(x + w, y + h)
            note(ink, alpha, "b %.3f %.3f %.3f %.3f".format(x, y, w, h))
        }

        override fun fill(x: Float, y: Float, w: Float, h: Float, ink: IconInk, alpha: Float) {
            assertTrue(w > 0f && h > 0f)
            see(x, y); see(x + w, y + h)
            if (ink == IconInk.BEAM) litPanes++
            note(ink, alpha, "f %.3f %.3f %.3f %.3f".format(x, y, w, h))
        }

        override fun dot(cx: Float, cy: Float, r: Float, ink: IconInk, alpha: Float) {
            assertTrue(r > 0f)
            see(cx - r, cy - r); see(cx + r, cy + r)
            note(ink, alpha, "d %.3f %.3f %.2f".format(cx, cy, alpha))
        }
    }

    private val scratch = FloatArray(2)

    private fun at(door: SettingsDoor, t: Float): Measure = Measure().also { DoorIcons.draw(door, t, it, scratch) }

    private fun times(): List<Float> = (0..1200).map { it * 0.037f }

    @Test fun everyIconStaysInsideItsSquare() {
        for (door in SettingsDoor.entries) {
            var widest = 0f
            for (t in times()) {
                val m = at(door, t)
                assertTrue(m.reach <= 1f, "${door.title} reaches ${m.reach} at t=$t")
                // Between taps CONTROLS is its play head alone, the smallest any icon gets.
                assertTrue(m.reach >= 0.34f, "${door.title} is drawn small (${m.reach}) at t=$t")
                widest = max(widest, m.reach)
            }
            // The narrowest is BACKUP: its tray is 0.82 wide either way in the mock.
            assertTrue(widest >= 0.8f, "${door.title} never fills its square ($widest)")
        }
    }

    @Test fun everyIconIsAHairlineAndOneMovingPart() {
        for (door in SettingsDoor.entries) {
            val poses = HashSet<String>()
            for (t in times()) {
                val m = at(door, t)
                assertTrue(m.cream > 0, "${door.title} has no hairline at t=$t")
                poses.add(m.beam.toString())
            }
            assertTrue(poses.size > 1, "${door.title}'s moving part never moves")
        }
    }

    @Test fun reducedMotionHoldsAPoseWithItsMovingPartInSight() {
        for (door in SettingsDoor.entries) {
            val t = DoorIcons.rest(door)
            assertTrue(t.isFinite() && t >= 0f)
            val a = at(door, t)
            val b = at(door, t)
            assertEquals(a.beam.toString(), b.beam.toString(), "${door.title} is not still")
            assertTrue(a.beamMarks > 0 && a.brightestBeam >= 0.3f, "${door.title} rests with its moving part dark (${a.brightestBeam})")
        }
        // What the poses say: the small frame has reached its corner, a tap ring is open, the needle leans.
        assertEquals(1f, DoorIcons.tri(DoorIcons.rest(SettingsDoor.AWAY), 2.2f), 1e-6f)
        assertTrue(DoorIcons.tapRing(DoorIcons.rest(SettingsDoor.CONTROLS), 0) in 0.2f..0.9f)
        assertTrue(abs(DoorIcons.needle(DoorIcons.rest(SettingsDoor.RATE)) + GlassMath.TAU / 4f) > 0.2f)
        assertEquals(2, DoorIcons.litPane(DoorIcons.rest(SettingsDoor.LOOK)))
        assertTrue(DoorIcons.lampOn(DoorIcons.rest(SettingsDoor.CAMERA)))
        assertEquals(0f, DoorIcons.tri(DoorIcons.rest(SettingsDoor.SCREEN), 2.6f), 1e-6f)
    }

    @Test fun triGoesThereRestsAndComesBack() {
        val per = 2.6f
        assertEquals(0f, DoorIcons.tri(0f, per), 1e-6f)
        assertEquals(0f, DoorIcons.tri(0.25f * per, per), 1e-6f)
        assertEquals(1f, DoorIcons.tri(0.75f * per, per), 1e-6f)
        assertEquals(1f, DoorIcons.tri(1.25f * per, per), 1e-6f)
        assertEquals(0f, DoorIcons.tri(1.75f * per, per), 1e-6f)
        assertEquals(DoorIcons.tri(0.5f * per, per), DoorIcons.tri(2.5f * per, per), 1e-4f)
        var last = 0f
        for (k in 0..100) {
            val v = DoorIcons.tri(k * per / 100f, per)
            assertTrue(v in 0f..1f && v >= last - 1e-6f, "the way out goes back at step $k")
            last = v
        }
    }

    @Test fun easeLeavesFastAndArrivesSlow() {
        assertEquals(0f, DoorIcons.ease(0f), 1e-6f)
        assertEquals(1f, DoorIcons.ease(1f), 1e-6f)
        assertEquals(1f, DoorIcons.ease(3f), 1e-6f)
        assertTrue(DoorIcons.ease(0.25f) > 0.5f)
    }

    @Test fun theTraceTailFadesBehindItsDot() {
        val m = at(SettingsDoor.TRACE, 1.3f)
        assertEquals(DoorIcons.TAIL, m.tail.size)
        for (i in 1 until m.tail.size) assertTrue(m.tail[i] > m.tail[i - 1], "the tail brightens toward the dot")
        assertEquals(0f, DoorIcons.tailAlpha(DoorIcons.TAIL), 1e-6f)
        assertTrue(DoorIcons.tailAlpha(1) > 0.85f)
        val p = FloatArray(2)
        DoorIcons.figure(1.3f * 1.5f, p)
        assertTrue(m.beam.endsWith("d %.3f %.3f %.2f;".format(p[0], p[1], 1f)), "the dot leads the tail")
    }

    @Test fun theZoomSquareNeverMeetsItsCorners() {
        for (t in times()) {
            val q = DoorIcons.zoomHalf(t)
            assertTrue(q >= 0.3f - 1e-5f && q <= 0.72f + 1e-5f, "half side $q")
        }
    }

    @Test fun theSunsRaysStartOutsideItsDisc() {
        for (t in times()) for (i in 0 until 8) {
            val l = DoorIcons.rayReach(t, i)
            assertTrue(l >= 0.6f - 1e-5f && l <= 0.92f + 1e-5f, "ray $i reaches $l")
        }
    }

    @Test fun aDoubleTapIsTwoRingsTheSecondBehindTheFirst() {
        var both = false
        var none = false
        for (t in times()) {
            val first = DoorIcons.tapRing(t, 0)
            val second = DoorIcons.tapRing(t, 1)
            assertTrue(second < first)
            val m = at(SettingsDoor.CONTROLS, t)
            val open = listOf(first, second).count { it > 0f && it < 1f }
            assertEquals(open, m.rings, "rings at t=$t")
            if (open == 2) both = true
            if (open == 0) none = true
        }
        assertTrue(both, "the two rings are never open together")
        assertTrue(none, "the taps never rest")
    }

    @Test fun theTintVisitsEachPaneOneAtATime() {
        val seen = HashSet<Int>()
        for (t in times()) {
            val lit = DoorIcons.litPane(t)
            assertTrue(lit in 0..2)
            seen.add(lit)
            assertEquals(1, at(SettingsDoor.LOOK, t).litPanes)
        }
        assertEquals(setOf(0, 1, 2), seen)
        assertEquals(0, DoorIcons.litPane(0f))
        assertEquals(1, DoorIcons.litPane(1.2f))
        assertEquals(0, DoorIcons.litPane(3.4f))
    }

    @Test fun theCameraLightBlinks() {
        assertTrue(DoorIcons.lampOn(0f))
        assertFalse(DoorIcons.lampOn(1f))
        assertTrue(DoorIcons.lampOn(1.4f))
        val m = at(SettingsDoor.CAMERA, 1f)
        assertTrue(m.beamMarks == 1 && m.brightestBeam < 0.3f, "off, the light is still faintly there")
    }

    @Test fun theNeedleStaysOnItsDial() {
        for (t in times()) {
            val lean = abs(DoorIcons.needle(t) + GlassMath.TAU / 4f)
            assertTrue(lean <= 0.95f + 1e-5f, "the needle leans $lean")
        }
    }
}
