package dev.phosphor.mobil3.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import java.io.File
import org.junit.Test
import kotlin.test.*
import dev.phosphor.mobil3.ui.StageGesturePolicy.ScopeFrame.*

/** Numeric production policy and source reachability. This does not execute Compose gestures. */
class StageGesturePolicyTest {
    private val root = Rect(0f, 0f, 400f, 800f)
    private val clear = listOf(Offset(200f, 300f))
    private val cardRect = Rect(100f, 500f, 300f, 600f)
    private val onCard = listOf(Offset(200f, 550f))
    private val card = StageChromeBounds.Card.Console

    private fun mounted(bounds: Rect = cardRect): Pair<StageChromeBounds, Any> {
        val chrome = StageChromeBounds()
        val owner = Any()
        chrome.mount(card, owner, 1000L)
        chrome.sample(card, owner, bounds, 1000L)
        return chrome to owner
    }

    @Test fun noTimestampDoesNotInventAStartupFreeze() {
        assertFalse(StageChromeBounds().blocks(clear, 24f, 0L))
    }

    @Test fun observationPreservesFinalMotionTimestampAndNeverExtendsTheGuard() {
        val (chrome, owner) = mounted()
        chrome.motion(card, owner, true, 2000L)
        chrome.motion(card, owner, false, 2100L)
        chrome.sample(card, owner, cardRect, 2200L)
        assertTrue(chrome.observation().contains("Console=2100,false,true,100.0,500.0,300.0,600.0"))
        repeat(5) { chrome.observation() }
        assertTrue(chrome.blocks(onCard, 24f, 2433L))
        assertFalse(chrome.blocks(clear, 24f, 2101L))
        chrome.dismiss(card, owner, 3000L)
        assertTrue(chrome.observation().contains("Console=3000,false,false,"))
        chrome.sample(card, Any(), cardRect, 3200L)
        assertTrue(chrome.blocks(onCard, 24f, 3333L))
        assertFalse(chrome.blocks(onCard, 24f, 3334L))
    }

    @Test fun aCardThatLeftGuardsItsPlaceThrough332And333ButNot334Milliseconds() {
        val (chrome, owner) = mounted()
        chrome.sample(card, owner, cardRect.translate(0f, -20f), 2000L)
        chrome.dismiss(card, owner, 2000L)
        assertTrue(chrome.blocks(onCard, 24f, 2332L))
        assertTrue(chrome.blocks(onCard, 24f, 2333L))
        assertFalse(chrome.blocks(onCard, 24f, 2334L))
    }

    @Test fun equalGeometryDoesNotExtendTheDeadline() {
        val (chrome, owner) = mounted()
        chrome.sample(card, owner, cardRect, 1333L)
        assertFalse(chrome.blocks(clear, 24f, 1334L))
    }

    @Test fun openingWithoutMeasurementFailsClosed() {
        val chrome = StageChromeBounds()
        chrome.mount(card, Any(), 1000L)
        assertTrue(chrome.blocks(clear, 24f, 5000L))
    }

    // Ben, 2027-01-01: "zooming in/out seems to be glitchy/laggy/not responsive". The bar's burn-in
    // walk, its coming and its going each refused every finger on the whole scope for a third of a second.
    @Test fun aBarThatMovesNeverTakesAFingerFromTheRestOfTheScope() {
        val (chrome, owner) = mounted()
        chrome.sample(card, owner, cardRect.translate(1f, 0f), 2000L)
        assertFalse(chrome.blocks(clear, 24f, 2001L))
        chrome.motion(card, owner, true, 3000L)
        chrome.sample(card, owner, cardRect.translate(0f, 9f), 3050L)
        assertFalse(chrome.blocks(clear, 24f, 3051L))
        assertTrue(chrome.blocks(onCard, 24f, 3051L))
        chrome.dismiss(card, owner, 3100L)
        assertFalse(chrome.blocks(clear, 24f, 3101L))
        assertTrue(chrome.blocks(onCard, 24f, 3101L))
    }

    // The phone is turned under a finger: its own space turned too, so it starts again once all is still.
    @Test fun aBarThatWentToAnotherEdgeStopsEveryFingerUntilItSettles() {
        for (elsewhere in listOf(Rect(300f, 100f, 400f, 700f), Rect(100f, 0f, 300f, 100f))) {
            val (chrome, owner) = mounted()
            chrome.sample(card, owner, elsewhere, 2000L)
            assertTrue(chrome.blocks(clear, 24f, 2333L))
            assertFalse(chrome.blocks(listOf(Offset(20f, 300f)), 24f, 2334L))
        }
    }

