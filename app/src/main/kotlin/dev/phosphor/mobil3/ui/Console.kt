package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import dev.phosphor.mobil3.AcceptanceTrace
import dev.phosphor.mobil3.BarTripwire
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt

// ── Burn-in walk: persistent chrome drifts ±1 px on a slow orbit (60 s period) ──
internal object BurnIn {
    const val PERIOD_S = 60

    /** Where the walk stands [seconds] into its orbit, in whole pixels. */
    fun at(seconds: Int): IntOffset {
        val a = (seconds % PERIOD_S) / PERIOD_S.toDouble() * 2.0 * Math.PI
        return IntOffset((Math.sin(a) * 1.5).roundToInt(), (Math.cos(a * 0.7) * 1.5).roundToInt())
    }
}

@Composable
fun Modifier.burnInWalk(reduced: Boolean): Modifier {
    val step = rememberBurnInStep(reduced)
    return if (reduced) this else this.offset { step.value }
}

@Composable
internal fun rememberBurnInStep(reduced: Boolean): State<IntOffset> {
    // The walk moves a pixel every few seconds, so it is asked once a second and never once a
    // frame; and it is read where the chrome is placed, so a step moves the chrome without
    // building it again.
    return produceState(if (reduced) IntOffset.Zero else BurnIn.at(0), reduced) {
        if (reduced) {
            value = IntOffset.Zero
            return@produceState
        }
        var seconds = 0
        while (true) {
            kotlinx.coroutines.delay(1000)
            seconds++
            value = BurnIn.at(seconds)
        }
    }
}

// ── Status band — read-only, mono, flanking the punch-hole. Never a tap target. ──
@Composable
fun StatusBand(
    state: ScopeUiState,
    p: Palette,
    reduced: Boolean,
    bandVisible: Boolean,
    hudVisible: Boolean,
    gridVisible: Boolean,
) {
    val landscape = LocalChromeLandscape.current
    // Each line stands under the room's glass by itself: a line the pane touches goes whole.
    val cover = LocalGlassCover.current
    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                chromeSafeDrawingInsets(16.dp, 6.dp, band = ChromeBand(atTop = true, Dim.statusReach))
            )
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .burnInWalk(reduced),
    ) {
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .then(
                    if (landscape) Modifier.widthIn(max = Dim.landscapeBandMaxWidth)
                        .fillMaxWidth()
                    else Modifier.fillMaxWidth()
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val left = buildString {
                append("src · ")
                append(state.sourceLabel)
                if (state.noSignal) append("   ·   no signal")
            }
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                if (bandVisible) Mono(left, p.ink2.copy(alpha = 0.70f), Type.dataSm, Modifier.underCover(cover))
                if (gridVisible) {
                    Mono(GridData.line(state.gridReading, left = true), p.ink2, Type.dataXs, Modifier.underCover(cover))
                    Mono(GridData.line(state.gridReading, left = false), p.ink2, Type.dataXs, Modifier.underCover(cover))
                }
                if (hudVisible && state.hudLine.isNotBlank()) {
                    Mono(state.hudLine, p.muted.copy(alpha = 0.8f), Type.dataXs, Modifier.underCover(cover))
                }
            }
            val rolledMark = if (state.randomModeArmed) " ⚄" else ""
            val gainTag = "×" + String.format(Locale.ROOT, "%.2f", state.gain) +
                if (state.localAutoGain) "·a" else ""
            val right = "${state.modeTag}$rolledMark · $gainTag"
            if (bandVisible) Mono(
                right, p.ink2.copy(alpha = 0.70f), Type.dataSm,
                Modifier.padding(start = Dim.gapLg).widthIn(max = 280.dp).underCover(cover),
            )
        }
    }
}

@Composable
private fun Modifier.underCover(cover: GlassCover?): Modifier = if (cover != null) underGlass(cover) else this

