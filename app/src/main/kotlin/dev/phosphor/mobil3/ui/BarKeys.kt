package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ── The bar, assembled: one plate of cut glass, the keys standing on it, the title and the
//    seek wire in one strip. Geometry comes from BarLayout, motion from BarMotion, the stones
//    and the door keys' pictures from GlassStone and DoorKeyArt. Everything that moves is
//    drawn from the bar's clock inside draw lambdas, so a frame recomposes nothing. ──

internal enum class BarSlot { Prev, Play, Next, Tv, Tower, Faders, Title, Time, Lane }

/**
 * Where the screen finds the bar that is up, so a key's room can draw on its clock and its
 * signal. The bar's memory itself belongs to one showing of the console: its stamps are times
 * on that showing's clock, and mean nothing on the next one's.
 */
@Stable
internal class BarLink {
    var bar: BarState? by mutableStateOf(null)
}

/** What one showing of the console keeps between frames. */
@Stable
internal class BarState {
    val signal = BarSignal()

    /** The console's clock while the console is up: a key's room draws on it too. */
    var clock: BarClock? by mutableStateOf(null)

    /** Set by the layout pass, read by the drawings. */
    var plan: BarPlan? by mutableStateOf(null)
        private set
    private var planLandscape = false
    private var planFlags = -1
    private var planTime = 0f
    private var planTimeBrief = 0f

    /** The three transport stones, by seat. */
    val touches = arrayOf(
        StoneTouch(from = StoneKind.Prev, to = StoneKind.Prev),
        StoneTouch(from = StoneKind.Play, to = StoneKind.Play),
        StoneTouch(from = StoneKind.Next, to = StoneKind.Next),
    )

    /** By seat: when a door key was last pressed, and whether a finger rests on it now. */
    val doorPressAt = FloatArray(BarSeat.entries.size) { BarMotion.NEVER }
    val doorHeld = BooleanArray(BarSeat.entries.size)
    var titlePressAt = BarMotion.NEVER
    var timePressAt = BarMotion.NEVER

    private val pulseFrom = FloatArray(PULSES)
    private val pulseBorn = FloatArray(PULSES) { BarMotion.NEVER }
    private var pulseNext = 0

    fun planFor(
        landscape: Boolean, widthDp: Float, prev: Boolean, play: Boolean, next: Boolean, strip: Boolean,
        time: Float = 0f, timeBrief: Float = time,
    ): BarPlan {
        val flags = (if (prev) 1 else 0) or (if (play) 2 else 0) or (if (next) 4 else 0) or (if (strip) 8 else 0)
        val have = plan
        if (have != null && have.width == widthDp && planLandscape == landscape && planFlags == flags &&
            planTime == time && planTimeBrief == timeBrief
        ) return have
        val made = BarLayout.plan(
            BarLayout.profileFor(landscape, widthDp), widthDp, prev, play, next, strip, time, timeBrief,
        )
        planTime = time
        planTimeBrief = timeBrief
        planLandscape = landscape
        planFlags = flags
        plan = made
        return made
    }

    /** A tap runs out both ways along the plate's top edge, from above the key that took it. */
    fun pulse(seat: BarSeat, t: Float) {
        val p = plan ?: return
        val key = p.key(seat) ?: return
        pulseFrom[pulseNext] = p.topDistanceAt(key.cx)
        pulseBorn[pulseNext] = t
        pulseNext = (pulseNext + 1) % PULSES
    }

    fun pulseCount(): Int = PULSES
    fun pulseFrom(i: Int): Float = pulseFrom[i]
    fun pulseBorn(i: Int): Float = pulseBorn[i]

    companion object {
        const val PULSES = 6
        const val PULSE_S = 0.9f
        const val PULSE_DP_PER_S = 420f
    }
}

internal fun BarPlan.slot(slot: BarSlot): BarBox? = when (slot) {
    BarSlot.Prev -> touch(BarSeat.Prev)
    BarSlot.Play -> touch(BarSeat.Play)
    BarSlot.Next -> touch(BarSeat.Next)
    BarSlot.Tv -> touch(BarSeat.Tv)
    BarSlot.Tower -> touch(BarSeat.Tower)
    BarSlot.Faders -> touch(BarSeat.Faders)
    BarSlot.Title -> title
    BarSlot.Time -> time
    BarSlot.Lane -> strip
}

