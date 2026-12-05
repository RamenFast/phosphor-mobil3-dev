package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.roundToInt
import kotlin.test.assertEquals

class HsvPickTest {
    private fun stored(channel: Float): Float = (channel * 255f).roundToInt() / 255f
    private fun HsvPick.holdOwn(slot: Int) = hold(slot, stored(red()), stored(green()), stored(blue()))

    @Test fun aSlotTakenInHandIsReadFromItsOwnColour() {
        val pick = HsvPick()
        pick.hold(0, 1f, 0f, 0f)
        assertEquals(0f, pick.hue, 0.01f)
        assertEquals(1f, pick.sat, 0.01f)
        assertEquals(1f, pick.value, 0.01f)
        // The picker used to go on showing the first slot's numbers here.
        pick.hold(1, 0f, 0f, 1f)
        assertEquals(240f, pick.hue, 0.01f)
        pick.hold(2, 0.5f, 0.5f, 0.5f)
        assertEquals(0f, pick.hue, 0.01f)
        assertEquals(0f, pick.sat, 0.01f)
        assertEquals(0.5f, pick.value, 0.01f)
    }

    @Test fun greyKeepsTheHueTheFingerSet() {
        val pick = HsvPick()
        pick.hold(0, 1f, 0f, 0f)
        pick.setHue(120f)
        pick.setSatValue(0f, 0.5f)
        assertEquals(0.5f, pick.red(), 0.001f)
        assertEquals(0.5f, pick.green(), 0.001f)
        assertEquals(0.5f, pick.blue(), 0.001f)
        pick.holdOwn(0)
        assertEquals(120f, pick.hue, 0.01f)
        // Colour comes back where the finger left the hue.
        pick.setSatValue(1f, 1f)
        assertEquals(0f, pick.red(), 0.001f)
        assertEquals(1f, pick.green(), 0.001f)
    }

    @Test fun blackKeepsItsHueAndSaturation() {
        val pick = HsvPick()
        pick.hold(0, 0f, 0f, 1f)
        pick.setSatValue(0.8f, 0f)
        pick.holdOwn(0)
        assertEquals(240f, pick.hue, 0.01f)
        assertEquals(0.8f, pick.sat, 0.001f)
        assertEquals(0f, pick.value, 0.001f)
    }

    @Test fun aSlotRecolouredFromOutsideIsReadAgain() {
        val pick = HsvPick()
        pick.hold(0, 1f, 0f, 0f)
        pick.hold(0, 0f, 1f, 0f)
        assertEquals(120f, pick.hue, 0.01f)
        // A grey that arrives from outside has no hue of its own: the last one stays.
        pick.hold(0, 0.25f, 0.25f, 0.25f)
        assertEquals(120f, pick.hue, 0.01f)
        assertEquals(0f, pick.sat, 0.001f)
        assertEquals(0.25f, pick.value, 0.001f)
    }

    @Test fun theSixCornersOfTheHueRule() {
        val pick = HsvPick()
        pick.hold(0, 1f, 0f, 0f)
        val corners = listOf(
            0f to listOf(1f, 0f, 0f), 60f to listOf(1f, 1f, 0f), 120f to listOf(0f, 1f, 0f),
            180f to listOf(0f, 1f, 1f), 240f to listOf(0f, 0f, 1f), 300f to listOf(1f, 0f, 1f),
        )
        for ((hue, rgb) in corners) {
            pick.setHue(hue)
            assertEquals(rgb[0], pick.red(), 0.001f, "red at $hue")
            assertEquals(rgb[1], pick.green(), 0.001f, "green at $hue")
            assertEquals(rgb[2], pick.blue(), 0.001f, "blue at $hue")
        }
        pick.setHue(400f)
        assertEquals(HsvPick.HUE_MAX, pick.hue)
        pick.setHue(-5f)
        assertEquals(0f, pick.hue)
    }

    @Test fun aColourReadAndWrittenBackIsTheSameColour() {
        for (rgb in listOf(listOf(0.2f, 0.6f, 0.9f), listOf(0.9f, 0.3f, 0.1f), listOf(0.4f, 0.8f, 0.4f), listOf(0.7f, 0.2f, 0.7f))) {
            val pick = HsvPick()
            pick.hold(0, rgb[0], rgb[1], rgb[2])
            assertEquals(rgb[0], pick.red(), 0.001f)
            assertEquals(rgb[1], pick.green(), 0.001f)
            assertEquals(rgb[2], pick.blue(), 0.001f)
        }
    }
}