    @Test fun aZoomUnderWayIsJudgedOnlyWhereANewFingerLands() {
        val owner = source("ui/Gestures.kt").substringAfter("fun Modifier.stageGestures(").substringBefore("// The readout ribbon")
        assertTrue("if (!underWay) physicalPoints" in owner)
        assertTrue("pressed.filter { it.changedToDown() }.mapNotNull { host.physicalPosition(it.position) }" in owner)
        // It is under way only once the guard has let it through.
        val guard = owner.indexOf("if (scopeFrame != StageGesturePolicy.ScopeFrame.Apply)")
        assertTrue(Regex("underWay = true").findAll(owner).all { it.range.first > guard })
    }

    // Ben, 2027-01-01: "I would like the vibration when zooming removed".
    @Test fun aZoomNeverVibrates() {
        assertFalse("Haptics" in source("ui/Gestures.kt"))
    }

    @Test fun everyCardRetainsExitAndDisposalSettling() {
        for (slot in StageChromeBounds.Card.entries) {
            val chrome = StageChromeBounds()
            val owner = Any()
            chrome.mount(slot, owner, 1000L)
            chrome.sample(slot, owner, cardRect, 1000L)
            chrome.motion(slot, owner, true, 1500L)
            chrome.sample(slot, owner, cardRect.translate(10f, 20f), 2000L)
            assertTrue(chrome.blocks(onCard, 24f, 5000L))
            chrome.dismiss(slot, owner, 5000L)
            assertTrue(chrome.blocks(onCard, 24f, 5332L))
            assertTrue(chrome.blocks(onCard, 24f, 5333L))
            assertFalse(chrome.blocks(onCard, 24f, 5334L))
        }
    }

    @Test fun staleCardRemovalAndSamplingCannotEraseReplacement() {
        val chrome = StageChromeBounds()
        val old = Any()
        val replacement = Any()
        val card = StageChromeBounds.Card.Console
        chrome.mount(card, old, 1000L)
        chrome.sample(card, old, cardRect, 1000L)
        chrome.mount(card, replacement, 2000L)
        chrome.sample(card, replacement, cardRect, 2000L)
        chrome.dismiss(card, old, 3000L)
        chrome.sample(card, old, Rect.Zero, 3000L)
        chrome.motion(card, old, true, 3000L)
        assertTrue(chrome.blocks(listOf(Offset(200f, 550f)), 24f, 4000L))
        assertFalse(chrome.blocks(clear, 24f, 4000L))
    }

    @Test fun marginUsesPhysicalPixelsAtSeveralDensitiesAndInclusiveEdges() {
        for (density in listOf(1f, 2.625f, 3f)) {
            val (chrome, _) = mounted()
            val m = StageGesturePolicy.MARGIN_DP * density
            for (point in listOf(
                Offset(100f - m, 550f), Offset(300f + m, 550f),
                Offset(200f, 500f - m), Offset(200f, 600f + m),
                Offset(100f - m, 500f - m), Offset(300f + m, 600f + m),
            )) assertTrue(chrome.blocks(listOf(point), m, 2000L), "density=$density point=$point")
            for (point in listOf(
                Offset(100f - m - .01f, 550f), Offset(300f + m + .01f, 550f),
                Offset(200f, 500f - m - .01f), Offset(200f, 600f + m + .01f),
            )) assertFalse(chrome.blocks(listOf(point), m, 2000L))
        }
    }

    @Test fun anyPointerIncludingThirdAndPermutationsTouchesChrome() {
        val (chrome, _) = mounted()
        val inside = Offset(200f, 550f)
        for (index in 0..2) {
            val points = mutableListOf(Offset(10f, 300f), Offset(20f, 300f))
            points.add(index, inside)
            assertTrue(chrome.blocks(points, 24f, 2000L))
        }
    }

    @Test fun bottomBoundaryAndOvershootAreInclusiveAtAllDensities() {
        for (density in listOf(1f, 2.625f, 3f)) {
            val band = 88f * density
            assertTrue(StageGesturePolicy.bornInChromeBand(Offset(20f, 800f - band), 800f, band))
            assertTrue(StageGesturePolicy.bornInChromeBand(Offset(20f, 900f), 800f, band))
            assertFalse(StageGesturePolicy.bornInChromeBand(Offset(20f, 800f - band - .01f), 800f, band))
        }
    }