// ── A finger and a stone. Down: the stone rises to meet it and floods gold. Up on the key:
//    the click, each glyph in its own character. Off the key: it sets down. ──

internal fun StoneTouch.down(t: Float) {
    if (!hov) {
        hov = true
        hovAt = t
    }
    held = true
}

internal fun StoneTouch.click(t: Float, kind: StoneKind) {
    pressAt = t
    from = kind
    held = false
    if (hov) {
        hov = false
        outAt = t
    }
}

internal fun StoneTouch.leave(t: Float) {
    held = false
    if (hov) {
        hov = false
        outAt = t
    }
}

/**
 * Lays its children out by [BarSlot] on the plate [BarLayout] plans for the width it is
 * given. Which transport keys the plate has, and whether it has a strip, is read from the
 * children that are there: the console's own conditions decide once, where they are written.
 */
@Composable
internal fun BarPlate(
    bar: BarState,
    landscape: Boolean,
    modifier: Modifier = Modifier,
    /** The time's key, as wide as it stands this frame. Read as the plate is laid out. */
    timeWidth: () -> Float = { 0f },
    timeBrief: Float = 0f,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, constraints ->
        val widthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        fun has(slot: BarSlot) = measurables.any { it.layoutId == slot }
        val plan = bar.planFor(
            landscape, widthPx / density,
            prev = has(BarSlot.Prev), play = has(BarSlot.Play), next = has(BarSlot.Next),
            strip = has(BarSlot.Title) || has(BarSlot.Lane),
            time = if (has(BarSlot.Time)) timeWidth() else 0f,
            timeBrief = if (has(BarSlot.Time)) timeBrief else 0f,
        )
        val boxes = arrayOfNulls<BarBox>(measurables.size)
        val placeables = measurables.mapIndexed { i, measurable ->
            val box = (measurable.layoutId as? BarSlot)?.let(plan::slot)
            boxes[i] = box
            if (box == null) null else measurable.measure(
                Constraints.fixed((box.w * density).roundToInt(), (box.h * density).roundToInt()),
            )
        }
        layout(widthPx, (plan.height * density).roundToInt()) {
            placeables.forEachIndexed { i, placeable ->
                val box = boxes[i]
                if (placeable != null && box != null) {
                    placeable.place((box.x * density).roundToInt(), (box.y * density).roundToInt())
                }
            }
        }
    }
}

// ── The plate ──

internal class PlateScratch {
    val outline = Path()
    val inner = Path()
    val top = Path()
    val piece = Path()
    var forPlan: BarPlan? = null
    var forDp = 0f
    var forFoot = Float.NaN
    var corners = FloatArray(0)
    var innerCorners = FloatArray(0)
}

private object PlateInk {
    val PINK = Color(0xFFFFC4DA)
    val GOLD = Color(0xFFF1BF40)
}

/** The faceplate: glass that takes the beam's colour under its top edge, and a cut bevel. */
internal fun Modifier.barPlate(
    bar: BarState,
    clock: BarClock,
    p: Palette,
    alphaScale: Float,
    scratch: PlateScratch,
    /** How far under the plate's own box the glass ends, in px. The frame's foot is drawn there, to the pixel. */
    belowPx: () -> Int = { 0 },
    roomUp: () -> Float = { 0f },
): Modifier = drawBehind {
    val plan = bar.plan ?: return@drawBehind
    drawPlate(plan, bar, clock.read(), p, alphaScale, scratch, (size.height + belowPx()) / density, roomUp())
}

