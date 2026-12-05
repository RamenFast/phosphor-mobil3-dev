package dev.phosphor.mobil3.ui

import android.content.res.Configuration
import android.os.SystemClock
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.util.VelocityTrackerAddPointsFix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.phosphor.mobil3.PhosphorNative
import dev.phosphor.mobil3.AcceptanceTrace
import kotlinx.coroutines.delay

/** Layout handles stay at this boundary. The arbiter sees only root-space numbers. */
internal class StageGeometry {
    var root: LayoutCoordinates? = null
    var stage: LayoutCoordinates? = null
    val bounds = StageChromeBounds()
    class Measurement { var coordinates: LayoutCoordinates? = null }
    private val cards = arrayOfNulls<Measurement>(StageChromeBounds.Card.entries.size)

    fun rootBounds(): Rect? = root?.takeIf { it.isAttached }?.let {
        Rect(0f, 0f, it.size.width.toFloat(), it.size.height.toFloat())
    }

    fun position(coordinates: LayoutCoordinates?, point: Offset): Offset? {
        val reference = root?.takeIf { it.isAttached } ?: return null
        val source = coordinates?.takeIf { it.isAttached } ?: return null
        return reference.localPositionOf(source, point)
    }

    fun mount(card: StageChromeBounds.Card, measurement: Measurement) {
        cards[card.ordinal] = measurement
        bounds.mount(card, measurement, SystemClock.uptimeMillis())
    }

    fun sample(card: StageChromeBounds.Card, measurement: Measurement, now: Long) {
        val coordinates = measurement.coordinates?.takeIf { it.isAttached } ?: return
        val w = coordinates.size.width.toFloat()
        val h = coordinates.size.height.toFloat()
        val corners = listOf(Offset.Zero, Offset(w, 0f), Offset(w, h), Offset(0f, h))
            .map { position(coordinates, it) ?: return }
        bounds.sample(card, measurement, Rect(
            corners.minOf { it.x }, corners.minOf { it.y },
            corners.maxOf { it.x }, corners.maxOf { it.y },
        ), now)
    }

    fun refresh(now: Long) {
        StageChromeBounds.Card.entries.forEach { card ->
            cards[card.ordinal]?.let { sample(card, it, now) }
        }
    }

    fun dismiss(card: StageChromeBounds.Card, measurement: Measurement) {
        val now = SystemClock.uptimeMillis()
        sample(card, measurement, now)
        bounds.dismiss(card, measurement, now)
        measurement.coordinates = null
        if (cards[card.ordinal] === measurement) cards[card.ordinal] = null
    }
}

internal val LocalStageGeometry = compositionLocalOf<StageGeometry?> { null }

/** Samples layer-only motion during its existing transition, including final placement. */
@Composable
internal fun Modifier.stageChromeBounds(
    card: StageChromeBounds.Card,
    moving: Boolean,
    motionValue: Any? = null,
): Modifier {
    val geometry = LocalStageGeometry.current ?: return this
    val measurement = remember(geometry, card) { StageGeometry.Measurement() }
    val currentMoving by rememberUpdatedState(moving)
    DisposableEffect(geometry, measurement) {
        geometry.mount(card, measurement)
        onDispose { geometry.dismiss(card, measurement) }
    }
    SideEffect { geometry.bounds.motion(card, measurement, moving, SystemClock.uptimeMillis()) }
    LaunchedEffect(geometry, measurement, moving, motionValue) {
        do {
            withFrameNanos { geometry.sample(card, measurement, SystemClock.uptimeMillis()) }
        } while (currentMoving)
        // Frame callbacks precede layout. One more frame reads the final applied layer.
        withFrameNanos { geometry.sample(card, measurement, SystemClock.uptimeMillis()) }
    }
    return onGloballyPositioned {
        measurement.coordinates = it
        geometry.sample(card, measurement, SystemClock.uptimeMillis())
    }
}

