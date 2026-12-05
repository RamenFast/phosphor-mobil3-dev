package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlassRowsTest {
    @Test fun aFaderIsRuledFromEndToEndWithItsEndsAndMiddleMarkedLonger() {
        assertEquals(40f, GlassFader.tickX(0, 40f, 240f), 1e-4f)
        assertEquals(140f, GlassFader.tickX(5, 40f, 240f), 1e-4f)
        assertEquals(240f, GlassFader.tickX(GlassFader.TICKS, 40f, 240f), 1e-4f)
        val long = (0..GlassFader.TICKS).filter { GlassFader.tickLength(it) == GlassFader.LONG_TICK }
        assertEquals(listOf(0, 5, 10), long)
    }

    @Test fun theKnobNeverLeavesItsColumn() {
        // The plain rule's track starts half a thumb in; the lane's inset makes up the rest of half a knob.
        assertEquals(GlassFader.KNOB_W / 2f, SliderGeometry.THUMB_DP / 2f + GlassFader.LANE_INSET, 1e-4f)
    }

    @Test fun aSwitchsBlockCrossesItsBoxAndStaysInside() {
        assertEquals(GlassFader.SWITCH_PAD, GlassFader.blockX(0f), 1e-4f)
        assertEquals(GlassFader.SWITCH_W - GlassFader.SWITCH_PAD - GlassFader.SWITCH_BLOCK, GlassFader.blockX(1f), 1e-4f)
        assertEquals(GlassFader.blockX(1f), GlassFader.blockX(3f), 1e-4f)
        assertEquals(GlassFader.blockX(0f), GlassFader.blockX(-1f), 1e-4f)
        assertTrue(GlassFader.blockX(0.5f) > GlassFader.blockX(0f) && GlassFader.blockX(0.5f) < GlassFader.blockX(1f))
    }

    @Test fun everyRowOfTheGlassWearsItsDressOnlyThere() {
        // Source structure: the page gives the dress to its rows. A fader and its lane stand only on the
        // glass now, so they ask nobody: the plain rule's track left with the old sheets.
        val base = java.io.File("src/main/kotlin/dev/phosphor/mobil3/ui")
        assertTrue("LocalGlassDress provides dress" in java.io.File(base, "SettingsGlass.kt").readText())
        val rules = java.io.File(base, "Sheets.kt").readText().substringAfter("fun DragRule(").substringBefore("internal fun SettingsRoom(")
        assertFalse("LocalGlassDress" in rules)
        // The die is at the fader's end, and its range opens under the fader only while it is armed.
        assertTrue("if (die != null) GlassDie(die.armed, label, p, die.onTap)" in rules)
        assertTrue("if (die != null && die.armed) {" in rules)
        assertFalse("fun RangeDragRule(" in rules)
        val lane = java.io.File(base, "Controls.kt").readText().substringAfter("internal fun SliderLane(").substringBefore("object Haptics")
        assertTrue(".glassFaderTrack(p, fraction, highFraction, armed, held, band)," in lane)
        assertFalse("LocalGlassDress" in lane)
        assertFalse("sliderTrack" in java.io.File(base, "Controls.kt").readText())
    }
}