private fun Path.polygon(points: FloatArray, count: Int, d: Float, close: Boolean) {
    for (i in 0 until count) {
        val x = points[2 * i] * d
        val y = points[2 * i + 1] * d
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    if (close) close()
}

private fun DrawScope.drawPlate(
    plan: BarPlan, bar: BarState, t: Float, p: Palette, alphaScale: Float, s: PlateScratch, foot: Float, roomUp: Float,
) {
    val d = 1.dp.toPx()
    if (s.forPlan !== plan || s.forFoot != foot) {
        s.corners = BarLayout.stood(plan.outline, foot)
        s.innerCorners = BarLayout.inset(s.corners, BarLayout.BEVEL)
    }
    val o = s.corners
    val inn = s.innerCorners
    val n = o.size / 2
    if (s.forPlan !== plan || s.forDp != d || s.forFoot != foot) {
        s.outline.rewind()
        s.outline.polygon(o, n, d, close = true)
        s.inner.rewind()
        s.inner.polygon(inn, n, d, close = true)
        s.top.rewind()
        s.top.polygon(o, plan.topCount, d, close = false)
        s.forPlan = plan
        s.forDp = d
        s.forFoot = foot
    }
    val beam = p.liveAccent
    val ink = p.ink
    val env = bar.signal.env
    val lit = bar.signal.lit
    val h = foot * d
    val w = plan.width * d
    val alpha = (Dim.consoleAlpha * alphaScale).coerceIn(0f, 1f)
    val hair = Stroke(d)

    // The glass: the trace ghosts through it, a little more under the top edge than at the foot.
    val glassTop = lerp(p.surface, ink, 0.07f).copy(alpha = alpha * 0.88f)
    val glassFoot = lerp(p.surface, Color.Black, if (p.dark) 0.45f else 0.05f).copy(alpha = alpha)
    drawPath(s.outline, Brush.verticalGradient(listOf(glassTop, glassFoot), 0f, h))

    clipPath(s.outline) {
        // Light pools under the top edge in the beam's own colour.
        drawRect(
            Brush.verticalGradient(
                listOf(beam.copy(alpha = 0.1f + 0.16f * lit), beam.copy(alpha = 0f)), 0f, 52f * d,
            ),
            size = Size(w, 54f * d),
        )
    }

    // Each facet of the bevel takes the light it faces: pink from up-left, gold low-right,
    // the beam on the facets that look up at the scope.
    for (i in 0 until n) {
        val j = (i + 1) % n
        val ax = o[2 * i]
        val ay = o[2 * i + 1]
        val bx = o[2 * j]
        val by = o[2 * j + 1]
        val len = max(1e-6f, kotlin.math.hypot(bx - ax, by - ay))
        val nx = (by - ay) / len
        val ny = -(bx - ax) / len
        val pink = max(0f, -nx * 0.75f - ny * 0.66f)
        val gold = max(0f, nx * 0.7f + ny * 0.7f)
        s.piece.rewind()
        s.piece.moveTo(ax * d, ay * d)
        s.piece.lineTo(bx * d, by * d)
        s.piece.lineTo(inn[2 * j] * d, inn[2 * j + 1] * d)
        s.piece.lineTo(inn[2 * i] * d, inn[2 * i + 1] * d)
        s.piece.close()
        if (ny < -0.3f) drawPath(s.piece, beam.copy(alpha = 0.08f + 0.32f * env))
        drawPath(
            s.piece,
            if (gold > pink) PlateInk.GOLD.copy(alpha = 0.06f + 0.34f * gold)
            else PlateInk.PINK.copy(alpha = 0.08f + 0.36f * pink),
        )
    }
    // The mock threw a small cross of light where two facets of the top edge meet. Ben,
    // 2026-12-05, circling them on his phone: "remove the cross stuff". The corners are plain.
    drawPath(s.outline, ink.copy(alpha = 0.4f), style = hair)
    drawPath(s.top, ink.copy(alpha = 0.8f), style = hair)
    drawPath(s.inner, ink.copy(alpha = 0.15f), style = hair)
    for (i in 0 until n) {
        drawLine(
            ink.copy(alpha = 0.5f), Offset(o[2 * i] * d, o[2 * i + 1] * d),
            Offset(inn[2 * i] * d, inn[2 * i + 1] * d), d,
        )
    }

    // A tap runs out along the top wire.
    for (i in 0 until bar.pulseCount()) {
        val age = t - bar.pulseBorn(i)
        if (age < 0f || age >= BarState.PULSE_S) continue
        val fade = 1f - age / BarState.PULSE_S
        for (dir in -1..1 step 2) {
            val along = bar.pulseFrom(i) + dir * age * BarState.PULSE_DP_PER_S
            val x = plan.topX(along)
            if (x.isNaN()) continue
            val at = Offset(x * d, plan.topY(along) * d)
            drawCircle(beam.copy(alpha = 0.22f * fade), 5f * d, at)
            drawCircle(beam.copy(alpha = fade), 1.8f * d, at)
        }
    }

    // Nothing lives in the quiet square: it is where a thumb starts its swipe up. Its mark
    // fades as a room comes up, since there is nothing left to swipe up then.
    val mark = 0.3f * (1f - roomUp)
    if (mark > 0.004f) plan.quiet?.let { q ->
        val x = q.cx * d
        val y = (q.cy - 1.5f * sin(t * 1.6f)) * d
        val chevron = ink.copy(alpha = mark)
        drawLine(chevron, Offset(x - 6f * d, y + 3f * d), Offset(x, y - 3f * d), 1.3f * d, StrokeCap.Round)
        drawLine(chevron, Offset(x, y - 3f * d), Offset(x + 6f * d, y + 3f * d), 1.3f * d, StrokeCap.Round)
    }
}

// ── The keys ──

/**
 * A transport stone. [kind] is the glyph the player reports now; while a click plays, the
 * stone finishes the old glyph's move before it turns into the new one.
 */
@Composable
internal fun GlassStoneKey(
    kind: StoneKind,
    seat: BarSeat,
    bar: BarState,
    clock: BarClock,
    p: Palette,
    reduced: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    designator: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val touch = bar.touches[seat.ordinal]
    val shown by rememberUpdatedState(kind)
    // A stone with nothing to do stays in its seat, dim.
    val presence by animateFloatAsState(
        if (enabled) 1f else BarLayout.IDLE_STONE_ALPHA, motionSpec(reduced, Motion.settle), label = "stone",
    )
    val scratch = remember { StoneScratch() }
    val upright = LocalUiUpright.current
    val style = LocalRoomStyle.current
    LaunchedEffect(interaction, touch) {
        interaction.interactions.collect {
            when (it) {
                is PressInteraction.Press -> touch.down(clock.now())
                is PressInteraction.Release -> touch.held = false
                is PressInteraction.Cancel -> touch.leave(clock.now())
            }
            clock.nudge()
        }
    }
    Box(
        modifier
            .semantics { contentDescription = label }
            .graphicsLayer { alpha = presence }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button) {
                touch.click(clock.now(), shown)
                bar.pulse(seat, clock.now())
                clock.nudge()
                onClick()
            }
            .drawBehind {
                val t = clock.read()
                val plan = bar.plan ?: return@drawBehind
                val key = plan.key(seat) ?: return@drawBehind
                val box = plan.touch(seat) ?: return@drawBehind
                val d = 1.dp.toPx()
                val signal = bar.signal
                touch.to = shown
                val frame = BarMotion.pose(
                    seat, shown == StoneKind.Pause, touch, t, signal.env, signal.beatAt, signal.beatAcc, reduced,
                )
                val height = plan.stoneHeight(seat)
                val look = StoneLook(
                    yaw = BarMotion.yaw(seat, t, reduced),
                    pitch = BarMotion.pitch(seat, t, reduced),
                    beam = p.liveAccent,
                    lit = signal.lit,
                )
                val center = Offset((key.cx - box.x) * d, (plan.stoneCenterY(seat) - box.y) * d)
                rotate(upright * -90f, center) {
                    // Where a hop lands, a ring runs out over the plate and is gone.
                    val age = BarMotion.landed(seat, t, signal.beatAt)
                    val ring = if (reduced) 0f else BarMotion.rippleAlpha(age, signal.env)
                    if (ring > 0.004f) {
                        val r = BarMotion.rippleRadius(age) * d
                        val flat = 0.26f * r
                        drawOval(
                            p.liveAccent.copy(alpha = ring),
                            Offset(center.x - r, center.y + (height / 2f + 1f) * d - flat),
                            Size(2f * r, 2f * flat), style = Stroke(1.2f * d),
                        )
                    }
                    drawStone(frame.kind, center, height * d, frame.pose, look, scratch)
                }
            },
    ) {
        if (style.designators && designator != null) {
            Mono(
                designator, p.muted, Type.dataXs,
                Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 2.dp),
                letterSpacing = 1.2.sp,
            )
        }
    }
}

