package dev.phosphor.mobil3.ui

import android.graphics.Rect
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

// Ben, 2027-01-01: "in landscape, in fullscreen, there is deadspace up by the notification area".
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class CutoutBandTest {
    private val none = Rect()

    /** His S25, as it reported itself: one hole at the middle of the top edge, a 103 px strip. */
    private val s25 = CutoutShape(listOf(none, Rect(511, 0, 569, 103), none, none), width = 1080, height = 2340)
    private val strip = listOf(0, 103, 0, 0)
    private val bar = 124f * 2.8125f

    private fun met(shape: CutoutShape, quadrant: Int, atTop: Boolean = false, whole: List<Int> = strip, band: Float = bar) =
        ChromeInsetPolicy.cutoutMet(whole, shape, quadrant, atTop, band)

    @Test fun sidewaysTheBarRunsPastAHoleItNeverMeets() {
        for (q in listOf(1, 3)) {
            assertEquals(listOf(0, 0, 0, 0), met(s25, q))
            assertEquals(listOf(0, 0, 0, 0), met(s25, q, atTop = true))
        }
    }

    @Test fun uprightTheCameraEdgeKeepsItsStrip() {
        for (q in listOf(0, 2)) for (top in listOf(true, false)) assertEquals(strip, met(s25, q, top))
    }

    @Test fun aHoleInTheCornerIsClearedByWhateverStandsThereAndByNothingElse() {
        val corner = CutoutShape(listOf(none, Rect(60, 0, 130, 103), none, none), width = 1080, height = 2340)
        assertEquals(strip, met(corner, 3)) // the bar lies along the phone's left side, over the hole
        assertEquals(listOf(0, 0, 0, 0), met(corner, 1))
        assertEquals(strip, met(corner, 1, atTop = true))
    }

    @Test fun theWindowTurnedByAndroidItselfAnswersTheSame() {
        val turned = CutoutShape(listOf(Rect(0, 511, 103, 569), none, none, none), width = 2340, height = 1080)
        assertEquals(listOf(0, 0, 0, 0), met(turned, 0, whole = listOf(103, 0, 0, 0)))
        assertEquals(listOf(103, 0, 0, 0), met(turned, 0, whole = listOf(103, 0, 0, 0), band = 520f))
    }

    @Test fun whatIsNotKnownIsClearedAndACurvedSideKeepsItsCurve() {
        assertEquals(strip, met(CutoutShape(), 3))
        assertEquals(listOf(0, 20, 0, 0), met(s25.copy(curved = listOf(0, 20, 0, 0)), 3))
    }
}
