package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.test.*

/** Real snapshot state and numeric production policies plus source wiring, not Compose execution. */
class ControlsVisibilityPolicyTest {
    @Test fun defaultRetainsHideAndTapBehavior() {
        assertFalse(ControlsVisibilityPolicy.alwaysVisible(emptyMap<String, Any>()))
        assertFalse(ScopeUiState().controlsAlwaysVisible)
        assertFalse(ControlsVisibilityPolicy.afterHide(false))
        assertFalse(ControlsVisibilityPolicy.afterTap(true, false))
        assertTrue(ControlsVisibilityPolicy.afterTap(false, false))
        assertTrue(ControlsVisibilityPolicy.timeoutCanHide(false, 0, 0))
    }

    @Test fun enablingImmediatelyRevealsAndBlocksEveryHideReason() {
        assertTrue(ControlsVisibilityPolicy.visible(false, true))
        assertTrue(ControlsVisibilityPolicy.afterHide(true))
        assertTrue(ControlsVisibilityPolicy.afterTap(true, true))
        assertFalse(ControlsVisibilityPolicy.timeoutCanHide(true, 0, 0))
    }

    @Test fun actualStateRevisionRejectsOldTimerEvenAfterEnableThenDisable() {
        val state = ScopeUiState()
        val oldTimer = state.controlsVisibilityRevision
        state.controlsAlwaysVisible = true
        val enabledRevision = state.controlsVisibilityRevision
        assertTrue(enabledRevision > oldTimer)
        state.controlsAlwaysVisible = true
        assertEquals(enabledRevision, state.controlsVisibilityRevision)
        state.controlsAlwaysVisible = false
        assertFalse(ControlsVisibilityPolicy.timeoutCanHide(false, oldTimer, state.controlsVisibilityRevision))
        assertTrue(ControlsVisibilityPolicy.timeoutCanHide(false, state.controlsVisibilityRevision, state.controlsVisibilityRevision))
    }

    @Test fun theHideCountWaitsForTheLastFingerToLeaveTheBar() {
        assertTrue(ControlsVisibilityPolicy.countsDown(shown = true, sheetOpen = false, fingerOnBar = false, alwaysVisible = false))
        assertFalse(ControlsVisibilityPolicy.countsDown(shown = true, sheetOpen = false, fingerOnBar = true, alwaysVisible = false))
        assertFalse(ControlsVisibilityPolicy.countsDown(shown = false, sheetOpen = false, fingerOnBar = false, alwaysVisible = false))
        assertFalse(ControlsVisibilityPolicy.countsDown(shown = true, sheetOpen = true, fingerOnBar = false, alwaysVisible = false))
        assertFalse(ControlsVisibilityPolicy.countsDown(shown = true, sheetOpen = false, fingerOnBar = false, alwaysVisible = true))
        // The finger is a key of the timer, so the four seconds start again when it lifts.
        val screen = phase9Source("ui/PhosphorScreen.kt")
        // A key's room standing open counts as a sheet does: the key that closes it is on the bar.
        assertTrue("consoleShown, sheet != Sheet.NONE || keyRoom != KeyRoom.NONE, barHeld, state.controlsAlwaysVisible," in screen)
        assertTrue("onBarHeld = { barHeld = it }," in screen)
        assertTrue(".barTouchWatch(onBarHeld)" in phase9Source("ui/Console.kt"))
        val watch = phase9Source("ui/Gestures.kt").substringAfter("fun Modifier.barTouchWatch(")
            .substringBefore("fun Modifier.consoleSeekGesture(")
        assertTrue("awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)" in watch)
        assertTrue("awaitPointerEvent(PointerEventPass.Initial)" in watch)
        assertTrue("currentHeld(false)" in watch.substringAfter("finally"))
        assertFalse(".consume()" in watch)
    }