    @Test fun onlyBirthInTheBandRejectsAndItLatchesUntilANewSequence() {
        // Travel is not a test: a zoom born above the band keeps applying on every frame,
        // wherever its fingers go. The policy is never told where they are.
        val travelling = StageGesturePolicy.Sequence()
        repeat(4) { assertEquals(Apply, travelling.frame(true, false)) }
        assertFalse(travelling.edgeRejected)
        // A finger born in the band, first or later, ends the zoom until all-up.
        val sequence = StageGesturePolicy.Sequence()
        assertEquals(Apply, sequence.frame(true, false))
        sequence.rejectEdge()
        assertTrue(sequence.edgeRejected)
        repeat(3) { assertEquals(Blocked, sequence.frame(true, false)) }
        assertEquals(Apply, StageGesturePolicy.Sequence().frame(true, false))
        val owner = source("ui/Gestures.kt").substringAfter("fun Modifier.stageGestures(").substringBefore("// The readout ribbon")
        assertTrue("if (event.changes.any { it.changedToDown() && bornInBand(it.position) }) {" in owner)
    }

    // Ben, 2026-12-01, phone sideways with the chrome turned: drags born along the phone's
    // own bottom edge did nothing. The band follows the chrome, not the phone.
    @Test fun theBandFollowsTheChromeNotThePhone() {
        val gestures = source("ui/Gestures.kt")
        assertFalse("inBottomBand" in gestures)
        assertFalse("inBottomBand" in source("ui/StageGesturePolicy.kt"))
        val owner = gestures.substringAfter("fun Modifier.stageGestures(").substringBefore("// The readout ribbon")
        assertTrue("StageGesturePolicy.bornInChromeBand(at, size.height.toFloat(), bandPx)" in owner)
        assertTrue("val bottomCandidate = host.bottomPullArmed() && firstInBand" in owner)
        // The door reads the finger in chrome space, so "up" is the viewer's up.
        val door = owner.substringAfter("if (pressed.size == 1 && bottomCandidate) {").substringBefore("if (pressed.size >= 2 && (mode == 0 || mode == 1))")
        assertTrue("val travel = ch.position - first.position" in door)
        assertFalse("physical" in door)
        // The quarter-turned stage is 400 tall: its band is the last 88 of that, and the
        // phone's bottom edge (the far end of the stage's 800 width) is not in it.
        assertTrue(StageGesturePolicy.bornInChromeBand(Offset(400f, 399f), 400f, 88f))
        assertFalse(StageGesturePolicy.bornInChromeBand(Offset(799f, 200f), 400f, 88f))
        assertFalse(StageGesturePolicy.bornInChromeBand(Offset(1f, 200f), 400f, 88f))
    }

    @Test fun blockedToClearFrameIsBaselineOnlyThenMotionCanApply() {
        val sequence = StageGesturePolicy.Sequence()
        assertEquals(Apply, sequence.frame(true, false))
        repeat(3) { assertEquals(Blocked, sequence.frame(true, true)) }
        assertEquals(Rebase, sequence.frame(true, false))
        assertEquals(Apply, sequence.frame(true, false))
        assertEquals(Blocked, sequence.frame(false, false))
        assertEquals(Rebase, sequence.frame(true, false))
    }

    @Test fun slowUpwardPullIntentIsIndependentOfScopeRejection() {
        val sequence = StageGesturePolicy.Sequence()
        sequence.rejectEdge()
        assertEquals(Blocked, sequence.frame(true, true))
        assertFalse(StageGesturePolicy.upwardPull(Offset(0f, -5f), 10f))
        assertTrue(StageGesturePolicy.upwardPull(Offset(0f, -11f), 10f))
        assertFalse(StageGesturePolicy.upwardPull(Offset(0f, 20f), 10f))
        assertFalse(StageGesturePolicy.upwardPull(Offset(30f, -20f), 10f))
        assertEquals(Blocked, sequence.frame(true, false))
    }

