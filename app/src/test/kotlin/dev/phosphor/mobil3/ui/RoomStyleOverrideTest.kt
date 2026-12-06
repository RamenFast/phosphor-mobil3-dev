package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.unit.dp
import org.junit.Test
import kotlin.test.*

class RoomStyleOverrideTest {
    private val styles = listOf(CarvedStyle, VoidStyle, BenchStyle, GlassStyle)

    @Test fun theLookDoorHoldsTheThemeAndTheThreeOverrides() {
        // Source structure only. The room sheet is gone: its tiles and its STYLE footer stand behind the LOOK door.
        val sheets = phase9Source("ui/Sheets.kt")
        assertFalse("fun RoomSheet(" in sheets)
        assertFalse("LazyVerticalGrid(" in sheets)
        val look = sheets.substringAfter("val lookRoom: @Composable").substringBefore("val backup: @Composable")
        // THEME is plain chips, like every other choice (Ben, 2026-12-05: the mock's buttons, honestly), and a
        // theme that is not drawn yet stands beside them as a chip that takes no press.
        assertTrue("\"THEME\", Rooms.map { it.label }, Rooms.indexOfFirst { it.id == state.room.id }, p," in look)
        assertTrue("toCome = RoomsToCome.map { it.label }," in look)
        assertTrue("actions.setRoom(Rooms[it])" in look)
        assertFalse("RoomChip(" in sheets)
        for (field in listOf("character = StyleChoices.feel[it]", "motion = StyleChoices.motion[it]",
            "designators = StyleChoices.labels[it]")) {
            assertTrue("state.styleOverride = state.styleOverride.copy($field)" in look, field)
        }
        // The sample card is gone: it wore a dress that only the manual still wears. The note says what each choice reaches.
        assertFalse("LiveStyleSample" in sheets)
        assertFalse("fun LiveStyleSample(" in phase9Source("ui/Controls.kt"))
        // CORNERS is cut (Ben, 2026-12-05: "cut it, especially since it doesn't work").
        assertFalse("CORNERS" in look.substringAfter("val lookRoom").substringAfter("GlassChoice("))
        assertFalse("radiusDp" in sheets)
        assertTrue("Blossom Light is not drawn yet." in look)
        assertTrue("SettingsDoor.LOOK -> listOf(lookRoom, lookFeel, lookTrim, lookLight)" in sheets)
    }

    @Test fun everyValueOfAChoiceGoesByTheWordTheDesignShowed() {
        assertEquals(listOf("match", "carved", "engraved", "annotated", "glass"), StyleChoices.feel.map(StyleChoices::feelWord))
        assertEquals(listOf("match", "eased", "cut", "detented", "springy"), StyleChoices.motion.map(StyleChoices::motionWord))
        assertEquals(listOf("match", "part-nos", "plain"), StyleChoices.labels.map(StyleChoices::labelsWord))
    }

    @Test fun nullOverridesFollowEachRoomAndUnknownRoomsKeepFallback() {
        for (room in Rooms) assertEquals(room.style, room.style.overridden(StyleOverride()))
        val custom = RoomStyle(durationScale = 1.7f, densityScale = .8f, panelAlphaScale = .7f)
        assertEquals(custom, custom.overridden(StyleOverride()))
        assertEquals(CarvedStyle, Blossom.copy(id = "unknown").style)
        // Blossom wears what Ben's phone wore when he named it: engraved, in hard cuts.
        assertEquals(VoidStyle, Blossom.style)
    }

    @Test fun feelReplacesAllCoupledFieldsInsteadOfLeavingPreviousRoomResidue() {
        for (old in styles) for (chosen in styles) {
            assertEquals(chosen, old.overridden(StyleOverride(character = chosen.character)))
        }
        val bench = GlassStyle.overridden(StyleOverride(character = ChromeCharacter.Annotated))
        assertEquals(.9f, bench.densityScale)
        assertTrue(bench.monoProse)
        assertTrue(bench.designators)
        assertEquals(1f, bench.panelAlphaScale)
    }