// What the chrome can ask the host to do. Keeps Compose free of Android service plumbing.
interface ScopeActions {
    fun togglePlay()
    fun openFile()
    fun exportSettings()
    fun importSettings()
    fun startMic()
    fun startCapture()
    fun startStandardCapture() {}
    fun setRootCapture(enabled: Boolean) {}
    fun openRootManager() {}
    fun stopLive()
    fun captureConsentNeeded(): Boolean
    fun next()
    fun prev()
    /** Capture only: bring the app that is playing to the front. */
    fun openCapturePlayer() {}
    /** The loudest frame energy since the last call; the zoom dial reads it while it is up. */
    fun dialLevel(): Float = 0f
    /**
     * The same measure for the bar, read once a frame while the bar is up. A host with no
     * ear answers [BarSignal.UNHEARD], and the bar is then simply lit while sound flows.
     */
    fun barLevel(): Float = BarSignal.UNHEARD
    /** Where the scope stands on the glass, in px; no width or no height is the whole glass. */
    fun setScopeRect(x: Int, y: Int, width: Int, height: Int) {}
    fun seekTo(ms: Long)
    fun setMode(index: Int)
    fun setBeam(index: Int)
    fun tapLightRandom()
    fun setCaptureOnStartup(on: Boolean)
    fun setFps(value: Int)
    fun setOversample(n: Int)
    fun setRoom(room: Palette)
    fun setFocus(focus: Float)
    fun setCustomBeam(colors: List<androidx.compose.ui.graphics.Color>, count: Int)
    fun setBeamCycle(seconds: Float, perTrack: Boolean)
    fun setCycleOn(on: Boolean)
    fun setBeamEnergy(e: Float)
    fun setGlow(g: Float)
    fun tapBeamRandom()
    fun setBeamRandomRange(lo: Float, hi: Float)
    fun tapGlowRandom()
    fun setGlowRandomRange(lo: Float, hi: Float)
    fun setGrid(on: Boolean)
    fun setGridData(on: Boolean)
    fun setChannelMarks(on: Boolean)
    fun setGainAuto(on: Boolean)
    fun setViewLock(on: Boolean)
    fun setHudMode(mode: Int)
    fun setFullscreen(on: Boolean)
    fun setFixedBrightness(on: Boolean)
    fun setFixedBrightnessLevel(level: Float)
    fun setHdrBeam(on: Boolean)
    fun setHdrBoost(boost: Float)
    fun setLingerBackground(on: Boolean)
    fun setControlsAlwaysVisible(on: Boolean)
    fun setPipAutoEnter(on: Boolean)
    fun enterPictureInPicture()
    fun setDoubleTapPlayback(on: Boolean)
    fun openCaptureMetadataSettings()
    fun openLink(url: String)
    fun markBestiaryFound()
    fun isScopeRotationLocked(): Boolean
    fun setScopeRotationLocked(locked: Boolean)
    fun isUiPlacementLocked(): Boolean
    fun lockedUiLandscape(): Boolean
    fun setUiPlacementLocked(locked: Boolean)
    fun epilepsyAcknowledged(): Boolean
    fun ackEpilepsy()
    fun setGainAbsolute(g: Float)
    fun openFolder()
    fun jumpToQueue(index: Int)
    fun makeSurface(): SurfaceView
}