/** A door key: the TV, the tower or the faders, raised from the plate and written on by the beam. */
@Composable
internal fun DoorKey(
    kind: StoneKind,
    seat: BarSeat,
    bar: BarState,
    clock: BarClock,
    p: Palette,
    reduced: Boolean,
    mode: Int,
    label: String,
    modifier: Modifier = Modifier,
    designator: String? = null,
    open: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    // The art counts the faces in the order they ship; the engine has its own numbers for them.
    val face by rememberUpdatedState(ScopeModeIds.indexOf(mode).coerceAtLeast(0))
    // Its room standing open keeps the key lit. Read only where it is drawn.
    val roomOpen by animateFloatAsState(
        if (open) 1f else 0f, motionSpec(reduced, Motion.settle), label = "doorOpen",
    )
    val scratch = remember { StoneScratch() }
    val upright = LocalUiUpright.current
    val style = LocalRoomStyle.current
    LaunchedEffect(interaction, bar) {
        interaction.interactions.collect {
            bar.doorHeld[seat.ordinal] = it is PressInteraction.Press
            clock.nudge()
        }
    }
    Box(
        modifier
            .semantics { contentDescription = label }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                bar.doorPressAt[seat.ordinal] = clock.now()
                bar.pulse(seat, clock.now())
                clock.nudge()
                onClick()
            }
            .drawBehind {
                val t = clock.read()
                val plan = bar.plan ?: return@drawBehind
                val key = plan.key(seat) ?: return@drawBehind
                val box = plan.touch(seat) ?: return@drawBehind
                val d = 1.dp.toPx()
                val signal = bar.signal
                val press =
                    if (bar.doorHeld[seat.ordinal]) 1f else BarMotion.flash(t, bar.doorPressAt[seat.ordinal])
                val door = DoorSignal(
                    t = t, sig = signal.sig, env = signal.env, mode = face, live = signal.env > BarSignal.DARK * 2f,
                    beam = p.liveAccent, ph = signal.ph, rxAt = signal.rxAt, beatAt = signal.beatAt,
                    lit = signal.lit, press = press, open = roomOpen,
                    turn = if (reduced) 1f else BarMotion.swing(seat, t),
                )
                // The TV and the tower stand a hair lower than the faders, as drawn.
                val drop = if (seat == BarSeat.Faders) 0f else 1f
                val center = Offset((key.cx - box.x) * d, (key.cy + drop - box.y) * d)
                rotate(upright * -90f, center) {
                    drawDoorKey(kind, center, plan.doorScale, door, scratch)
                }
            },
    ) {
        if (style.designators && designator != null) {
            Mono(
                designator, p.muted, Type.dataXs,
                Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 2.dp),
                letterSpacing = 1.2.sp,
            )
        }
    }
}

