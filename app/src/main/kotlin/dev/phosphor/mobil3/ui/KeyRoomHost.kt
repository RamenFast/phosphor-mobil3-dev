package dev.phosphor.mobil3.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// ── A key's room: a pane of glass that rises from behind the bar when one of its door keys
//    is pressed. It is not a sheet. The bar stays up under it, and the same key closes it;
//    so does the grab line pulled down, a tap outside, or Back. ──

internal enum class KeyRoom { NONE, FACE_LIGHT, SOURCE, SETTINGS }

/**
 * A room that holds more than its pane shows fades at the edge it runs past, as a settings
 * page's columns do. The layer is its own only while there is somewhere to scroll.
 */
internal fun Modifier.roomFade(scroll: ScrollState): Modifier = this
    .graphicsLayer {
        compositingStrategy = if (scroll.canScrollForward || scroll.canScrollBackward) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithCache {
        val reach = KeyRoomPolicy.MORE_FADE * density
        val foot = Brush.verticalGradient(
            0f to Color.Black, 1f to Color.Transparent, startY = size.height - reach, endY = size.height,
        )
        val head = Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = reach)
        onDrawWithContent {
            drawContent()
            if (scroll.canScrollForward) {
                drawRect(foot, Offset(0f, size.height - reach), Size(size.width, reach), blendMode = BlendMode.DstIn)
            }
            if (scroll.canScrollBackward) {
                drawRect(head, Offset.Zero, Size(size.width, reach), blendMode = BlendMode.DstIn)
            }
        }
    }

/** Where a key's room stands on the glass, in dp. */
internal object KeyRoomPolicy {
    /** Upright: clear of the display's side glass. */
    const val SIDE_MARGIN = 14f

    /** Sideways: clear of the top and of the edge the room stands at. */
    const val WIDE_MARGIN = 10f

    /** Between the room's foot and the bar. */
    const val FOOT_GAP = 8f

    /** The grab line's strip: no key of any room reaches above it. */
    const val HEAD = 30f

    /** A room taller than its pane fades over this much at the edge it runs past. */
    const val MORE_FADE = 30f

    /**
     * Nothing blurs a surface that is not ours to read, so the pane is this dark while the scope
     * runs under it.
     * It was 0.86 until Ben asked for it "a little lighter, maybe .7" (2026-12-05).
     */
    const val TINT_OVER_SCOPE = 0.7f
    const val UPRIGHT_MAX_W = 420f
    const val WIDE_MAX_W = 470f

    /** The settings glass is drawn 804 wide on the widest glass it was drawn for. */
    const val WHOLE_MAX_W = 804f

    /** Upright the room takes the glass's width, less its margins. Never under what its layout needs. */
    fun uprightWidth(glassW: Float, minW: Float): Float =
        (glassW - 2f * SIDE_MARGIN).coerceIn(minW, maxOf(minW, UPRIGHT_MAX_W))

    /** Sideways the room leaves a whole square of the glass clear and takes what is left. */
    fun wideWidth(glassW: Float, glassH: Float, minW: Float): Float =
        (glassW - glassH - 2f * WIDE_MARGIN).coerceIn(minW, maxOf(minW, WIDE_MAX_W))

    /**
     * A room that takes the glass whole (the settings glass) is as wide as the place it stands
     * in, both ways: the scope stays under it, so no square is kept for the scope.
     */
    fun wholeWidth(slotW: Float): Float = slotW.coerceAtMost(WHOLE_MAX_W)

    /** The side glass a room keeps clear: a whole room keeps the upright margin both ways. */
    fun sideMargin(chromeWide: Boolean, whole: Boolean): Float =
        if (whole || !chromeWide) SIDE_MARGIN else WIDE_MARGIN

    /** A pane turned a quarter to face its reader is laid out the other way from the chrome it stands in. */
    fun wide(chromeWide: Boolean, turn: Int): Boolean = chromeWide != (Math.floorMod(turn, 2) != 0)
}

/**
 * What a room's drawings share: one [RoomSignal] a frame, on the bar's clock. A draw scope that
 * asks for [signal] is drawn again on the next frame; with the bar gone the room holds still.
 */
@Stable
internal class RoomFrame(private val link: BarLink, live: Boolean, beam: Color) {
    var live by mutableStateOf(live)
    var beam by mutableStateOf(beam)
    private var made: RoomSignal? = null