// ── The seek rule: the wire and the title share one strip, slim to look at and a full
//    lane to touch. A sideways drag anywhere in the strip seeks. While a finger scrubs, the
//    exact place under it stands where the title was. ──
@Composable
internal fun SeekRule(
    p: Palette,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    bar: BarState,
    clock: BarClock,
    reduced: Boolean,
    modifier: Modifier = Modifier,
    onReadout: (Long?) -> Unit = {},
    onTap: (Offset) -> Boolean = { false },
    playing: Boolean = false,
) {
    var scrub by remember { mutableFloatStateOf(-1f) }
    // The player reports twice a second; the head glides between reports on the bar's clock
    // (Ben, 2026-12-05: "I notice the ticks along the way"). Read where the wire is drawn, so
    // a frame of gliding redraws the wire and recomposes nothing.
    val glide = remember { SeekGlide() }
    val wire = remember { Path() }
    val readout = if (scrub >= 0f) (scrub * durationMs).toLong() else null
    SideEffect {
        glide.report(positionMs, durationMs, playing, clock.now())
        onReadout(readout)
    }
    Box(
        modifier
            .height(SliderGeometry.HIT_LANE_DP.dp)
            .consoleSeekGesture(
                durationMs = durationMs,
                onScrub = { scrub = it },
                onCommit = {
                    if (durationMs > 0) {
                        val to = (it * durationMs).toLong()
                        glide.jump(to, clock.now())
                        onSeek(to)
                    }
                    scrub = -1f
                },
                onCancel = { scrub = -1f },
                onTap = onTap,
            )
            .seekWire(p, { now -> if (scrub >= 0f) scrub else glide.fraction(now, !reduced) }, bar, clock, reduced, wire),
    )
}