    @Test fun explicitMotionAndLabelsWinOverFeelWithoutChangingOtherCoupling() {
        for (old in styles) for (feel in ChromeCharacter.entries) for (motion in MotionFeel.entries) {
            val overrides = StyleOverride(feel, motion, false)
            val effective = old.overridden(overrides)
            assertEquals(feel, effective.character)
            assertEquals(motion, effective.motion)
            assertEquals(if (motion == MotionFeel.Cut) .5f else 1f, effective.durationScale)
            assertEquals(styles.first { it.character == feel }.cornerRadius, effective.cornerRadius)
            assertFalse(effective.designators)
            val canonical = styles.first { it.character == feel }
            assertEquals(canonical.densityScale, effective.densityScale)
            assertEquals(canonical.monoProse, effective.monoProse)
            assertEquals(canonical.panelAlphaScale, effective.panelAlphaScale)
        }
    }

    @Test fun clearingAnOverrideRestoresEffectiveFeelThenRoom() {
        val explicit = StyleOverride(ChromeCharacter.Glass, MotionFeel.Cut, true)
        assertEquals(GlassStyle, BenchStyle.overridden(explicit.copy(motion = null, designators = null)))
        assertEquals(BenchStyle, BenchStyle.overridden(StyleOverride()))
        assertEquals(1f, VoidStyle.overridden(StyleOverride(motion = MotionFeel.Eased)).durationScale)
    }

    @Test fun actualStateTakesEachValueOfAChoiceWithoutLosingTheOtherOverrides() {
        val state = ScopeUiState()
        state.styleOverride = StyleOverride(motion = MotionFeel.Springy, designators = false)
        for (feel in StyleChoices.feel.drop(1)) {
            state.styleOverride = state.styleOverride.copy(character = feel)
            assertEquals(feel, state.styleOverride.character)
            assertEquals(MotionFeel.Springy, state.styleOverride.motion)
            assertEquals(false, state.styleOverride.designators)
            assertEquals(feel, state.room.style.overridden(state.styleOverride).character)
        }
        state.styleOverride = state.styleOverride.copy(character = StyleChoices.feel.first())
        assertNull(state.styleOverride.character)
        assertEquals(state.room.style.character, state.room.style.overridden(state.styleOverride).character, "match follows the room")
        assertEquals(MotionFeel.entries.size + 1, StyleChoices.motion.size)
        for (motion in StyleChoices.motion) {
            state.styleOverride = state.styleOverride.copy(motion = motion)
            assertEquals(motion, state.styleOverride.motion)
            assertEquals(false, state.styleOverride.designators)
        }
        for (labels in StyleChoices.labels) {
            state.styleOverride = state.styleOverride.copy(designators = labels)
            assertEquals(labels, state.styleOverride.designators)
        }
    }

    @Test fun motionSpecUsesEffectiveFeelAndReducedMotionAlwaysWins() {
        assertTrue(styleSpec<Float>(false, VoidStyle, 160) is SnapSpec<*>)
        assertTrue(styleSpec<Float>(false, GlassStyle, 160) is SpringSpec<*>)
        val bench = styleSpec<Float>(false, BenchStyle, 160)
        assertTrue(bench is TweenSpec<*>)
        assertEquals(160, bench.durationMillis)
        assertEquals(0f, bench.easing.transform(.1f))
        for (base in styles) for (motion in MotionFeel.entries) {
            val effective = base.overridden(StyleOverride(motion = motion))
            assertTrue(styleSpec<Float>(true, effective, 160) is SnapSpec<*>)
        }
    }

    @Test fun productionProviderReadsEffectiveStyleAndCurrentState() {
        val screen = phase9Source("ui/PhosphorScreen.kt")
        assertTrue(".style.overridden(state.styleOverride)" in screen)
        assertTrue("LocalRoomStyle provides style" in screen)
        val sheets = phase9Source("ui/Sheets.kt")
        assertEquals(3, Regex("state.styleOverride = state.styleOverride.copy\\(").findAll(sheets).count())
    }
}
