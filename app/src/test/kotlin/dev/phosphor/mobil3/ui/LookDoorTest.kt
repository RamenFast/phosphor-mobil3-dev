package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import org.junit.Test
import kotlin.test.*

class LookDoorTest {
    private val styles = listOf(CarvedStyle, VoidStyle, BenchStyle, GlassStyle)

    @Test fun theLookDoorHoldsTheThemeAndTheWayToTheBeamColorAndNothingElse() {
        // Source structure only. The room sheet is gone: its tiles stand behind the LOOK door.
        val sheets = phase9Source("ui/Sheets.kt")
        assertFalse("fun RoomSheet(" in sheets)
        assertFalse("LazyVerticalGrid(" in sheets)
        assertFalse("RoomChip(" in sheets)
        assertFalse("LiveStyleSample" in sheets)
        assertFalse("fun LiveStyleSample(" in phase9Source("ui/Controls.kt"))
        assertFalse("radiusDp" in sheets)
        val look = sheets.substringAfter("val lookRoom: @Composable").substringBefore("val backup: @Composable")
        // THEME is plain chips, like every other choice (Ben, 2026-12-05: the mock's buttons, honestly), and a
        // theme that is not drawn yet stands beside them as a chip that takes no press.
        assertTrue("\"THEME\", Rooms.map { it.label }, Rooms.indexOfFirst { it.id == state.room.id }, p," in look)
        assertTrue("toCome = RoomsToCome.map { it.label }," in look)
        assertTrue("actions.setRoom(Rooms[it])" in look)
        assertTrue("actions.openLight()" in look)
        // Ben, 2026-12-08: "simplify theme selection to blossom and blossom light? Remove Feel, motion, labels,
        // and please remove the text at the bottom talking about these outdated settings".
        assertEquals(1, Regex("GlassChoice\\(").findAll(look).count())
        for (gone in listOf("FEEL", "MOTION", "LABELS", "CORNERS", "GlassNote(", "not drawn yet.")) {
            assertFalse(gone in look.substringAfter("GlassChoice("), gone)
        }
        assertTrue("SettingsDoor.LOOK -> listOf(lookRoom, lookLight)" in sheets)
    }

    @Test fun theTwoThemesAreBlossomAndBlossomLight() {
        assertEquals(listOf("Blossom"), Rooms.map { it.label })
        assertEquals(listOf("Blossom Light"), RoomsToCome.map { it.label })
    }

    @Test fun aThemeWearsItsOwnStyleAndUnknownThemesKeepTheFallback() {
        assertEquals(CarvedStyle, Blossom.copy(id = "unknown").style)
        // Blossom wears what Ben's phone wore when he named it: engraved, in hard cuts.
        assertEquals(VoidStyle, Blossom.style)
    }

    @Test fun nothingStoredChangesAThemesStyle() {
        assertTrue("(if (t >= 0.5f) target else fromRoom).style\n" in phase9Source("ui/PhosphorScreen.kt"))
        for (path in listOf("ui/PhosphorScreen.kt", "ui/ScopeUiState.kt", "ui/RoomStyle.kt", "ui/Sheets.kt")) {
            val source = phase9Source(path)
            for (gone in listOf("StyleOverride", "styleOverride", "StyleChoices", "overridden(")) {
                assertFalse(gone in source, "$path: $gone")
            }
        }
        // What an older build stored is removed at the next save, and an archive no longer carries it.
        val main = phase9Source("MainActivity.kt")
        val archive = phase9Source("settings/SettingsArchive.kt")
        for (key in listOf("ov_radius", "ov_char", "ov_motion", "ov_desig")) {
            assertTrue("remove(\"$key\")" in main, key)
            assertFalse("putInt(\"$key\"" in main, key)
            assertFalse("\"$key\"" in archive, key)
        }
    }

    @Test fun motionSpecFollowsTheStyleAndReducedMotionAlwaysWins() {
        assertTrue(styleSpec<Float>(false, VoidStyle, 160) is SnapSpec<*>)
        assertTrue(styleSpec<Float>(false, GlassStyle, 160) is SpringSpec<*>)
        val bench = styleSpec<Float>(false, BenchStyle, 160)
        assertTrue(bench is TweenSpec<*>)
        assertEquals(160, bench.durationMillis)
        assertEquals(0f, bench.easing.transform(.1f))
        for (base in styles) assertTrue(styleSpec<Float>(true, base, 160) is SnapSpec<*>)
    }
}
