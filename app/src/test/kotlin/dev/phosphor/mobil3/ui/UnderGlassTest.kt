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
        val band = screen.substringAfter("Box(Modifier.underGlass(glassCover)) {").substringBefore("// The service-bench POST")
        assertTrue("StatusBand(" in band)
        // The trace itself is never hidden: it is what the glass is held clear to see.
        assertFalse("underGlass" in screen.substringBefore("// Layer 1a: read-only status band."))
        val draw = source("UnderGlass.kt").substringAfter(".drawWithContent {")
        assertTrue("ClipOp.Difference" in draw)
        assertTrue(draw.indexOf("ClipOp.Difference") < draw.indexOf("canvas.saveLayer(under, paint)"))
    }
}