// ── The seek wire, alive like the dial: the played part carries a wave that runs toward the
//    head, and on each beat a pulse leaves the head and runs back along it, lighting the
//    ticks it passes. The rest is a still hairline with its ticks. Drawn on the same inset
//    track the seek gesture reads, so the head is where the finger put it. ──

internal fun Modifier.seekWire(
    p: Palette,
    fraction: (Float) -> Float,
    bar: BarState,
    clock: BarClock,
    reduced: Boolean,
    scratch: Path,
): Modifier = drawBehind {
    val geometry = SliderGeometry(size.width, density)
    val plan = bar.plan ?: return@drawBehind
    val strip = plan.strip ?: return@drawBehind
    val now = clock.read()
    val d = 1.dp.toPx()
    val y = (plan.wireY - strip.y) * d
    val x0 = geometry.start
    val x1 = geometry.end
    val head = geometry.xAt(fraction(now))
    val ink = p.ink
    val beam = sliderAccent(p)
    val env = if (reduced) 0f else bar.signal.env
    val sig = bar.signal.sig
    val beatAge = now - bar.signal.beatAt
    val pulse = if (env > BarSignal.DARK * 2f) BarMotion.pulse(beatAge) else 0f
    val pulseX = head - BarMotion.PULSE_DP_S * beatAge * d

    // How far the wave lifts the wire at x: nothing at the left post, most near the head,
    // and a bump upward where the beat's pulse is passing.
    fun lift(x: Float): Float {
        val back = (head - x) / d
        val wave = sin(back * 0.21f - sig * 8f) * 3f * env * (0.3f + 0.7f * exp(-back / 70f))
        val bump = 4f * env * pulse * BarMotion.bell((x - pulseX) / (8f * d))
        return min(1f, (x - x0) / (14f * d)) * (wave - bump) * d
    }
    // The rest of the wire is the same string: it leaves the head where the wave holds it and
    // settles flat within a thumb, so the two never meet as a step (the 2 px stair).
    if (head < x1) {
        val settle = min(12f * d, x1 - head)
        val held = y + lift(head)
        scratch.rewind()
        scratch.moveTo(head, held)
        scratch.cubicTo(head + settle * 0.5f, held, head + settle * 0.5f, y, head + settle, y)
        scratch.lineTo(x1, y)
        drawPath(scratch, ink.copy(alpha = 0.42f), style = Stroke(d))
    }
    for (i in 0..10) {
        val x = x0 + (x1 - x0) * i / 10f
        val major = i % 5 == 0
        val lit = if (x <= head) pulse * BarMotion.bell((x - pulseX) / (10f * d)) else 0f
        drawLine(
            if (lit > 0.06f) beam.copy(alpha = 0.35f + 0.65f * lit) else ink.copy(alpha = if (major) 0.62f else 0.26f),
            Offset(x, y + 3.5f * d), Offset(x, y + (if (major) 7f else 5.5f) * d), d,
        )
    }
    if (head > x0) {
        val steps = max(2, ((head - x0) / (2.5f * d)).roundToInt())
        scratch.rewind()
        scratch.moveTo(x0, y + lift(x0))
        for (i in 1..steps) {
            val x = x0 + (head - x0) * i / steps
            scratch.lineTo(x, y + lift(x))
        }
        // Brightest at the head, a third as bright three thumbs back.
        val played = Brush.horizontalGradient(
            listOf(beam.copy(alpha = 0.33f), beam.copy(alpha = 0.56f), beam),
            startX = head - 180f * d, endX = head,
        )
        // Its glow grows toward the head: a bloom in three soft steps, as every written line has.
        val pen = 1.4f * d
        val blur = 9f * d
        for (g in 0 until GlassMath.GLOW_LAYERS) {
            drawPath(scratch, Brush.horizontalGradient(
                listOf(beam.copy(alpha = 0f), beam.copy(alpha = GlassMath.glowAlpha(pen, blur, g))),
                startX = head - 90f * d, endX = head,
            ), style = Stroke(GlassMath.glowWidth(pen, blur, g), cap = StrokeCap.Round))
        }
        drawPath(scratch, played, style = Stroke(pen, cap = StrokeCap.Round))
        if (pulse > 0.05f && pulseX > x0 - 24f * d) {
            // The pulse is the wire itself, brighter for the width of a fingertip.
            fun lamp(alpha: Float) = Brush.horizontalGradient(
                0f to beam.copy(alpha = 0f), 0.5f to beam.copy(alpha = alpha), 1f to beam.copy(alpha = 0f),
                startX = pulseX - 16f * d, endX = pulseX + 16f * d,
            )
            drawPath(scratch, lamp(0.3f * pulse), style = Stroke(5f * d, cap = StrokeCap.Round))
            drawPath(scratch, lamp(0.7f * pulse), style = Stroke(1.4f * d, cap = StrokeCap.Round))
        }
    }
    // The head: a dot the beam writes, with its bloom fading out around it.
    val at = Offset(head, y + lift(head))
    val reach = 9.3f * d
    drawCircle(Brush.radialGradient(listOf(beam.copy(alpha = 0.29f), beam.copy(alpha = 0f)), at, reach), reach, at)
    drawCircle(beam, 2.3f * d, at)
}