    @Test fun soleCallerMapsAllPressedPointersAndGuardsEveryScopeMutation() {
        val screen = source("ui/PhosphorScreen.kt")
        assertEquals(1, Regex("\\.stageGestures\\(").findAll(screen).count())
        assertTrue("val stageGeometry = remember { StageGeometry() }" in screen)
        assertTrue(screen.indexOf("val stageGeometry =") < screen.indexOf(".onGloballyPositioned { stageGeometry.stage = it }"))
        assertTrue("stageGeometry.position(stageGeometry.stage, local)" in screen)
        assertTrue("stageGeometry.refresh(now)" in screen)
        assertTrue("stageGeometry.bounds.blocks(" in screen)
        val owner = source("ui/Gestures.kt").substringAfter("fun Modifier.stageGestures(").substringBefore("fun Modifier.bottomBloomOverscroll")
        assertTrue("val policy = StageGesturePolicy.Sequence()" in owner)
        assertTrue("pressed.mapNotNull { host.physicalPosition(it.position) }" in owner)
        assertTrue("physicalPoints.size == pressed.size" in owner)
        val guard = owner.indexOf("if (scopeFrame != StageGesturePolicy.ScopeFrame.Apply)")
        assertTrue(guard > 0)
        for (setter in listOf("host.setGainAbsolute(")) {
            assertTrue(owner.indexOf(setter) > guard, setter)
        }
        val rebase = owner.substringAfter("if (scopeFrame != StageGesturePolicy.ScopeFrame.Apply)").substringBefore("val a = pressed[0].position")
        for (baseline in listOf("gain = host.currentGain()", "origin = pressed[0].position", "pinchScale.reset((pressed[0].position - pressed[1].position).getDistance())", "continue")) {
            assertTrue(baseline in rebase, baseline)
        }
        assertFalse("physicalOrigin =" in rebase)
    }

    @Test fun mode6PrecedesScopeGuardAndMultitouchRetiresWithoutTakeover() {
        val owner = source("ui/Gestures.kt").substringAfter("fun Modifier.stageGestures(").substringBefore("fun Modifier.bottomBloomOverscroll")
        assertTrue(owner.indexOf("StageGesturePolicy.upwardPull(travel, slop)") < owner.indexOf("if (scopeFrame !="))
        assertTrue("host.bottomPullArmed() &&" in owner)
        assertTrue("pressed.size >= 2 && (bottomCandidate || mode == 6)" in owner)
        val cancel = owner.substringAfter("pressed.size >= 2 && (bottomCandidate || mode == 6)").substringBefore("val physicalPoints")
        assertTrue("host.cancelBottomChromePull()" in cancel)
        assertTrue("mode = 7" in cancel)
        assertTrue("if (pressed.size == 1 && mode == 2) mode = 7" in cancel)
        assertTrue("if (mode == 7)" in cancel)
        assertTrue("host.releaseBottomChromePull(velocity.calculateVelocity().y)" in owner)
        assertTrue("physicalOrigin.y <= physicalRoot.top + Dim.topGestureBand.toPx()" in owner)
        assertFalse("size.height - Dim.bottomGestureBand" in owner)
    }

    @Test fun realCardsReportAfterTheirTransformsAndBeforePadding() {
        val screen = source("ui/PhosphorScreen.kt")
        assertTrue("reference.localPositionOf(source, point)" in screen)
        assertTrue("Offset.Zero, Offset(w, 0f), Offset(w, h), Offset(0f, h)" in screen)
        assertTrue("takeIf { it.isAttached }" in screen)
        assertTrue("onDispose { geometry.dismiss(card, measurement) }" in screen)
        assertTrue("while (currentMoving)" in screen)
        assertTrue("chromeMoving = transition.isRunning" in screen)
        val console = source("ui/Console.kt")
        // The plate reports its bounds before it draws or takes its upward pull.
        assertTrue(console.indexOf("StageChromeBounds.Card.Console") in 0 until console.indexOf(".barPlate(bar, clock"))
        assertTrue(console.indexOf(".barPlate(bar, clock") < console.indexOf(".playBarSwipeUp(onSettingsSwipe, settingsPullHost)"))
        assertEquals(listOf("Console"), StageChromeBounds.Card.entries.map { it.name })
    }