    fun signal(): RoomSignal {
        val bar = link.bar
        val t = bar?.clock?.read() ?: 0f
        val s = bar?.signal
        val env = s?.env ?: BarSignal.DARK
        val have = made
        if (have != null && have.t == t && have.env == env && have.live == live && have.beam == beam) return have
        return RoomSignal(t, s?.sig ?: 0f, env, live, s?.lit ?: 0f, beam).also { made = it }
    }

    /** For stamping a press. */
    fun now(): Float = link.bar?.clock?.now() ?: 0f

    /** Where the tower's waves are on their way out, and when one last left the lamp. */
    fun wavePhase(): Float = link.bar?.signal?.ph ?: 0f
    fun waveLeftAt(): Float = link.bar?.signal?.rxAt ?: BarMotion.NEVER
    fun beatAt(): Float = link.bar?.signal?.beatAt ?: BarMotion.NEVER

    /** With motion reduced the clock sleeps: a press wakes it long enough to fade. */
    fun nudge() {
        link.bar?.clock?.nudge()
    }
}

@Composable
internal fun KeyRoomHost(
    link: BarLink,
    p: Palette,
    reduced: Boolean,
    live: Boolean,
    closeRequest: Int,
    contentHeight: (wide: Boolean) -> Float,
    minWidth: (wide: Boolean) -> Float,
    onDismiss: () -> Unit,
    // The settings glass: as wide as the place it stands in, and over the scope, which keeps
    // the whole glass under it. A key's room is narrower. The scope keeps the whole glass under both.
    whole: Boolean = false,
    // How much of itself the pane keeps, read where it is drawn. The room's keys are not
    // touched by it: the settings glass clears under a held slider and that slider stays.
    paneAlpha: () -> Float = { 1f },
    // A finger pulling the room up from the plate: the pane follows it out from behind the bar.
    entryReveal: PullRevealState? = null,
    // Quarter turns from the chrome to the reader, while the interface keeps its place and
    // the phone is turned: the pane faces the reader whole, in the place the chrome leaves it.
    turn: Int = 0,
    body: @Composable (frame: RoomFrame, wide: Boolean, width: Float) -> Unit,
) {
    val style = LocalRoomStyle.current
    val chromeWide = LocalChromeLandscape.current
    val quarter = Math.floorMod(turn, 2) != 0
    val wide = KeyRoomPolicy.wide(chromeWide, turn)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // Kept composed until its close has played. A pulled room is already on its way in.
    val openState = remember { MutableTransitionState(entryReveal != null).apply { targetState = true } }
    val dismissal = remember { SheetDismissState(scope) }
    val commitDismiss: (Boolean) -> Unit = { fromDrag ->
        if (openState.targetState && dismissal.commit(SheetEntry.FROM_BOTTOM, fromDrag)) {
            openState.targetState = false
        }
    }
    val dismiss = { commitDismiss(false) }
    val dismissDistancePx = with(density) { Dim.sheetDismissDistance.toPx() }
    val dismissFlickPx = with(density) { Dim.chromeFlickVelocity.toPx() }
    val settleDismiss: (Float) -> Unit = { velocityY ->
        dismissal.settle(velocityY, dismissDistancePx, dismissFlickPx, reduced, style) {
            commitDismiss(true)
        }
    }
    // The body scrolls first; only the finger's leftover downward pull moves the pane.
    val pull = remember(style.motion, reduced, dismissDistancePx, dismissFlickPx) {
        SheetPullConnection(dismissal, flickFromPx = dismissDistancePx / 2f) { velocityY -> settleDismiss(velocityY) }
    }
    LaunchedEffect(openState.targetState, openState.isIdle) {
        if (!openState.targetState && openState.isIdle) onDismiss()
    }
    // The key that opened the room asks for the same close a pull gives.
    val askedAtOpen = remember { closeRequest }
    LaunchedEffect(closeRequest) { if (closeRequest != askedAtOpen) dismiss() }
    BackHandler { dismiss() }

    val beam = p.liveAccent
    val frame = remember(link) { RoomFrame(link, live, beam) }
    SideEffect {
        frame.live = live
        frame.beam = beam
    }
    // What a room stands over is hidden by it, as the mock's blurred glass hides it: the settings
    // glass always, and the tower's room when it has grown up into the readout's lines.
    val cover = LocalGlassCover.current
    if (cover != null) {
        SideEffect { cover.keeps = paneAlpha }
        DisposableEffect(cover) {
            onDispose {
                cover.pane = null
                cover.keeps = { 1f }
            }
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // A tap outside closes. The stage's own gestures rest under this while a room stands.
            .pointerInput(Unit) { detectTapGestures(onTap = { dismiss() }) },
    ) {
        val glassW = if (quarter) maxHeight.value else maxWidth.value
        val glassH = if (quarter) maxWidth.value else maxHeight.value
        val height = contentHeight(wide)
        val margin = (if (chromeWide) KeyRoomPolicy.WIDE_MARGIN else KeyRoomPolicy.SIDE_MARGIN).dp
        val side = KeyRoomPolicy.sideMargin(chromeWide, whole).dp
        // The room's foot stands a gap above the plate, wherever the console has put it: the
        // console's own bottom inset, then the plate as it was last laid out.
        val plate = remember { FloatArray(1) }
        link.bar?.plan?.let { plate[0] = it.height }
        val barInsets = chromeSafeDrawingInsets(
            Dim.cardMarginH, Dim.cardMarginBottom, band = ChromeBand(atTop = false, Dim.barReach),
        )
        val foot = with(density) { barInsets.getBottom(this).toDp() } +
            (plate[0] + KeyRoomPolicy.FOOT_GAP).dp
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                // The foot below already holds the bottom inset.
                .windowInsetsPadding(
                    chromeSafeDrawingInsets(side, margin)
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                )
                .padding(start = side, end = side, top = margin, bottom = foot),
            contentAlignment = if (chromeWide && !whole) Alignment.BottomEnd else Alignment.BottomCenter,
        ) {
            val width = when {
                whole -> KeyRoomPolicy.wholeWidth(if (quarter) maxHeight.value else maxWidth.value)
                wide -> KeyRoomPolicy.wideWidth(glassW, glassH, minWidth(true))
                else -> KeyRoomPolicy.uprightWidth(glassW, minWidth(false))
            }
            AnimatedVisibility(
                visibleState = openState,
                enter = if (reduced) fadeIn() else if (style.motion == MotionFeel.Springy)
                    slideInVertically(
                        spring(dampingRatio = 0.72f, stiffness = 380f,
                            visibilityThreshold = IntOffset.VisibilityThreshold)
                    ) { it / 3 } + fadeIn(styleSpec(false, style, Motion.sheet))
                else
                    slideInVertically(styleSpec(false, style, Motion.sheet, Motion.decelerate)) { it / 3 } +
                        fadeIn(styleSpec(false, style, Motion.sheet)),
                exit = if (reduced) fadeOut() else
                    slideOutVertically(styleSpec(false, style, Motion.settle, Motion.accelerate)) { it / 2 } +
                        fadeOut(styleSpec(false, style, Motion.settle, Motion.accelerate)),
            ) {
              // The rise from the plate is along the chrome, so it stands outside the turn; the pull
              // that sends the pane away is along the reader's own down, so it stands inside it.
              Box(
                  Modifier
                      .then(
                          if (entryReveal == null) Modifier else Modifier
                              .onSizeChanged { entryReveal.setTravelPx(it.height.toFloat()) }
                              .graphicsLayer {
                                  val risen = entryReveal.progress
                                  alpha = risen
                                  translationY = (1f - risen) * size.height
                              }
                      )
                      .uprightRotate(turn),
              ) {
               CompositionLocalProvider(
                   LocalChromeLandscape provides wide,
                   // A turned pane already faces its reader.
                   LocalUiUpright provides if (Math.floorMod(turn, 4) == 0) LocalUiUpright.current else 0,
               ) {
                Box(
                    Modifier
                        .offset { IntOffset(0, dismissal.offsetPx.roundToInt()) }
                        // A window narrower than the room's layout cuts its sides rather than its keys.
                        .requiredWidth(width.dp)
                        .heightIn(max = height.dp)
                        .nestedScroll(pull)
                        // Heard on the way down to the body, so a pull is judged before it begins.
                        .pointerInput(pull) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                pull.fingerDown()
                            }
                        }
                        // Swallow taps, so only the glass around the pane closes it.
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) },
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .then(
                                if (cover == null) Modifier else Modifier.onGloballyPositioned {
                                    cover.pane = it
                                    cover.moves++
                                }
                            )
                            .graphicsLayer { alpha = paneAlpha() }
                            .drawBehind { drawRoomPane(frame.signal(), KeyRoomPolicy.TINT_OVER_SCOPE) },
                    )
                    // On a short glass the pane is shorter than its room, and the room scrolls. Its
                    // far edge fades, so a key cut by the pane's foot reads as more to draw up
                    // (the tower's file keys sideways, seen in the room pictures, 2026-12-05).
                    val scroll = rememberScrollState()
                    Box(Modifier.roomFade(scroll).verticalScroll(scroll, overscrollEffect = null)) {
                        Box(Modifier.size(width.dp, height.dp)) { body(frame, wide, width) }
                    }
                    // The grab line's strip pulls the pane down.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(KeyRoomPolicy.HEAD.dp)
                            .pointerInput(style.motion, reduced) {
                                detectVerticalDragGestures(
                                    onDragStart = { dismissal.begin() },
                                    onDragEnd = { settleDismiss(0f) },
                                    onDragCancel = { settleDismiss(0f) },
                                ) { change, delta ->
                                    if (delta > 0f || dismissal.rawPx > 0f) {
                                        change.consume()
                                        dismissal.dragBy(delta)
                                    }
                                }
                            },
                    )
                }
               }
              }
            }
        }
    }
}