// ── The time's key: where the song stands, on gold glass so it is not taken for the title's
//    key beside it. Small it says 1:23; a tap opens it to 1:23 / 3:45, and another shuts it
//    (Ben, 2027-01-01: "smaller or larger info ... "1:23" shown in that little square"). ──

internal object TrackTime {
    /** JetBrains Mono: every sign is six tenths of its size wide. */
    const val CHAR_W = BarLayout.TITLE_SP * 0.6f
    const val PAD = 6f
    private const val BETWEEN = " / "

    /** 1:23, and 1:02:03 from an hour on. */
    fun brief(ms: Long): String {
        val s = ms.coerceAtLeast(0L) / 1000
        return if (s < 3600) String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
        else String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    }

    /** 1:23.456, for a finger on the wire. */
    fun exact(ms: Long): String =
        brief(ms) + String.format(Locale.ROOT, ".%03d", ms.coerceAtLeast(0L) % 1000)

    /** The place, as wide as the track's length, so nothing on the line moves as it counts. */
    fun here(positionMs: Long, durationMs: Long): String =
        brief(positionMs).padStart(brief(durationMs).length)

    fun whole(durationMs: Long): String = BETWEEN + brief(durationMs)

    fun width(durationMs: Long, open: Boolean): Float {
        val n = brief(durationMs).length
        return 2f * PAD + CHAR_W * if (open) 2 * n + BETWEEN.length else n
    }
}