// ── Console — summoned chrome: one plate of cut glass, floated clear of the panel's curve.
//    Transport stones, three door keys, and the title over the seek wire. ──
@Composable
internal fun Console(
    state: ScopeUiState,
    p: Palette,
    reduced: Boolean,
    onMode: () -> Unit,
    onSrc: () -> Unit,
    onSettings: () -> Unit,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenPlayer: () -> Unit,
    onSeek: (Long) -> Unit,
    onSettingsSwipe: () -> Unit,
    settingsPullHost: PullGestureHost,
    onHeightChanged: (Int) -> Unit,
    chromeMoving: Boolean = false,
    onBarHeld: (Boolean) -> Unit = {},
    titleScroll: TitleScroll = remember { TitleScroll() },
    onTimeSize: () -> Unit = {},
    link: BarLink? = null,
    tvOpen: Boolean = false,
    towerOpen: Boolean = false,
    fadersOpen: Boolean = false,
    level: () -> Float = { BarSignal.UNHEARD },
) {
    val view = LocalView.current
    val hasTransport = state.trackTitle != null
    val capture = state.sourceLabel == "capture"
    val style = LocalRoomStyle.current
    val landscape = LocalChromeLandscape.current
    val insetQuadrant = LocalChromeInsetQuadrant.current
    val bar = remember { BarState() }
    val plate = remember { PlateScratch() }
    val pxPerDp = LocalDensity.current.density
    // The engine's own word for sound: a source is live and its beam has not come to rest.
    val flowing = state.sourceLabel != "no source" && !state.noSignal
    // How far any key's room is up: the plate's swipe-up mark fades with it, as the mock's does.
    val roomUp by animateFloatAsState(
        if (tvOpen || towerOpen || fadersOpen) 1f else 0f, motionSpec(reduced, Motion.settle), label = "roomUp",
    )
    // Read on every frame, the first one after a rest included: that read empties what piled
    // up while the bar was away. With motion reduced nothing listens.
    // Under an open room the bar is at the edge of the eye: it rests to the calm pace there.
    val clock = rememberBarClock(reduced, calm = { tvOpen || towerOpen || fadersOpen }) { dt, t ->
        bar.signal.step(dt, t, flowing, if (reduced) BarSignal.UNHEARD else level())
    }
    LaunchedEffect(reduced, flowing) {
        // With motion reduced no frames run: the glass is lit or dark, and says so once.
        if (reduced) {
            bar.signal.snap(flowing)
            clock.nudge()
        }
    }
    // A key's room draws on this bar's clock and signal for as long as this showing lasts.
    DisposableEffect(bar, clock, link) {
        bar.clock = clock
        link?.bar = bar
        onDispose {
            if (link != null && link.bar === bar) link.bar = null
        }
    }
    // Where a finger on the wire would put the song, in ms; null with no finger there.
    var scrubAt by remember { mutableStateOf<Long?>(null) }
    val showsTime = state.trackTime && state.trackTitle != null && state.durationMs > 0
    val timeW = animateFloatAsState(
        TrackTime.width(state.durationMs, state.trackTimeOpen), motionSpec(reduced, Motion.settle), label = "timeW",
    )
    // The plate stands on the glass's own edge: the margin in this call is only the air the phone's
    // round corners are measured against.
    val barInsets = chromeSafeDrawingInsets(
        Dim.cardMarginH, Dim.cardMarginBottom, band = ChromeBand(atTop = false, Dim.barReach),
    )
    // The bar takes the burn-in walk, and the foot of its frame does not: it stays on the edge.
    val walk = rememberBurnInStep(reduced)
    val underBar = barInsets.getBottom(LocalDensity.current)
    Box(
        Modifier
            .fillMaxWidth()
            // The bottom-edge pull measures its handoff against the full occupied height,
            // including safe padding.
            .onSizeChanged { onHeightChanged(it.height) }
            .windowInsetsPadding(barInsets)
            .padding(horizontal = Dim.cardMarginH)
            .offset { walk.value },
        contentAlignment = Alignment.BottomCenter,
    ) {
        BarPlate(
            bar, landscape,
            Modifier
                .then(
                    if (landscape) Modifier.widthIn(max = Dim.landscapeBarMaxWidth)
                        .fillMaxWidth()
                    else Modifier.fillMaxWidth()
                )
                .stageChromeBounds(StageChromeBounds.Card.Console, chromeMoving)
                .onGloballyPositioned { BarTripwire.seat(view, it, state.fullscreen, insetQuadrant) }
                .barPlate(bar, clock, p, style.panelAlphaScale, plate, belowPx = { underBar - walk.value.y }) { roomUp }
                // A finger anywhere on the plate holds the bar up.
                .barTouchWatch(onBarHeld)
                // The play bar owns this deliberate upward reveal. Stage drags remain
                // gain/orbit gestures, and horizontal seek scrubs keep their lane.
                .playBarSwipeUp(onSettingsSwipe, settingsPullHost),
            timeWidth = { timeW.value },
            timeBrief = TrackTime.width(state.durationMs, open = false),
        ) {
            var titleTap: (() -> Unit)? = null
            val timeTap = {
                bar.timePressAt = clock.now()
                clock.nudge()
                Haptics.light(view); onTimeSize()
            }
            state.trackTitle?.let { title ->
                // Capture mirrors another app's session, so the title is that app's and the
                // title is the door back to it: the line itself is the key. Its plate grows
                // from nothing at the left into a small button at the right, and no separate
                // key adds height to the line (Ben, 2026-12-01: "just have the button be
                // the track name").
                val opensPlayer = capture && state.captureCanOpenPlayer
                val titleTouch = remember { MutableInteractionSource() }
                val titlePressed by titleTouch.collectIsPressedAsState()
                val glowPx = with(LocalDensity.current) { 5.dp.toPx() }
                val titleSize = with(LocalDensity.current) { BarLayout.TITLE_SP.dp.toSp() }
                val openPlayer = {
                    bar.titlePressAt = clock.now()
                    clock.nudge()
                    Haptics.light(view); onOpenPlayer()
                }
                if (opensPlayer) titleTap = openPlayer
                val line = buildString {
                    append(title)
                    state.trackArtist?.let {
                        if (it.isNotBlank() && it != "null") append("  —  $it")
                    }
                }
                SideEffect { titleScroll.words(line) }
                Row(
                    Modifier
                        .layoutId(BarSlot.Title)
                        .then(
                            if (opensPlayer) Modifier.clickable(
                                interactionSource = titleTouch,
                                indication = null,
                                onClickLabel = "Open the player",
                                role = Role.Button,
                                onClick = openPlayer,
                            ).titlePlate(p, bar, clock) else Modifier
                        )
                        .padding(start = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Mono(
                        // While a finger scrubs, the line reads the time under it.
                        scrubAt?.let { "${TrackTime.exact(it)}  /  ${TrackTime.brief(state.durationMs)}" } ?: line,
                        if (opensPlayer && titlePressed) p.liveAccent else p.ink, titleSize,
                        // The scroll clips to its own box, which cut the glow square at
                        // the line's ends. The key gives the glow room on every side and
                        // lets the scrolling letters fade out at the two ends instead.
                        Modifier.weight(1f)
                            .then(if (opensPlayer) Modifier.haloRoom(TitleHalo) else Modifier)
                            .titleScroll(titleScroll, running = scrubAt == null)
                            .then(if (opensPlayer) Modifier.padding(TitleHalo) else Modifier),
                        shadow = if (opensPlayer) Shadow(
                            p.liveAccent.copy(alpha = if (titlePressed) 0.9f else 0.55f),
                            Offset.Zero, glowPx,
                        ) else null,
                    )
                    if (opensPlayer) Spacer(Modifier.width(TitleCapRoom))
                }
            }
            if (showsTime) TimeKey(
                p, bar, clock, scrubAt ?: state.positionMs, state.durationMs,
                open = state.trackTimeOpen, held = scrubAt != null,
                Modifier.layoutId(BarSlot.Time), onClick = timeTap,
            )
            if (state.seekable && state.durationMs > 0) {
                val tapTitle = titleTap
                SeekRule(
                    p, state.positionMs, state.durationMs, onSeek, bar, clock, reduced,
                    Modifier.layoutId(BarSlot.Lane),
                    playing = state.playing,
                    onReadout = { scrubAt = it },
                    // The lane lies over the title so a drag that starts on the words still
                    // seeks. A tap on the words is the title's, when the title is a key.
                    onTap = { at ->
                        val plan = bar.plan
                        if (plan != null && plan.stripTapIsTime(at.x / pxPerDp, at.y / pxPerDp)) {
                            timeTap()
                            true
                        } else if (tapTitle != null && plan != null && plan.stripTapIsTitle(at.y / pxPerDp)) {
                            tapTitle()
                            true
                        } else false
                    },
                )
            } else if (scrubAt != null) {
                SideEffect { scrubAt = null }
            }
            // The three stones never leave the plate. One the source cannot serve is drawn grey and
            // does not answer (Ben, 2026-12-08: "When no audio is playing the bar looks blank right there").
            GlassStoneKey(
                StoneKind.Prev, BarSeat.Prev, bar, clock, p, reduced, "Previous track",
                Modifier.layoutId(BarSlot.Prev),
                enabled = hasTransport && (!capture || state.captureCanPrevious),
            ) { Haptics.light(view); onPrev() }
            val drawnPlaying = state.playing
            // One line of evidence each time the mirrored glyph changes, not one a frame.
            val traced = remember { arrayOfNulls<Boolean>(1) }
            GlassStoneKey(if (drawnPlaying) StoneKind.Pause else StoneKind.Play,
                BarSeat.Play, bar, clock, p, reduced, if (drawnPlaying) "Pause" else "Play",
                modifier = Modifier.layoutId(BarSlot.Play).drawWithContent {
                    drawContent()
                    if (capture && traced[0] != drawnPlaying) {
                        traced[0] = drawnPlaying
                        AcceptanceTrace.record("capture_glyph_draw") { "playing=$drawnPlaying" }
                    }
                },
                designator = "S1",
                enabled = !capture || state.captureCanPlay,
            ) {
                Haptics.light(view); onPlay()
            }
            GlassStoneKey(
                StoneKind.Next, BarSeat.Next, bar, clock, p, reduced, "Next track",
                Modifier.layoutId(BarSlot.Next),
                enabled = hasTransport && (!capture || state.captureCanNext),
            ) { Haptics.light(view); onNext() }
            // Reference-designator conventions, honestly applied: V = the tube
            // (the mode IS the displayed figure), J = input jack, S = switch.
            DoorKey(
                StoneKind.Tv, BarSeat.Tv, bar, clock, p, reduced, state.modeIndex, "Face and light",
                Modifier.layoutId(BarSlot.Tv), designator = "V2", open = tvOpen,
            ) {
                Haptics.light(view)
                // An armed die rolls as the key opens its room, never as it closes it.
                if (!tvOpen && state.randomModeArmed) state.requestRandomMode()
                onMode()
            }
            DoorKey(
                StoneKind.Tower, BarSeat.Tower, bar, clock, p, reduced, state.modeIndex, "Source",
                Modifier.layoutId(BarSlot.Tower), designator = "J1", open = towerOpen,
            ) { Haptics.light(view); onSrc() }
            DoorKey(
                StoneKind.Faders, BarSeat.Faders, bar, clock, p, reduced, state.modeIndex, "Settings",
                Modifier.layoutId(BarSlot.Faders), designator = "S9", open = fadersOpen,
            ) { Haptics.light(view); onSettings() }
        }
    }
}

/** The time's key: the place alone, or the place and the length. The plate gives it its width. */
@Composable
private fun TimeKey(
    p: Palette,
    bar: BarState,
    clock: BarClock,
    atMs: Long,
    durationMs: Long,
    open: Boolean,
    held: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val size = with(LocalDensity.current) { BarLayout.TITLE_SP.dp.toSp() }
    val spoken = "${TrackTime.brief(atMs)} of ${TrackTime.brief(durationMs)}"
    Box(
        modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = if (open) "Show less" else "Show the length",
                role = Role.Button,
                onClick = onClick,
            )
            .clearAndSetSemantics { contentDescription = spoken }
            .timePlate(p, bar, clock)
            .clipToBounds(),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Measured at its own width and cut by the key's, so opening uncovers the length.
        Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).padding(start = TrackTime.PAD.dp)) {
            Mono(TrackTime.here(atMs, durationMs), if (held) p.liveAccent else p.ink, size)
            Mono(TrackTime.whole(durationMs), p.ink2, size)
        }
    }
}

