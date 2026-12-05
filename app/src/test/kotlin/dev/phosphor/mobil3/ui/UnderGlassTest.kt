package dev.phosphor.mobil3.ui

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * The readout's lines under the settings glass. The mock's pane blurs them away; here the pane
 * hides what it stands over, as far as it is whole (Ben, 2026-12-05: the mock's look, honestly).
 */
class UnderGlassTest {
    private fun source(name: String) = File("src/main/kotlin/dev/phosphor/mobil3/ui/$name").readText()

    @Test fun aWholePaneHidesWhatIsUnderItAndAClearedOneShowsIt() {
        assertEquals(0f, UnderGlass.shows(1f))
        // A held slider clears the pane to 7 % of itself, and the lines under it are back.
        assertEquals(0.93f, UnderGlass.shows(GlassOfDoors.paneAlpha(1f)), 1e-4f)
        assertEquals(0f, UnderGlass.shows(GlassOfDoors.paneAlpha(0f)))
        assertEquals(1f, UnderGlass.shows(-0.5f))
        assertEquals(0f, UnderGlass.shows(1.5f))
        assertTrue(UnderGlass.shows(0.999f) < UnderGlass.FAINTEST)
    }

    @Test fun theRoomThatIsUpCoversAndTheBandIsWhatItCovers() {
        val room = source("KeyRoomHost.kt")
        // Every room: the tower's grows up into the readout's lines when a queue stands under it.
        assertTrue("val cover = LocalGlassCover.current" in room)
        assertTrue("SideEffect { cover.keeps = paneAlpha }" in room)
        // A room that has left covers nothing.
        val gone = room.substringAfter("DisposableEffect(cover) {").substringBefore("BoxWithConstraints(")
        assertTrue("cover.pane = null" in gone)
        val screen = source("PhosphorScreen.kt")
        assertTrue("LocalGlassCover provides glassCover," in screen)
        val band = screen.substringAfter("// Layer 1a: read-only status band.").substringBefore("// The service-bench POST")
        assertTrue("StatusBand(" in band)
        // Line by line: every line of the band stands under the glass by itself.
        val lines = source("Console.kt").substringAfter("fun StatusBand(").substringBefore("internal fun SeekRule(")
        assertTrue("val cover = LocalGlassCover.current" in lines)
        assertEquals(5, Regex("Mono\\(").findAll(lines).count())
        assertEquals(5, Regex("\\.underCover\\(cover\\)").findAll(lines.substringBefore("private fun Modifier.underCover(")).count())
        // The trace itself is never hidden: it is what the glass is held clear to see.
        assertFalse("underGlass" in screen.substringBefore("// Layer 1a: read-only status band."))
        val draw = source("UnderGlass.kt").substringAfter(".drawWithContent {")
        // Whole or not at all: no clip runs along the pane's edge through a word.
        assertFalse("clipRect" in draw)
        assertTrue(draw.indexOf("UnderGlass.touches(") < draw.indexOf("canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)"))
    }

    @Test fun aLineThePaneTouchesAtAllIsUnderIt() {
        // A line 300 by 40. The pane's edges are given in the line's own space.
        assertTrue(UnderGlass.touches(-5f, 22f, 995f, 2000f, 300f, 40f))     // the pane's top edge crosses the line
        assertTrue(UnderGlass.touches(-5f, -400f, 995f, 2000f, 300f, 40f))   // the line is deep under it
        assertTrue(UnderGlass.touches(150f, -400f, 995f, 2000f, 300f, 40f))  // the pane's side crosses it
        assertFalse(UnderGlass.touches(-5f, 40f, 995f, 2000f, 300f, 40f))    // the pane starts where the line ends
        assertFalse(UnderGlass.touches(-5f, 64f, 995f, 2000f, 300f, 40f))    // the pane is below
        assertFalse(UnderGlass.touches(300f, -400f, 995f, 2000f, 300f, 40f)) // the pane is beside
        assertFalse(UnderGlass.touches(-900f, -400f, 0f, 2000f, 300f, 40f))
    }
}