@Composable
fun PhosphorScreen(state: ScopeUiState, actions: ScopeActions, reduced: Boolean) {
    // Room changes crossfade palette slots; beam-color updates within one room stay immediate.
    val target = state.room
    var fromRoom by remember { mutableStateOf(target) }
    var lastShown by remember { mutableStateOf(target) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(target.id) {
        if (lastShown.id != target.id) {
            fromRoom = lastShown
            if (reduced) {
                fade.snapTo(1f)
            } else {
                fade.snapTo(0f)
                fade.animateTo(1f, tween(Motion.room, easing = LinearEasing))
            }
        }
    }
    val t = fade.value
    val p = if (t >= 1f) target else fromRoom.lerpTo(target, smoothstep(t))
    SideEffect { lastShown = p }
    val style = (if (t >= 0.5f) target else fromRoom).style.overridden(state.styleOverride)
    val view = LocalView.current
    val density = LocalDensity.current
    val actualLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // Saved choices may change during import while Android holds the presentation.
    val rotation = state.rotationPresentation
    val uiLocked = rotation.uiPlacementLocked
    val chromeQuadrant = rotation.chromeQuadrant
    // Android may ignore an orientation request. Layout follows the observed frame.
    val chromeLandscape = RotationDetent.chromeLandscape(rotation, actualLandscape)
    // A flick on turned content is measured in the content's own space, so SETTINGS
    // coasts the way the finger went. Upright, Compose's own reading stays as it ships.
    val contentTurned = RotationDetent.contentTurned(chromeQuadrant, uiLocked, state.uprightQuadrant)
    SideEffect { readFlicksInContentSpace(contentTurned) }
    var consoleVisible by remember { mutableStateOf(true) }
    val consoleShown = ControlsVisibilityPolicy.visible(consoleVisible, state.controlsAlwaysVisible)
    LaunchedEffect(state.controlsAlwaysVisible) {
        if (state.controlsAlwaysVisible) consoleVisible = true
    }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    // A key's room is not a sheet: the bar stays up under it, and the same key closes it.
    var keyRoom by remember { mutableStateOf(KeyRoom.NONE) }
    var keyRoomClose by remember { mutableIntStateOf(0) }
    val barLink = remember { BarLink() }
    // The manual is the one sheet left, and it takes the glass whole: a key's room steps out for it.
    LaunchedEffect(sheet) { if (sheet != Sheet.NONE) keyRoom = KeyRoom.NONE }
    var manualFromRoom by remember { mutableStateOf(KeyRoom.NONE) } // the key's room MANUAL returns to
    var settingsPullActive by remember { mutableStateOf(false) }
    var bottomEdgePullActive by remember { mutableStateOf(false) }
    var rootHeightPx by remember { mutableIntStateOf(0) }
    var consoleHeightPx by remember { mutableIntStateOf(0) }
    var focusValue by remember { mutableFloatStateOf(0.3f) }
    // The settings glass outlives its room, so the faders key brings back the door that was open.
    val settingsGlass = remember { DoorGlassState() }
    val glassCover = remember { GlassCover() }
    val ribbon = remember { RibbonState() }
    // The dial's figure is the measured zoom whenever no finger is setting it.
    LaunchedEffect(state.gain, state.autoGain, ribbon.zoomHeld) {
        if (ZoomDialMath.follows(ribbon.zoomHeld, state.autoGain)) ribbon.zoom = state.gain
    }
    // With double-tap armed the bar answers a tap only once the second tap's chance is over.
    val tapAnswerMs = if (state.doubleTapPlayback) LocalViewConfiguration.current.doubleTapTimeoutMillis else 0L
    SideEffect { ribbon.tapAnswerMs = tapAnswerMs }
    val stageGeometry = remember { StageGeometry() }
    val currentActions by rememberUpdatedState(actions)
    // The scope steps aside for a key's room and takes the whole glass back as the room leaves.
    // Each change starts the trail over, so the step back goes at once and a pane is followed
    // only once it has held still: briefly as a room opens, longer while the scope stands aside.
    val scopeAside = remember(stageGeometry) { ScopeAsideState(stageGeometry) }
    val scopeSeat = scopeAside.seat
    var scopeRect by remember { mutableStateOf<IntRect?>(null) }
    LaunchedEffect(scopeSeat) {
        if (scopeSeat != null) delay(if (scopeRect != null) ScopeAside.SETTLE_MS else ScopeAside.OPEN_MS)
        currentActions.setScopeRect(
            scopeSeat?.left ?: 0, scopeSeat?.top ?: 0, scopeSeat?.width ?: 0, scopeSeat?.height ?: 0,
        )
        scopeRect = scopeSeat
    }
    val revealScope = rememberCoroutineScope()
    val settingsReveal = remember(revealScope) { PullRevealState(revealScope) }
    val currentStyle = rememberUpdatedState(style)
    val currentReduced = rememberUpdatedState(reduced)
    val flickVelocityPx = with(density) { Dim.chromeFlickVelocity.toPx() }

    // Predictive back peels one layer at a time: sheet → console → system.
    BackHandler(enabled = sheet != Sheet.NONE) { sheet = Sheet.NONE }
    BackHandler(enabled = sheet == Sheet.NONE && consoleShown && !state.controlsAlwaysVisible) {
        consoleVisible = ControlsVisibilityPolicy.afterHide(state.controlsAlwaysVisible)
    }

    // Console auto-hides 4 s after the last finger leaves it (burn-in + clean stage). A
    // finger resting on the bar holds it up, so a long scrub is never cut off under the thumb.
    // A key's room standing open holds it up too: the key that closes the room is on the bar.
    var barHeld by remember { mutableStateOf(false) }
    LaunchedEffect(consoleShown, sheet, keyRoom, barHeld, state.controlsVisibilityRevision) {
        val revision = state.controlsVisibilityRevision
        if (ControlsVisibilityPolicy.countsDown(
                consoleShown, sheet != Sheet.NONE || keyRoom != KeyRoom.NONE, barHeld, state.controlsAlwaysVisible,
            )) {
            delay(4000)
            if (ControlsVisibilityPolicy.timeoutCanHide(
                    state.controlsAlwaysVisible, revision, state.controlsVisibilityRevision,
                )) consoleVisible = ControlsVisibilityPolicy.afterHide(state.controlsAlwaysVisible)
        }
    }

    val sheetActions = remember(actions) {
        object : SheetActions {
            override fun openFile() = actions.openFile()
            override fun exportSettings() = actions.exportSettings()
            override fun importSettings() = actions.importSettings()
            override fun startMic() = actions.startMic()
            override fun startCapture() = actions.startCapture()
            override fun startStandardCapture() = actions.startStandardCapture()
            override fun setRootCapture(enabled: Boolean) = actions.setRootCapture(enabled)
            override fun openRootManager() = actions.openRootManager()
            override fun stopLive() = actions.stopLive()
            override fun captureConsentNeeded() = actions.captureConsentNeeded()
            override fun setFps(value: Int) = actions.setFps(value)
            override fun setOversample(n: Int) = actions.setOversample(n)
            override fun setGainAbsolute(g: Float) = actions.setGainAbsolute(g)
            override fun setGainAuto(on: Boolean) = actions.setGainAuto(on)
            override fun setViewLock(on: Boolean) = actions.setViewLock(on)
            override fun setBeamEnergy(e: Float) = actions.setBeamEnergy(e)
            override fun setGlow(g: Float) = actions.setGlow(g)
            override fun tapBeamRandom() = actions.tapBeamRandom()
            override fun setBeamRandomRange(lo: Float, hi: Float) =
                actions.setBeamRandomRange(lo, hi)
            override fun tapGlowRandom() = actions.tapGlowRandom()
            override fun setGlowRandomRange(lo: Float, hi: Float) =
                actions.setGlowRandomRange(lo, hi)
            override fun setGrid(on: Boolean) = actions.setGrid(on)
            override fun setGridData(on: Boolean) = actions.setGridData(on)
            override fun setChannelMarks(on: Boolean) = actions.setChannelMarks(on)
            override fun setHudMode(mode: Int) = actions.setHudMode(mode)
            override fun setFullscreen(on: Boolean) = actions.setFullscreen(on)
            override fun setFixedBrightness(on: Boolean) = actions.setFixedBrightness(on)
            override fun setFixedBrightnessLevel(level: Float) = actions.setFixedBrightnessLevel(level)
            override fun setHdrBeam(on: Boolean) = actions.setHdrBeam(on)
            override fun setHdrBoost(boost: Float) = actions.setHdrBoost(boost)
            override fun setLingerBackground(on: Boolean) = actions.setLingerBackground(on)
            override fun setControlsAlwaysVisible(on: Boolean) = actions.setControlsAlwaysVisible(on)
            override fun setPipAutoEnter(on: Boolean) = actions.setPipAutoEnter(on)
            override fun enterPictureInPicture() = actions.enterPictureInPicture()
            override fun setDoubleTapPlayback(on: Boolean) = actions.setDoubleTapPlayback(on)
            override fun openCaptureMetadataSettings() = actions.openCaptureMetadataSettings()
            override fun isScopeRotationLocked() = actions.isScopeRotationLocked()
            override fun setScopeRotationLocked(locked: Boolean) =
                actions.setScopeRotationLocked(locked)
            override fun isUiPlacementLocked() = actions.isUiPlacementLocked()
            override fun setUiPlacementLocked(locked: Boolean) =
                actions.setUiPlacementLocked(locked)
            override fun setRoom(room: Palette) = actions.setRoom(room)
            override fun openLight() { }
            override fun openManual() { }
            override fun openLink(url: String) = actions.openLink(url)
            override fun openFolder() = actions.openFolder()
            override fun jumpToQueue(index: Int) = actions.jumpToQueue(index)
        }
    }

    // Stable gesture hosts survive the recomposition triggered by beginning a pull.
    // Their current style, motion setting and applied frame use updated state holders.
    val settingsPullHost = remember(settingsReveal) {
        object : PullGestureHost {
            private var ignored = false

            override fun begin() {
                // The glass already standing has nothing to be pulled up.
                ignored = currentReduced.value || sheet != Sheet.NONE || keyRoom == KeyRoom.SETTINGS
                if (ignored) return
                // The glass rises from behind the plate along the chrome's own height. Its pane
                // gives the true travel as soon as it is measured.
                settingsReveal.setTravelPx(
                    if (rootHeightPx > 0) rootHeightPx * 0.82f else with(density) { 560.dp.toPx() }
                )
                settingsReveal.begin(resetClosed = true)
                settingsPullActive = true
                keyRoom = KeyRoom.SETTINGS
            }

            override fun dragBy(upwardDeltaPx: Float) {
                if (!ignored) settingsReveal.dragBy(upwardDeltaPx)
            }

            override fun release(verticalVelocityPxPerSecond: Float) {
                if (ignored) return
                settingsReveal.settleFromRelease(
                    verticalVelocityPxPerSecond,
                    flickVelocityPx,
                    currentStyle.value,
                    currentReduced.value,
                ) { open ->
                    settingsPullActive = false
                    if (!open && keyRoom == KeyRoom.SETTINGS) keyRoom = KeyRoom.NONE
                }
            }

            override fun cancel() {
                if (ignored) return
                settingsReveal.settleTo(
                    false, currentStyle.value, currentReduced.value,
                ) {
                    settingsPullActive = false
                    if (keyRoom == KeyRoom.SETTINGS) keyRoom = KeyRoom.NONE
                }
            }
        }
    }
    CompositionLocalProvider(
        LocalReducedMotion provides reduced,
        LocalRoomStyle provides style,
        LocalChromeLandscape provides chromeLandscape,
        LocalUiPlacementLocked provides uiLocked,
        LocalUiUpright provides state.uprightQuadrant,
        LocalStageGeometry provides stageGeometry,
        LocalScopeAside provides scopeAside,
        LocalGlassCover provides glassCover,
    ) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { stageGeometry.root = it }) {
            // Layer 0: the scope, full-bleed under everything. NEVER rotated by the
            // chrome container — the SurfaceView owns its own beam-rotation verb.
            AndroidView(factory = { actions.makeSurface() }, modifier = Modifier.fillMaxSize())

            // Picture-in-picture shows only the scope.
            if (state.pip) return@Box

            // Layer 0¼: the LEFT · RIGHT marks, in the scope's own space like the scope itself.
            ChannelMarksOverlay(state, p, Modifier.inScopeRect(scopeRect))

          // The chrome overlay — band, console, sheets, ribbon, stage — as one
          // unit. In the NEW mode it rotates to gravity around the pinned scope; the
          // custom layout swaps constraints on odd quadrants so the chrome lays out in
          // the transposed frame and pointer input stays correctly transformed. rootHeightPx
          // is measured INSIDE the container, so the settings pull travels in chrome space.
          CompositionLocalProvider(LocalChromeInsetQuadrant provides chromeQuadrant) {
          Box(Modifier.fillMaxSize().uprightRotate(chromeQuadrant)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { rootHeightPx = it.height }
            ) {
            // Layer 0.5: the stage — gesture arbiter (drags/pinches) + tap layer.
            // Sits BELOW the console so console controls win hit-testing in their bounds.
            if (sheet == Sheet.NONE || bottomEdgePullActive) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { stageGeometry.stage = it }
                        .stageGestures(
                            remember(actions, state, style.motion, reduced) {
                                object : StageGestureHost {
                                    private var edgeTravelPx = 0f
                                    private var settingsHandedOff = false

                                    override fun physicalPosition(local: Offset) =
                                        stageGeometry.position(stageGeometry.stage, local)
                                    override fun physicalBounds() = stageGeometry.rootBounds()
                                    override fun chromeBlocks(points: List<Offset>, now: Long): Boolean {
                                        stageGeometry.refresh(now)
                                        return stageGeometry.bounds.blocks(
                                            points, with(density) { StageGesturePolicy.MARGIN_DP.dp.toPx() }, now,
                                        ).also { blocked ->
                                            AcceptanceTrace.record("chrome") {
                                                "evaluated_ms=$now blocked=$blocked ${stageGeometry.bounds.observation()}"
                                            }
                                        }
                                    }

                                    override fun currentGain() = state.gain
                                    override fun setGainAbsolute(g: Float) = actions.setGainAbsolute(g)
                                    // Only the explicit VIEW LOCK refuses gestures. A pinch
                                    // while AUTO-GAIN is armed is a manual takeover — the
                                    // setGainAbsolute path below disarms auto, same as the
                                    // Auto-gain owns the viewport and blocks manual gain gestures.
                                    override fun gainLocked() = state.viewLock
                                    override fun gainAutoArmed() = state.autoGain
                                    // The console owns its upward swipe while visible. Once it
                                    // settles away, only a one-finger pull born in the chrome's
                                    // own bottom band may summon it; gain
                                    // keep every other clearly classified stage drag.
                                    override fun bottomPullArmed() =
                                        !ControlsVisibilityPolicy.visible(consoleVisible, state.controlsAlwaysVisible)
                                    override fun beginBottomChromePull() {
                                        edgeTravelPx = 0f
                                        settingsHandedOff = false
                                        bottomEdgePullActive = true
                                        consoleVisible = true
                                    }
                                    override fun dragBottomChromePull(
                                        upwardDeltaPx: Float,
                                    ) {
                                        val delta = upwardDeltaPx.coerceAtLeast(-edgeTravelPx)
                                        edgeTravelPx = (edgeTravelPx + delta).coerceAtLeast(0f)
                                        val handoffAt = maxOf(
                                            consoleHeightPx * 0.72f,
                                            with(density) { 96.dp.toPx() },
                                        )
                                        if (!settingsHandedOff && edgeTravelPx >= handoffAt) {
                                            settingsHandedOff = true
                                            if (currentReduced.value) {
                                                keyRoom = KeyRoom.SETTINGS
                                            } else {
                                                settingsPullHost.begin()
                                                settingsPullHost.dragBy(edgeTravelPx - handoffAt)
                                            }
                                        } else if (settingsHandedOff && !currentReduced.value) {
                                            settingsPullHost.dragBy(delta)
                                        }
                                    }
                                    override fun releaseBottomChromePull(velocityY: Float) {
                                        bottomEdgePullActive = false
                                        if (settingsHandedOff && !currentReduced.value) {
                                            settingsPullHost.release(velocityY)
                                        }
                                    }
                                    override fun cancelBottomChromePull() {
                                        bottomEdgePullActive = false
                                        if (settingsHandedOff && !currentReduced.value) {
                                            settingsPullHost.cancel()
                                        }
                                        settingsPullActive = false
                                        if (keyRoom == KeyRoom.SETTINGS) keyRoom = KeyRoom.NONE
                                        consoleVisible = ControlsVisibilityPolicy.afterHide(state.controlsAlwaysVisible)
                                    }
                                    override fun view() = view
                                }
                            },
                            ribbon,
                        )
                        .pointerInput(state.doubleTapPlayback) {
                            detectTapGestures(
                                onTap = {
                                    consoleVisible = ControlsVisibilityPolicy.afterTap(consoleVisible, state.controlsAlwaysVisible)
                                },
                                onDoubleTap = if (state.doubleTapPlayback) {
                                    { currentActions.togglePlay() }
                                } else null,
                            )
                        },
                )
            }

            // The gesture readout ribbon rides above the stage.
            GestureRibbon(ribbon, p)

            // Layer 1a: read-only status band.
            // Band visibility: on is persistent, auto follows the console timer, and off hides it.
            if (state.bandMode == 0 || (state.bandMode == 1 && consoleShown)) {
                // A room's glass hides each line it touches, until it clears (the band reads
                // LocalGlassCover line by line).
                StatusBand(
                    state, p, reduced,
                    hudVisible = state.hudMode == 0 ||
                        (state.hudMode == 1 && consoleShown),
                )
            }

            // The service-bench POST rides the warm-up (Annotated rooms only).
            if (style.designators) {
                Box(
                    Modifier.align(Alignment.BottomStart)
                        .windowInsetsPadding(chromeSafeDrawingInsets(18.dp, 18.dp))
                        .padding(
                            start = 18.dp,
                            bottom = if (chromeLandscape) 18.dp else 140.dp,
                        )
                ) { BenchPost(state, p) }
            }

            // Layer 1a½: a key's room, under the console, so it rises from behind the bar.
            if (keyRoom == KeyRoom.FACE_LIGHT) {
                KeyRoomHost(
                    barLink, p, reduced,
                    live = state.sourceLabel != "no source",
                    closeRequest = keyRoomClose,
                    contentHeight = { wide -> if (wide) FaceLightLayout.WIDE_HEIGHT else FaceLightLayout.UPRIGHT_HEIGHT },
                    minWidth = { wide -> if (wide) FaceLightLayout.WIDE_MIN_W else FaceLightLayout.UPRIGHT_MIN_W },
                    onDismiss = { keyRoom = KeyRoom.NONE },
                ) { frame, wide, width ->
                    FaceLightRoom(
                        state, frame, p.liveAccent, wide, width,
                        onPick = { actions.setMode(it) },
                        onPickPreset = { actions.setBeam(it) },
                        onLightDie = { actions.tapLightRandom() },
                        onCustomChange = { colors, count -> actions.setCustomBeam(colors, count) },
                        onCycleChange = { secs, perTrack -> actions.setBeamCycle(secs, perTrack) },
                        onCycleOn = { actions.setCycleOn(it) },
                        epilepsyAcknowledged = { actions.epilepsyAcknowledged() },
                        ackEpilepsy = { actions.ackEpilepsy() },
                    )
                }
            }
            if (keyRoom == KeyRoom.SOURCE) {
                // What stands under the drawing grows with what the source needs.
                var detailHeight by remember { mutableFloatStateOf(0f) }
                KeyRoomHost(
                    barLink, p, reduced,
                    live = state.sourceLabel != "no source",
                    closeRequest = keyRoomClose,
                    contentHeight = { wide ->
                        (if (wide) SourceLayout.WIDE_HEIGHT else SourceLayout.UPRIGHT_HEIGHT) + detailHeight
                    },
                    minWidth = { wide -> if (wide) SourceLayout.WIDE_MIN_W else SourceLayout.UPRIGHT_MIN_W },
                    onDismiss = { keyRoom = KeyRoom.NONE },
                ) { frame, wide, width ->
                    SourceRoom(
                        state, frame, p, p.liveAccent, wide, width, reduced, actions,
                        openManual = {
                            manualFromRoom = KeyRoom.SOURCE
                            sheet = Sheet.MANUAL
                        },
                        onDetailHeight = { detailHeight = it },
                    )
                }
            }
            if (keyRoom == KeyRoom.SETTINGS) {
                SettingsRoom(
                    barLink, state, p, reduced,
                    closeRequest = keyRoomClose,
                    actions = sheetActions.withSheetRouting(
                        // The light lives in the TV key's room.
                        openLight = {
                            settingsPullActive = false
                            consoleVisible = true
                            keyRoom = KeyRoom.FACE_LIGHT
                        },
                        openManual = { manualFromRoom = KeyRoom.SETTINGS; sheet = Sheet.MANUAL },
                    ),
                    glass = settingsGlass,
                    focusValue = focusValue,
                    onFocus = { focusValue = it; actions.setFocus(it) },
                    entryReveal = if (settingsPullActive) settingsReveal else null,
                    // While the interface keeps its place and the phone is turned, the glass faces
                    // the reader whole (Ben: "portrait view again instead of the side view").
                    turn = if (uiLocked) state.uprightQuadrant else 0,
                ) {
                    settingsPullActive = false
                    if (keyRoom == KeyRoom.SETTINGS) keyRoom = KeyRoom.NONE
                }
            }

            // Layer 1b: console strip, auto-hiding, with the settle-down exit.
            AnimatedVisibility(
                visible = consoleShown && sheet == Sheet.NONE,
                enter = fadeIn(motionSpec(reduced, Motion.summon)),
                exit = fadeOut(motionSpec(reduced, Motion.settle)) +
                    slideOutVertically(motionSpec(reduced, Motion.settle)) { it / 12 },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Console(
                    state, p, reduced,
                    onMode = { if (keyRoom == KeyRoom.FACE_LIGHT) keyRoomClose++ else keyRoom = KeyRoom.FACE_LIGHT },
                    onSrc = { if (keyRoom == KeyRoom.SOURCE) keyRoomClose++ else keyRoom = KeyRoom.SOURCE },
                    onSettings = { if (keyRoom == KeyRoom.SETTINGS) keyRoomClose++ else keyRoom = KeyRoom.SETTINGS },
                    onPlay = { actions.togglePlay() },
                    onNext = { actions.next() },
                    onPrev = { actions.prev() },
                    onOpenPlayer = { actions.openCapturePlayer() },
                    onSeek = { actions.seekTo(it) },
                    onSettingsSwipe = { keyRoom = KeyRoom.SETTINGS },
                    settingsPullHost = settingsPullHost,
                    onHeightChanged = { consoleHeightPx = it },
                    chromeMoving = transition.isRunning,
                    onBarHeld = { barHeld = it },
                    link = barLink,
                    tvOpen = keyRoom == KeyRoom.FACE_LIGHT,
                    towerOpen = keyRoom == KeyRoom.SOURCE,
                    fadersOpen = keyRoom == KeyRoom.SETTINGS,
                    level = actions::barLevel,
                )
            }

            // The zoom dial comes in from the chrome's right edge, over the console: while a
            // finger zooms or rests on the scope, and beside a bar a tap called up. It takes
            // no touches.
            ZoomDial(
                ribbon, p, actions::dialLevel,
                rides = ZoomDialMath.rides(
                    consoleShown, state.controlsAlwaysVisible,
                    sheet != Sheet.NONE || keyRoom != KeyRoom.NONE,
                ),
            )

            // Layer 2: the manual, the one sheet. Under UI PLACEMENT lock a sideways-held phone
            // presents the WHOLE sheet rotated to the viewer on a swapped-dimension canvas —
            // which is exactly the landscape layout (Ben: "portrait view again instead
            // of the side view"). The upright primitive re-measures with swapped
            // constraints. The settings glass turns the same way, in its own room.
            val sheetQuadrant = if (uiLocked) state.uprightQuadrant else 0
            val sheetLandscape = chromeLandscape != (sheetQuadrant % 2 != 0)
            CompositionLocalProvider(
                LocalChromeLandscape provides sheetLandscape,
                LocalChromeInsetQuadrant provides (chromeQuadrant + sheetQuadrant),
                LocalUiPlacementLocked provides uiLocked,
                LocalSheetEntryQuadrant provides sheetQuadrant,
                LocalUiUpright provides 0, // content is already facing the viewer
            ) {
                Box(Modifier.uprightRotate(sheetQuadrant)) {
                    when (sheet) {
                Sheet.MANUAL -> ManualSheet(
                    p, reduced,
                    bestiaryFound = state.bestiaryFound,
                    rootEnabled = state.rootCaptureEnabled,
                    rootBusy = state.rootCaptureBusy,
                    rootStatus = state.rootCaptureStatus,
                    onRootCapture = actions::setRootCapture,
                    onRootManager = actions::openRootManager,
                    onBestiaryFound = { actions.markBestiaryFound() },
                    onOpenLink = { actions.openLink(it) },
                ) {
                    sheet = Sheet.NONE
                    // The manual hands back to the key's room it was opened from, bar up.
                    if (manualFromRoom != KeyRoom.NONE) {
                        consoleVisible = true
                        keyRoom = manualFromRoom
                        manualFromRoom = KeyRoom.NONE
                    }
                }
                Sheet.NONE -> {}
                    }
                }
            }
            } // inner chrome box (rootHeightPx / chrome-space layout)
          } // chrome container — rotates as a unit in the NEW mode
          } // physical insets use the applied chrome frame
        } // outer box — holds the never-rotated scope SurfaceView
    }
}

// Route the settings sheet's room/light/manual links back into the sheet state machine.
private fun SheetActions.withSheetRouting(
    openLight: () -> Unit = {},
    openManual: () -> Unit = {},
): SheetActions {
    val base = this
    return object : SheetActions by base {
        override fun openLight() = openLight()
        override fun openManual() = openManual()
    }
}

/**
 * Compose 1.11 feeds its velocity tracker each pointer's raw display position
 * (`VelocityTrackerAddPointsFix`), which ignores a rotated layer. With the flag off it
 * feeds the position inside the node, which is what a turned sheet needs. The cost while
 * turned: a node that moves under the finger reads slower than the finger, the case the
 * flag was made for.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun readFlicksInContentSpace(turned: Boolean) {
    VelocityTrackerAddPointsFix = !turned
}