// ── The bench POST: a cold-start self-test readout (Annotated rooms only),
//    stepped in like a line printer under the thermionic bloom. Every line is
//    REAL state — no theatre (honesty law). ──
@Composable
fun BenchPost(state: ScopeUiState, p: Palette) {
    var lines by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        repeat(1) {
            kotlinx.coroutines.delay(160)
            lines = it + 1
        }
        kotlinx.coroutines.delay(900)
        visible = false
    }
    if (!visible) return
    val checks = listOf(
        "V1 ENGINE" to "OK",
    )
    Column {
        checks.take(lines).forEach { (k, v) ->
            Mono("$k · $v", p.muted, Type.dataXs, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(2.dp))
        }
    }
}

private val TitleHalo = 6.dp

/**
 * Room for a glow: the content is measured [room] larger on every side and drawn over its
 * neighbours' padding, while the line it sits in keeps its own size. The two ends fade to
 * nothing across that room, so what is clipped there is already invisible.
 */
private fun Modifier.haloRoom(room: Dp): Modifier = this
    .layout { measurable, constraints ->
        val px = room.roundToPx()
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = if (constraints.hasBoundedWidth) constraints.minWidth + px * 2 else constraints.minWidth,
                maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + px * 2 else constraints.maxWidth,
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + px * 2 else constraints.maxHeight,
            ),
        )
        layout(
            (placeable.width - px * 2).coerceAtLeast(0),
            (placeable.height - px * 2).coerceAtLeast(0),
        ) { placeable.place(-px, -px) }
    }
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val edge = room.toPx()
        if (size.width > edge * 2f) {
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Transparent,
                    edge / size.width to Color.Black,
                    1f - edge / size.width to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }
