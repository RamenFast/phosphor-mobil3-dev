package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.unit.dp
import org.junit.Test
import kotlin.test.*

class RoomStyleOverrideTest {
    private val styles = listOf(CarvedStyle, VoidStyle, BenchStyle, GlassStyle)

    @Test fun theLookDoorHoldsTheRoomsTheFourOverridesAndTheOneSample() {
        // Source structure only. The room sheet is gone: its tiles and its STYLE footer stand behind the LOOK door.
        val sheets = phase9Source("ui/Sheets.kt")
        assertFalse("fun RoomSheet(" in sheets)
        assertFalse("LazyVerticalGrid(" in sheets)
        val look = sheets.substringAfter("val lookRoom: @Composable").substringBefore("val backup: @Composable")
        assertTrue("Rooms.forEach { room ->" in look)
        assertTrue("RoomChip(room, selected = room.id == state.room.id, p = p) { actions.setRoom(room) }" in look)
        for (field in listOf("character = StyleChoices.feel[it]", "motion = StyleChoices.motion[it]",
            "radiusDp = StyleChoices.corners[it]", "designators = StyleChoices.labels[it]")) {
            assertTrue("state.styleOverride = state.styleOverride.copy($field)" in look, field)
        }
        assertEquals(1, Regex("LiveStyleSample\\(theme, reduced, state.styleOverride\\)").findAll(look).count())
        assertTrue("SettingsDoor.LOOK -> listOf(lookRoom, lookFeel, lookTrim, lookSample)" in sheets)
    }

    @Test fun everyValueOfAChoiceGoesByTheWordTheDesignShowed() {
        assertEquals(listOf("match", "carved", "engraved", "annotated", "glass"), StyleChoices.feel.map(StyleChoices::feelWord))
        assertEquals(listOf("match", "eased", "cut", "detented", "springy"), StyleChoices.motion.map(StyleChoices::motionWord))
        assertEquals(listOf("match", "0dp", "8dp", "12dp"), StyleChoices.corners.map(StyleChoices::cornersWord))
        assertEquals(listOf("match", "part-nos", "plain"), StyleChoices.labels.map(StyleChoices::labelsWord))
    }

    @Test fun sampleReadsAnimatedOffsetDuringPlacementInsteadOfComposition() {
        val sample = phase9Source("ui/Controls.kt").substringAfter("internal fun LiveStyleSample(")
            .substringBefore("internal fun Modifier.sliderTrack")
        assertTrue(".offset { IntOffset(travel.roundToPx(), 0) }" in sample)
        assertFalse(".offset(x = travel)" in sample)
        assertTrue("if (active && !reduced) 8.dp else 0.dp" in sample)
    }

    @Test fun nullOverridesFollowEachRoomAndUnknownRoomsKeepFallback() {
        for (room in Rooms) assertEquals(room.style, room.style.overridden(StyleOverride()))
        val custom = RoomStyle(durationScale = 1.7f, densityScale = .8f, panelAlphaScale = .7f)
        assertEquals(custom, custom.overridden(StyleOverride()))
        assertEquals(CarvedStyle, Blossom.copy(id = "unknown").style)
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

    @Test fun explicitMotionCornersAndLabelsWinOverFeelWithoutChangingOtherCoupling() {
        for (old in styles) for (feel in ChromeCharacter.entries) for (motion in MotionFeel.entries) {
            val overrides = StyleOverride(feel, motion, 0, false)
            val effective = old.overridden(overrides)
            assertEquals(feel, effective.character)
            assertEquals(motion, effective.motion)
            assertEquals(if (motion == MotionFeel.Cut) .5f else 1f, effective.durationScale)
            assertEquals(0.dp, effective.cornerRadius)
            assertFalse(effective.designators)
            val canonical = styles.first { it.character == feel }
            assertEquals(canonical.densityScale, effective.densityScale)
            assertEquals(canonical.monoProse, effective.monoProse)
            assertEquals(canonical.panelAlphaScale, effective.panelAlphaScale)
        }
    }

    @Test fun clearingAnOverrideRestoresEffectiveFeelThenRoom() {
        val explicit = StyleOverride(ChromeCharacter.Glass, MotionFeel.Cut, 0, true)
        assertEquals(GlassStyle, BenchStyle.overridden(explicit.copy(motion = null, radiusDp = null, designators = null)))
        assertEquals(BenchStyle, BenchStyle.overridden(StyleOverride()))
        assertEquals(1f, VoidStyle.overridden(StyleOverride(motion = MotionFeel.Eased)).durationScale)
    }

    @Test fun actualStateTakesEachValueOfAChoiceWithoutLosingTheOtherOverrides() {
        val state = ScopeUiState()
        state.styleOverride = StyleOverride(radiusDp = 12, designators = false)
        for (feel in StyleChoices.feel.drop(1)) {
            state.styleOverride = state.styleOverride.copy(character = feel)
            assertEquals(feel, state.styleOverride.character)
            assertEquals(12, state.styleOverride.radiusDp)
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
            assertEquals(12, state.styleOverride.radiusDp)
        }
        for (corners in StyleChoices.corners) {
            state.styleOverride = state.styleOverride.copy(radiusDp = corners)
            assertEquals(corners, state.styleOverride.radiusDp)
            assertEquals(false, state.styleOverride.designators)
        }
        for (labels in StyleChoices.labels) {
            state.styleOverride = state.styleOverride.copy(designators = labels)
            assertEquals(labels, state.styleOverride.designators)
        }
        // A value the door does not offer shows no chip lit, and never throws.
        assertEquals(-1, StyleChoices.corners.indexOf(5))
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

    @Test fun productionProviderAndSingleSampleReadEffectiveStyleAndCurrentState() {
        val screen = phase9Source("ui/PhosphorScreen.kt")
        assertTrue(".style.overridden(state.styleOverride)" in screen)
        assertTrue("LocalRoomStyle provides style" in screen)
        val sheets = phase9Source("ui/Sheets.kt")
        assertEquals(4, Regex("state.styleOverride = state.styleOverride.copy\\(").findAll(sheets).count())
        assertEquals(1, Regex("LiveStyleSample\\(theme, reduced, state.styleOverride\\)").findAll(sheets).count())
        val sample = phase9Source("ui/Controls.kt").substringAfter("internal fun LiveStyleSample(").substringBefore("internal fun Modifier.sliderTrack")
        assertTrue("val style = LocalRoomStyle.current" in sample)
        assertTrue("LaunchedEffect(overrides)" in sample)
        assertTrue("active && !reduced" in sample)
        assertTrue("styleSpec(reduced, style, Motion.settle)" in sample)
        assertTrue("style.cornerRadius" in sample)
        assertTrue("style.panelAlphaScale" in sample)
        assertTrue("style.densityScale" in sample)
        assertTrue("style.designators" in sample)
        assertFalse("PhosphorNative" in sample)
        assertFalse("rememberInfiniteTransition" in sample)
    }
}