internal fun Modifier.timePlate(p: Palette, bar: BarState, clock: BarClock): Modifier = drawBehind {
    val f = BarMotion.flash(clock.read(), bar.timePressAt)
    val d = 1.dp.toPx()
    val w = size.width
    val h = size.height
    drawRect(PlateInk.GOLD.copy(alpha = 0.16f + 0.4f * f))
    val light = Color.White.copy(alpha = 0.16f)
    val shade = Color.Black.copy(alpha = 0.5f)
    drawRect(light, Offset(d, d), Size(w - 2f * d, 1.2f * d))
    drawRect(light, Offset(d, d), Size(1.2f * d, h - 2f * d))
    drawRect(shade, Offset(d, h - 2.2f * d), Size(w - 2f * d, 1.2f * d))
    drawRect(shade, Offset(w - 2.2f * d, d), Size(1.2f * d, h - 2f * d))
    drawRect(
        lerp(PlateInk.GOLD, p.ink, 0.3f).copy(alpha = 0.8f),
        Offset(0.5f * d, 0.5f * d), Size(w - d, h - d), style = Stroke(d),
    )
}

// ── The title, when it is a key: its plate grows from nothing at the left into a real
//    button at the right end, and the arrow on that button is written in the beam. ──

internal val TitleCapRoom = (BarLayout.TITLE_H + 3f + 6f).dp

internal fun Modifier.titlePlate(p: Palette, bar: BarState, clock: BarClock): Modifier = drawBehind {
    val f = BarMotion.flash(clock.read(), bar.titlePressAt)
    val d = 1.dp.toPx()
    val w = size.width
    val h = size.height
    val cap = h + 3f * d
    val capX = w - cap
    val ink = p.ink
    val beam = p.liveAccent
    drawRect(
        Brush.horizontalGradient(
            0f to ink.copy(alpha = 0f), 0.5f to ink.copy(alpha = 0.035f), 1f to ink.copy(alpha = 0.15f + 0.25f * f),
        ),
    )
    val edge = Brush.horizontalGradient(0.05f to ink.copy(alpha = 0f), 1f to ink.copy(alpha = 0.66f))
    drawLine(edge, Offset(0f, 0.5f * d), Offset(w, 0.5f * d), d)
    drawLine(edge, Offset(0f, h - 0.5f * d), Offset(w, h - 0.5f * d), d)
    drawRect(beam.copy(alpha = 0.14f + 0.5f * f), Offset(capX, 0f), Size(cap, h))
    val light = Color.White.copy(alpha = 0.2f)
    val shade = Color.Black.copy(alpha = 0.55f)
    drawRect(light, Offset(capX + d, d), Size(cap - 2f * d, 1.2f * d))
    drawRect(light, Offset(capX + d, d), Size(1.2f * d, h - 2f * d))
    drawRect(shade, Offset(capX + d, h - 2.2f * d), Size(cap - 2f * d, 1.2f * d))
    drawRect(shade, Offset(w - 2.2f * d, d), Size(1.2f * d, h - 2f * d))
    drawRect(ink.copy(alpha = 0.85f), Offset(capX + 0.5f * d, 0.5f * d), Size(cap - d, h - d), style = Stroke(d))
    val mx = capX + cap / 2f
    val my = h / 2f
    val r = min(3.6f * d, h / 4.4f)
    val pen = 1.4f * d
    drawLine(beam, Offset(mx - r, my + r), Offset(mx + r, my - r), pen, StrokeCap.Round)
    drawLine(beam, Offset(mx - r * 0.4f, my - r), Offset(mx + r, my - r), pen, StrokeCap.Round)
    drawLine(beam, Offset(mx + r, my - r), Offset(mx + r, my + r * 0.4f), pen, StrokeCap.Round)
}