    @Test fun sourceGatesBackTimeoutCancelledPullAndTapWithoutForcingOverSheets() {
        val screen = phase9Source("ui/PhosphorScreen.kt")
        assertFalse("consoleVisible = false" in screen)
        assertFalse("consoleVisible = !consoleVisible" in screen)
        assertEquals(3, Regex("ControlsVisibilityPolicy.afterHide\\(state.controlsAlwaysVisible\\)").findAll(screen).count())
        assertTrue("ControlsVisibilityPolicy.afterTap(consoleVisible, state.controlsAlwaysVisible)" in screen)
        assertTrue("LaunchedEffect(consoleShown, sheet, keyRoom, barHeld, state.controlsVisibilityRevision)" in screen)
        assertTrue("state.controlsAlwaysVisible, revision, state.controlsVisibilityRevision" in screen)
        // Only the manual hides the bar now: the settings glass is a key's room, and the bar stands under it.
        assertTrue("visible = consoleShown && sheet == Sheet.NONE," in screen)
        assertTrue("sheet == Sheet.NONE && consoleShown && !state.controlsAlwaysVisible" in screen)
        val activity = phase9Source("MainActivity.kt")
        assertTrue("putBoolean(dev.phosphor.mobil3.ui.ControlsVisibilityPolicy.KEY, on)" in activity)
        assertTrue("ControlsVisibilityPolicy.alwaysVisible(p.all)" in activity)
    }

    @Test fun sourceShowsNoQueueAndNoManualKeyWithoutDeckOrConsoleVolume() {
        // The queue's list stood in the tower key's room, under the drawing, until Ben took it out
        // (2026-12-06: "Could you remove the queue part? The button for the manual?"). Previous and next
        // still walk the queue from the bar.
        val source = phase9Source("ui/SourceRoom.kt").substringAfter("private fun SourceDetail(")
        assertFalse("fun SourceSheet(" in phase9Source("ui/Sheets.kt"))
        for (gone in listOf("queueTitles", "jumpToQueue", "manual…", "openManual", "open folder → queue")) {
            assertFalse(gone in phase9Source("ui/SourceRoom.kt"), gone)
        }
        // The two file plates stand over the licence while LOCAL FILES is chosen, and nowhere else
        // (Ben, 2026-12-06: "should intelligently pop up when local files direct is selected").
        val room = phase9Source("ui/SourceRoom.kt")
        assertTrue("if (filesOpen) for (i in 0..1) key(i) {" in room)
        assertTrue("if (i == 0) actions.openFile() else actions.openFolder()" in room)
        assertFalse("openFile" in source)
        assertFalse("else -> actions.openFile()" in room)
        assertFalse("SeekRule(" in source)
        assertFalse("StoneKey(if (state.playing)" in source)
        val screen = phase9Source("ui/PhosphorScreen.kt")
        assertTrue("override fun jumpToQueue(index: Int) = actions.jumpToQueue(index)" in screen)
        assertFalse("volumeFrac = { actions.volumeFrac() }" in screen)
        assertFalse("onVolume" in screen)
        assertFalse("DragRuleInline(" in phase9Source("ui/Console.kt"))
        for (text in listOf(screen, phase9Source("ui/Sheets.kt"), phase9Source("ui/SourceRoom.kt"), phase9Source("ui/Console.kt"), phase9Source("ui/Glyphs.kt"))) {
            for (removed in listOf("Sheet.DECK", "DeckSheet", "SettingsGlyph.Deck", "onDeck")) assertFalse(removed in text)
        }
        assertTrue("deckOpen" in phase9Source("PhosphorNative.kt"))
        val player = phase9Source("PhosphorPlayer.kt")
        assertTrue("if (queue.isNotEmpty()) add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)" in player)
        assertTrue("mediaItemIndex != index && mediaItemIndex in queue.indices" in player)
        assertTrue("onSwitchTrack?.invoke(index)" in player)
    }