// ── What a room is made of: keys laid out in dp by a plain plan, and words set on baselines. ──

/** Cream, the room's still ink, at [alpha]. A room is dark glass in every theme. */
internal fun roomCream(alpha: Float): Color = Color(0xFFECE2CD).copy(alpha = alpha)

/**
 * A key of a room: a node on its touch box that draws its drawn box. [draw] gets the drawn
 * box in px, this frame's signal, and the press fading from 1 to 0.
 */
@Composable
internal fun RoomCellNode(
    cell: RoomCell,
    frame: RoomFrame,
    label: String,
    enabled: Boolean = true,
    dim: Boolean = false,
    onClick: () -> Unit,
    draw: DrawScope.(box: Rect, s: RoomSignal, flash: Float) -> Unit,
) = RoomCellNode(cell.box, cell.touch, frame, label, enabled, dim, onClick, draw)

/** The same key, for a room whose layout has cells of its own kind. */
@Composable
internal fun RoomCellNode(
    drawn: BarBox,
    touch: BarBox,
    frame: RoomFrame,
    label: String,
    enabled: Boolean = true,
    dim: Boolean = false,
    onClick: () -> Unit,
    draw: DrawScope.(box: Rect, s: RoomSignal, flash: Float) -> Unit,
) {
    val d = LocalDensity.current.density
    val box = remember(drawn, touch, d) { drawn.pxIn(touch, d) }
    val pressAt = remember { FloatArray(1) { BarMotion.NEVER } }
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .offset(touch.x.dp, touch.y.dp)
            .size(touch.w.dp, touch.h.dp)
            .alpha(if (dim) DIM else 1f)
            .semantics { contentDescription = label }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button) {
                pressAt[0] = frame.now()
                frame.nudge()
                onClick()
            }
            .drawBehind {
                val s = frame.signal()
                draw(box, s, BarMotion.flash(s.t, pressAt[0]))
            },
    )
}