    // Ben, 2026-12-01: "I don't want any swipe shortcut other than the one outlined in settings."
    @Test fun theScopeHasNoShortcutThatSettingsDoesNotName() {
        val gestures = source("ui/Gestures.kt")
        val host = gestures.substringAfter("interface StageGestureHost {").substringBefore("}")
        // The stage can move the zoom and pull the console up. It cannot reach mode or glow.
        for (gone in listOf("modeStep", "Glow", "setMode", "setGlow")) assertFalse(gone in host, gone)
        val owner = gestures.substringAfter("fun Modifier.stageGestures(").substringBefore("// The readout ribbon")
        for (gone in listOf("modeStep", "glow", "mode = 4", "mode = 5", "travel.x < 0f")) {
            assertFalse(gone in owner, gone)
        }
        // The one tap shortcut is the one SETTINGS names, and it is off when that key is off.
        val screen = source("ui/PhosphorScreen.kt")
        assertEquals(1, Regex("onDoubleTap").findAll(screen).count())
        assertTrue("onDoubleTap = if (state.doubleTapPlayback) {" in screen)
        assertFalse("onLongPress" in screen)
        assertTrue("DOUBLE TAP PLAYBACK" in source("ui/Sheets.kt"))
    }

    // The title is the door to the player it mirrors; no separate key adds height to its line.
    @Test fun theTrackTitleIsThePlayerKey() {
        val console = source("ui/Console.kt").substringAfter("fun Console(").substringBefore("fun BenchPost(")
        assertFalse("PLAYER" in console)
        val title = console.substringAfter("state.trackTitle?.let { title ->").substringBefore("if (state.seekable")
        assertTrue("val opensPlayer = capture && state.captureCanOpenPlayer" in title)
        assertTrue("if (opensPlayer) Modifier.clickable(" in title)
        assertTrue("onOpenPlayer()" in title)
        assertFalse("FlatKey(" in title)
        assertEquals(1, Regex("onOpenPlayer\\(\\)").findAll(console).count())
    }

    @Test fun aTouchBornInTheChromesBottomBandNeverReachesTheScope() {
        val band = 88f
        // Chrome space, any rotation: the stage is 800 tall, the band is its last 88.
        assertTrue(StageGesturePolicy.bornInChromeBand(Offset(200f, 712f), 800f, band))
        assertTrue(StageGesturePolicy.bornInChromeBand(Offset(200f, 799f), 800f, band))
        assertFalse(StageGesturePolicy.bornInChromeBand(Offset(200f, 711f), 800f, band))
        assertFalse(StageGesturePolicy.bornInChromeBand(Offset(200f, 400f), 0f, band))
        // Landscape: the chrome's bottom is the phone's side, so the touch is nowhere near
        // the physical bottom band. Born in the chrome band, it still stays out of the
        // scope for the whole sequence, wherever the finger travels.
        val sequence = StageGesturePolicy.Sequence()
        sequence.rejectEdge()
        assertTrue(sequence.edgeRejected)
        repeat(2) { assertEquals(Blocked, sequence.frame(true, false)) }
        // A fresh sequence born above the band zooms as before.
        assertEquals(Apply, StageGesturePolicy.Sequence().frame(true, false))
    }

    @Test fun chromeBandIsJudgedOnceAtTheFirstTouchBeforeAnyFrame() {
        val owner = source("ui/Gestures.kt").substringAfter("fun Modifier.stageGestures(")
        val born = owner.indexOf("StageGesturePolicy.bornInChromeBand(")
        assertTrue(born > 0)
        assertEquals(1, Regex("StageGesturePolicy\\.bornInChromeBand\\(").findAll(owner).count())
        assertTrue("val firstInBand = bornInBand(first.position)" in owner)
        assertTrue("if (firstInBand) policy.rejectEdge()" in owner)
        assertTrue(born < owner.indexOf("policy.frame("))
        assertTrue(owner.indexOf("policy.rejectEdge()") < owner.indexOf("if (scopeFrame !="))
    }

    @Test fun aRestingThumbOnOpenScopeRaisesTheDialATapLeavesItToTheBarAndNowhereElse() {
        assertTrue(StageGesturePolicy.raisesDial(StageGesturePolicy.ScopeFrame.Apply))
        assertFalse(StageGesturePolicy.raisesDial(StageGesturePolicy.ScopeFrame.Blocked))
        assertFalse(StageGesturePolicy.raisesDial(StageGesturePolicy.ScopeFrame.Rebase))
        // Chrome under the finger, the bottom band and unknown geometry are all Blocked.
        assertFalse(StageGesturePolicy.raisesDial(StageGesturePolicy.Sequence().frame(true, true)))
        assertFalse(StageGesturePolicy.raisesDial(StageGesturePolicy.Sequence().frame(false, false)))
        assertFalse(StageGesturePolicy.raisesDial(StageGesturePolicy.Sequence().apply { rejectEdge() }.frame(true, false)))
        assertTrue(StageGesturePolicy.raisesDial(StageGesturePolicy.Sequence().frame(true, false)))
        val owner = source("ui/Gestures.kt").substringAfter("fun Modifier.stageGestures(").substringBefore("// The readout ribbon")
        // Judged on the first touch's own frame, after the top band has left and before any travel.
        val owed = owner.indexOf("val openScope = StageGesturePolicy.raisesDial(firstFrame)")
        assertTrue(owed > owner.indexOf("return@awaitEachGesture"))
        assertTrue(owed > owner.indexOf("val firstFrame = policy.frame("))
        assertTrue(owed < owner.indexOf("try {"))
        assertTrue(owner.indexOf("var dialOwed = openScope") in owed until owner.indexOf("try {"))
        // Ben, 2026-12-05: "the gain controls pop up before the player bar". The touch
        // itself raises nothing; only a thumb that outstays a tap does, from inside the wait.
        assertFalse("if (StageGesturePolicy.raisesDial(firstFrame)) ribbon.holdZoom(" in owner)
        val wait = owner.indexOf("StageGesturePolicy.dialWaitMs(first.uptimeMillis, SystemClock.uptimeMillis())")
        val rest = owner.indexOf("if (!ribbon.zoomHeld) ribbon.holdZoom(host.currentGain())")
        assertTrue(wait > owner.indexOf("try {"))
        assertTrue(owner.indexOf("withTimeoutOrNull(wait) { awaitPointerEvent() }") in wait until rest)
        assertTrue(owner.indexOf("dialOwed = false") in wait until rest)
        assertTrue(rest < owner.indexOf("val pressed = event.changes.filter { it.pressed }", wait))
        assertEquals(150L, StageGesturePolicy.DIAL_REST_MS)
        assertEquals(150L, StageGesturePolicy.dialWaitMs(downMs = 1000L, nowMs = 1000L))
        assertEquals(1L, StageGesturePolicy.dialWaitMs(downMs = 1000L, nowMs = 1149L))
        assertEquals(0L, StageGesturePolicy.dialWaitMs(downMs = 1000L, nowMs = 1150L))
        assertTrue(StageGesturePolicy.dialWaitMs(downMs = 1000L, nowMs = 1400L) < 0L)
        // A finger already down when the chrome settles gets it then, behind the scope guard,
        // and never ahead of a rest that is still being waited out.
        val late = owner.indexOf("if (!dialOwed && !ribbon.zoomHeld) ribbon.holdZoom(host.currentGain())")
        assertTrue(late > owner.indexOf("if (scopeFrame != StageGesturePolicy.ScopeFrame.Apply)"))
        assertTrue(late < owner.indexOf("val a = pressed[0].position"))
        // The lift: a still touch on open scope was a tap and hands the dial to the bar.
        val lift = owner.substringAfter("} finally {")
        assertTrue("if (StageGesturePolicy.wasTap(openScope, finishedNormally, mode)) ribbon.dropZoom()" in lift)
        assertTrue("else ribbon.releaseZoom()" in lift)
        assertTrue(StageGesturePolicy.wasTap(openScope = true, finished = true, mode = 0))
        assertFalse(StageGesturePolicy.wasTap(openScope = false, finished = true, mode = 0))
        assertFalse(StageGesturePolicy.wasTap(openScope = true, finished = false, mode = 0))
        for (mode in listOf(1, 2, 6, 7)) {
            assertFalse(StageGesturePolicy.wasTap(openScope = true, finished = true, mode = mode))
        }
    }

    private fun source(path: String): String = phase8Source(path)
}

internal fun phase8Source(path: String): String {
    var directory = File("").absoluteFile
    repeat(5) {
        for (prefix in listOf("app/src/main/kotlin/dev/phosphor/mobil3/", "src/main/kotlin/dev/phosphor/mobil3/")) {
            val candidate = File(directory, prefix + path)
            if (candidate.isFile) return candidate.readText()
        }
        directory = directory.parentFile ?: directory
    }
    error("Source unavailable: $path. Fix: run from the project Gradle wrapper.")
}