    @Test fun removedVolumeLeavesAndroidOwnershipAndExistingHeartbeat() {
        val activity = phase9Source("MainActivity.kt")
        val console = phase9Source("ui/Console.kt")
        for (source in listOf(activity, console, phase9Source("ui/ScopeUiState.kt"), phase9Source("ui/PhosphorScreen.kt"))) {
            for (removed in listOf("volumeFraction", "volumeFrac", "setVolume", "onVolume", "setStreamVolume")) {
                assertFalse(removed in source, "Removed volume path remains: $removed")
            }
        }
        assertFalse("Mono(\"VOL\"" in console)
        assertFalse("DragRuleInline" in phase9Source("ui/Controls.kt"))
        assertTrue(".onSizeChanged { onHeightChanged(it.height) }" in console)
        // The three doors are keys on the plate: the TV, the tower, the faders.
        for (door in listOf("Tv", "Tower", "Faders")) {
            assertTrue("StoneKind.$door, BarSeat.$door, bar, clock, p, reduced" in console, door)
            assertTrue("Modifier.layoutId(BarSlot.$door)" in console, door)
        }
        for (gone in listOf("FlatKey(", "OverflowHandleKey(", "OverflowPopout")) assertFalse(gone in console, gone)
        val tick = activity.substringAfter("private val uiTick = object : Runnable {")
            .substringBefore("override fun onNewIntent(")
        val run = tick.substringAfter("override fun run() {").trimStart()
        assertTrue(run.startsWith("refreshRotationAuthority()"))
        assertEquals(1, Regex("tick.postDelayed\\(this, 500\\)").findAll(activity).count())
        assertEquals(1, Regex("tick.post\\(uiTick\\)").findAll(activity).count())
        assertEquals(1, Regex("tick.removeCallbacks\\(uiTick\\)").findAll(activity).count())
    }

    @Test fun sliderLanesKeepTheirFullHeight() {
        assertEquals(44, SliderGeometry.HIT_LANE_DP)
    }

    @Test fun consoleReportsOccupiedHeightBeforeInsetsAndMargins() {
        // Producer wiring: the bottom-edge pull measures its handoff against this height.
        // This does not execute Compose measurement or Android insets.
        val outer = phase9Source("ui/Console.kt").substringAfter("fun Console(")
            .substringBefore("contentAlignment = Alignment.BottomCenter")
        val observer = outer.indexOf(".onSizeChanged { onHeightChanged(it.height) }")
        val insets = outer.indexOf(".windowInsetsPadding(")
        val margin = outer.indexOf(".padding(start = Dim.cardMarginH")
        assertTrue(observer >= 0 && insets > observer && margin > insets)
        assertEquals(1, Regex("onHeightChanged\\(it.height\\)").findAll(outer).count())
    }

    @Test fun safeInsetsFollowEveryCounterclockwiseChromeQuadrant() {
        val physical = listOf(11, 23, 37, 49)
        assertEquals(physical, ChromeInsetPolicy.rotatedInsets(physical, 0))
        assertEquals(listOf(49, 11, 23, 37), ChromeInsetPolicy.rotatedInsets(physical, 1))
        assertEquals(listOf(37, 49, 11, 23), ChromeInsetPolicy.rotatedInsets(physical, 2))
        assertEquals(listOf(23, 37, 49, 11), ChromeInsetPolicy.rotatedInsets(physical, 3))
        assertEquals(physical, ChromeInsetPolicy.rotatedInsets(physical, 4))
        assertEquals(listOf(23, 37, 49, 11), ChromeInsetPolicy.rotatedInsets(physical, -1))
    }

    @Test fun appliedSafeDrawingPolicyMapsAsymmetricPhysicalEdgesInAllQuadrants() {
        val physical = listOf(11, 23, 37, 49)
        val expected = listOf(
            listOf(11, 23, 37, 49), listOf(49, 11, 23, 37),
            listOf(37, 49, 11, 23), listOf(23, 37, 49, 11),
        )
        for (quadrant in 0..3) {
            assertEquals(expected[quadrant], ChromeInsetPolicy.safeInsets(
                physical, CornerRadii(), 16f, 6f, quadrant,
            ))
            assertEquals(expected[quadrant], ChromeInsetPolicy.rotatedInsets(physical, quadrant))
        }
    }

    @Test fun oddFramesSwapContentGuttersBeforeCornerClearanceAndMapTheUnionOnce() {
        // Top-left radius 100, local gutters H0/V20. The 60/80/100 triangle gives
        // physical L40/T80 at q0, but L80/T40 when the physical gutters swap.
        // Right/bottom system insets remain present beside those corner clearances.
        val expected = listOf(
            listOf(40, 80, 7, 11), listOf(11, 80, 40, 7),
            listOf(7, 11, 40, 80), listOf(40, 7, 11, 80),
        )
        for (quadrant in 0..3) {
            assertEquals(expected[quadrant], ChromeInsetPolicy.safeInsets(
                listOf(0, 0, 7, 11), CornerRadii(topLeft = 100), 0f, 20f, quadrant,
            ))
        }
        assertEquals(listOf(0, 100, 7, 11), ChromeInsetPolicy.safeInsets(
            listOf(0, 100, 7, 11), CornerRadii(topLeft = 100), 0f, 20f, 0,
        ))
        assertEquals(listOf(30, 20, 40, 40), ChromeInsetPolicy.safeInsets(
            listOf(0, 0, 0, 0), CornerRadii(10, 20, 30, 40), 0f, 0f, 0,
        ))
        assertEquals(listOf(0, 0, 0, 0), ChromeInsetPolicy.safeInsets(
            listOf(0, 0, 0, 0), CornerRadii(10, 20, 30, 40), 40f, 40f, 0,
        ))
    }

    @Test fun nestedSheetUsesTotalChromeAndSheetFrameIncludingOddGutters() {
        val expectedByTotal = listOf(
            listOf(40, 80, 7, 11), listOf(11, 80, 40, 7),
            listOf(7, 11, 40, 80), listOf(40, 7, 11, 80),
        )
        val totalFrames = listOf(
            listOf(0, 1, 2, 3), listOf(1, 2, 3, 0),
            listOf(2, 3, 0, 1), listOf(3, 0, 1, 2),
        )
        for (chrome in 0..3) for (sheet in 0..3) {
            assertEquals(expectedByTotal[totalFrames[chrome][sheet]], ChromeInsetPolicy.safeInsets(
                listOf(0, 0, 7, 11), CornerRadii(topLeft = 100), 0f, 20f, chrome + sheet,
            ), "chrome=$chrome sheet=$sheet")
        }
    }

    @Test fun sourceOnlyEveryChromeInsetCallerReceivesItsActualFrameAndPhysicalEdges() {
        val screen = phase9Source("ui/PhosphorScreen.kt")
        assertTrue(screen.contains("CompositionLocalProvider(LocalChromeInsetQuadrant provides chromeQuadrant) {"))
        val chrome = screen.substringAfter("CompositionLocalProvider(LocalChromeInsetQuadrant provides chromeQuadrant) {")
        assertTrue(chrome.contains("Box(Modifier.fillMaxSize().uprightRotate(chromeQuadrant))"))
        assertTrue(chrome.contains(".windowInsetsPadding(chromeSafeDrawingInsets(18.dp, 18.dp))"))
        assertTrue(chrome.contains("StatusBand("))
        assertTrue(chrome.contains("Console("))
        val sheets = chrome.substringAfter("// Layer 2: sheets")
        assertTrue(sheets.contains("LocalChromeInsetQuadrant provides (chromeQuadrant + sheetQuadrant)"))
        assertTrue(sheets.contains("Box(Modifier.uprightRotate(sheetQuadrant))"))
        assertTrue(phase9Source("ui/Sheets.kt").contains("chromeSafeDrawingInsets(Dim.cardMarginH, Dim.cardMarginBottom)"))
        val console = phase9Source("ui/Console.kt")
        assertTrue(console.contains("chromeSafeDrawingInsets(16.dp, 6.dp)"))
        assertTrue(console.contains("chromeSafeDrawingInsets(Dim.cardMarginH, Dim.cardMarginBottom)"))
        val insets = phase9Source("ui/Insets.kt")
        assertTrue(insets.contains("LocalChromeInsetQuadrant = compositionLocalOf { 0 }"))
        assertTrue(insets.contains("appliedQuadrant: Int = LocalChromeInsetQuadrant.current"))
        assertTrue(insets.contains("val insets = ChromeInsetPolicy.safeInsets("))
        assertTrue(insets.contains("quadrant = appliedQuadrant"))
        // getLeft/getRight resolve physical edges using the actual layout direction.
        assertTrue(insets.contains("val layoutDirection = LocalLayoutDirection.current"))
        assertTrue(insets.contains("safeDrawing.getLeft(density, layoutDirection)"))
        assertTrue(insets.contains("safeDrawing.getRight(density, layoutDirection)"))
        assertTrue(insets.contains("WindowInsets(left = insets[0], top = insets[1], right = insets[2], bottom = insets[3])"))
        assertTrue(insets.contains("view.addOnLayoutChangeListener(listener)"))
        assertTrue(insets.contains("onDispose { view.removeOnLayoutChangeListener(listener) }"))
        // Source-only propagation guard, not Compose measurement or Android RTL/cutout execution.
    }
}