/** A thing a room cannot use just now is drawn this faint, as the mock draws it. */
internal const val DIM = 0.35f

/** The cell's drawn box in px, measured from the corner of [within]. */
internal fun RoomCell.drawnIn(within: BarBox, d: Float): Rect = box.pxIn(within, d)

/** This box in px, measured from the corner of [within]. */
internal fun BarBox.pxIn(within: BarBox, d: Float): Rect = Rect(
    (x - within.x) * d, (y - within.y) * d, (right - within.x) * d, (bottom - within.y) * d,
)

/**
 * A word of a room, set by its baseline: ([x], [baseline]) in dp is its left end, its middle
 * ([anchor] 0.5) or its right end ([anchor] 1). Its size is in dp, so the room keeps its
 * drawn proportions. A word that only repeats its key's description is [quiet] to a reader.
 */
@Composable
internal fun RoomWord(
    text: String,
    x: Float,
    baseline: Float,
    sizeDp: Float,
    color: Color,
    anchor: Float = 0f,
    quiet: Boolean = true,
) {
    val size = with(LocalDensity.current) { sizeDp.dp.toSp() }
    Mono(
        text, color, size,
        Modifier
            .layout { measurable, _ ->
                val placeable = measurable.measure(Constraints())
                val line = placeable[FirstBaseline]
                val rise = if (line == AlignmentLine.Unspecified) placeable.height else line
                layout(0, 0) {
                    placeable.place(
                        (x.dp.toPx() - anchor * placeable.width).roundToInt(),
                        (baseline.dp.toPx() - rise).roundToInt(),
                    )
                }
            }
            .then(if (quiet) Modifier.clearAndSetSemantics { } else Modifier),
    )
}
