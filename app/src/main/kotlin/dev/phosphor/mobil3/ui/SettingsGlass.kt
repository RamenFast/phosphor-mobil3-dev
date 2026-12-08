package dev.phosphor.mobil3.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

// The settings glass, drawn (Ben's sketch of 2026-12-04, design mock 5): twelve doors, each
// one big moving icon over its name, and under them six slots that wait for what he changes
// most. A tap opens a door's page; the tapped icon then waits in a half-moon on the left
// edge with an arrow under it, and a tap there goes back to the twelve.
//
// Doors.kt lays the glass out, DoorIcons.kt writes the icons; this file is the glass's own
// motion (how a page arrives, how a tap flashes, how the glass clears while a slider is
// held so the scope shows through) and the two pieces that draw: DoorsGrid and DoorMoon.

internal object GlassOfDoors {
    /** A time long past: nothing flashes, everything has arrived. */
    const val NEVER = -9f

    /** How long the doors, or a page, take to arrive. */
    const val ARRIVE_S = 0.3f
    const val TILE_FLASH_S = 0.22f
    const val QUICK_FLASH_S = 0.3f
    const val BACK_FLASH_S = 0.25f

    /** Each door's icon runs this much later than the one before, so the twelve never move as one. */
    const val STAGGER_S = 0.61f

    const val UP_ICON = 54f
    const val SIDE_ICON = 46f
    /** From a tile's top to its icon's middle. */
    const val UP_ICON_DROP = 48f
    const val SIDE_ICON_DROP = 34f
    /** From a tile's bottom up to its name's baseline. */
    const val UP_NAME_RISE = 15f
    const val SIDE_NAME_RISE = 10f
    const val UP_TITLE_Y = 26f
    const val SIDE_TITLE_Y = 20f
    const val UP_QUICK_LABEL_RISE = 9f
    const val SIDE_QUICK_LABEL_RISE = 5f
    const val LABEL_INSET = 2f

    const val MOON_ICON = 30f
    /** The moon's icon stands this share of its radius in from the edge, and a little above its middle. */
    const val MOON_ICON_IN = 0.43f
    const val MOON_ICON_RISE = 9f
    const val MOON_ARROW_DROP = 27f
    const val MOON_GLOW_REACH = 2.3f
    const val RINGS = 3
    const val RAYS = 9
    const val RAY_FROM = 1.07f

    /** How much of a tap's flash is left [since] seconds after it. */
    fun flash(since: Float, tau: Float): Float = exp(-max(since, 0f) / tau)

    /** How far the doors, or a page, have arrived [since] seconds after the tap. Reduced motion cuts. */
    fun arrive(since: Float, reduced: Boolean): Float = if (reduced) 1f else DoorIcons.ease(since / ARRIVE_S)

    fun gridAlpha(arrived: Float): Float = 0.25f + 0.75f * arrived
    fun pageAlpha(arrived: Float): Float = 0.2f + 0.8f * arrived

    /** A row of an open page: it arrives with the page, and clears with the glass unless the finger is on it. */
    fun rowAlpha(arrived: Float, clear: Float, held: Boolean): Float = pageAlpha(arrived) * (if (held) 1f else dim(clear))

    /**
     * The glass clearing while a slider is held, and coming back when it is let go: the
     * mock's 0.22 of the way each frame at sixty frames a second, for a frame of any length.
     */
    fun clearStep(clear: Float, held: Boolean, dt: Float): Float {
        if (!(dt > 0f)) return clear
        val k = 1f - 0.78f.pow(dt * 60f)
        return GlassMath.clamp(clear + ((if (held) 1f else 0f) - clear) * k)
    }

    /** What everything but the held slider keeps of itself on a glass [clear] of the way cleared. */
    fun dim(clear: Float): Float = 1f - 0.9f * clear

    /** What the pane behind the settings keeps. */
    fun paneAlpha(clear: Float): Float = 1f - 0.93f * clear

    fun iconSize(wide: Boolean): Float = if (wide) SIDE_ICON else UP_ICON
    fun iconDrop(wide: Boolean): Float = if (wide) SIDE_ICON_DROP else UP_ICON_DROP
    fun nameRise(wide: Boolean): Float = if (wide) SIDE_NAME_RISE else UP_NAME_RISE
    fun titleY(wide: Boolean): Float = if (wide) SIDE_TITLE_Y else UP_TITLE_Y
    fun quickLabelRise(wide: Boolean): Float = if (wide) SIDE_QUICK_LABEL_RISE else UP_QUICK_LABEL_RISE

    /** The moon's glow swelling and settling, 0..1. */
    fun moonPulse(t: Float): Float = 0.5f + 0.5f * sin(t * 2.1f)

    /** Where ring [i] of the moon is on its way out, 0 until 1. */
    fun ringPhase(t: Float, i: Int): Float {
        val x = t * 0.4f + i.toFloat() / RINGS
        return x - floor(x)
    }

    fun ringAlpha(phase: Float): Float = 0.55f * (1f - phase) * (1f - phase)
    /** In moon radii. */
    fun ringRadius(phase: Float): Float = 1.04f + 0.8f * phase

    /** Which way ray [i] of the moon points: the nine fan over the half turn that faces the page. */
    fun rayAngle(i: Int): Float = -GlassMath.TAU / 4f + (i + 0.5f) * (GlassMath.TAU / 2f) / RAYS
    /** How far it reaches, in moon radii. */
    fun rayReach(t: Float, i: Int): Float = 1.12f + 0.16f * (0.5f + 0.5f * sin(t * 2.6f + i * 1.7f))
}

/** What the glass of doors holds between frames: the open door, when things were tapped, how far it has cleared. */
@Stable
internal class DoorGlassState(start: SettingsDoor? = null) {
    /** The door whose page is up, or null for the twelve. */
    var open by mutableStateOf(start)
        private set

    /** A finger holds a slider: the glass clears so the scope shows through. */
    var held by mutableStateOf(false)

    var clear = 0f
        private set

    /** The page's row the finger is on, or was last on: it stays lit while the rest clear and come back. */
    var heldRow = NO_ROW
        private set
    var openedAt = GlassOfDoors.NEVER
        private set
    var backAt = GlassOfDoors.NEVER
        private set
    var backFlashAt = GlassOfDoors.NEVER
        private set
    val tileFlashAt = FloatArray(SettingsDoor.entries.size) { GlassOfDoors.NEVER }
    val quickFlashAt = FloatArray(Doors.QUICK_SLOTS) { GlassOfDoors.NEVER }

    /** Once a frame, before anything draws. */
    fun step(dt: Float) {
        clear = GlassOfDoors.clearStep(clear, held, dt)
    }

    /** Reduced motion: there are no frames to ease over, so the glass is simply clear or not. */
    fun snap() {
        clear = if (held) 1f else 0f
    }

    /** A slider in [row] is taken, or let go. Letting go of another row than the held one changes nothing. */
    fun hold(row: Int, on: Boolean) {
        if (on) {
            heldRow = row
            held = true
        } else if (row == heldRow) {
            held = false
        }
    }

    fun enter(door: SettingsDoor, t: Float) {
        heldRow = NO_ROW
        held = false
        tileFlashAt[door.ordinal] = t
        open = door
        openedAt = t
    }

    /** The half-moon was tapped. */
    fun leave(t: Float) {
        backFlashAt = t
        backAt = t
        held = false
        heldRow = NO_ROW
        open = Doors.afterMoon()
    }

    fun touchQuick(slot: Int, t: Float) {
        if (slot in quickFlashAt.indices) quickFlashAt[slot] = t
    }

    /** The glass comes down. The door stays; every stamp goes, because the next clock starts from nothing. */
    fun rest() {
        held = false
        heldRow = NO_ROW
        clear = 0f
        openedAt = GlassOfDoors.NEVER
        backAt = GlassOfDoors.NEVER
        backFlashAt = GlassOfDoors.NEVER
        tileFlashAt.fill(GlassOfDoors.NEVER)
        quickFlashAt.fill(GlassOfDoors.NEVER)
    }

    companion object {
        const val NO_ROW = -1
    }
}

/** The words of the glass, measured once for a form. */
private class DoorWords(
    val names: List<TextLayoutResult>,
    val settings: TextLayoutResult,
    val quick: TextLayoutResult,
    val later: TextLayoutResult,
)

/**
 * The twelve doors and the six waiting slots, as tall as Doors.grid says for the width it
 * is given. [clock] is the glass's frame clock; its owner steps [state] each frame.
 */
@Composable
internal fun DoorsGrid(
    state: DoorGlassState, clock: BarClock, wide: Boolean, cream: Color, beam: Color, reduced: Boolean,
    modifier: Modifier = Modifier, onOpen: (SettingsDoor) -> Unit = {},
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthDp = maxWidth.value
        val plan = remember(wide, widthDp) { Doors.grid(wide, widthDp) }
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val words = remember(measurer, density, wide) {
            with(density) {
                fun style(dp: Float) = TextStyle(fontFamily = MonoFace, fontSize = dp.dp.toSp())
                DoorWords(
                    SettingsDoor.entries.map { measurer.measure(it.title, style(if (wide) 10f else 10.5f)) },
                    measurer.measure("SETTINGS", style(10f)),
                    measurer.measure("QUICK", style(10f)),
                    measurer.measure("later", style(9.5f)),
                )
            }
        }
        val brush = remember { DoorIconBrush() }
        val pens = remember(density) {
            val d = density.density
            Pair(Stroke(d), Stroke(d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * d, 4f * d))))
        }
        Canvas(
            Modifier.fillMaxWidth().height(plan.height.dp).pointerInput(plan) {
                detectTapGestures { at ->
                    val d = 1.dp.toPx()
                    val slot = plan.quick.indexOfFirst { it.contains(at.x / d, at.y / d) }
                    if (slot >= 0) {
                        state.touchQuick(slot, clock.now())
                        clock.nudge()
                    }
                }
            },
        ) {
            val d = 1.dp.toPx()
            val now = clock.read()
            val fade = GlassOfDoors.gridAlpha(GlassOfDoors.arrive(now - state.backAt, reduced))
            val ink = cream.alpha * fade
            val inset = (Doors.PAD + GlassOfDoors.LABEL_INSET) * d
            drawText(
                words.settings, cream.copy(alpha = 0.6f * ink),
                Offset(inset, GlassOfDoors.titleY(wide) * d - words.settings.firstBaseline),
            )
            for (door in SettingsDoor.entries) {
                val i = door.ordinal
                val q = plan.tile(door)
                val fl = GlassOfDoors.flash(now - state.tileFlashAt[i], GlassOfDoors.TILE_FLASH_S)
                drawRect(cream.copy(alpha = (0.035f + 0.1f * fl) * ink), Offset(q.x * d, q.y * d), Size(q.w * d, q.h * d))
                drawRect(
                    cream.copy(alpha = (0.2f + 0.5f * fl) * ink),
                    Offset((q.x + 0.5f) * d, (q.y + 0.5f) * d), Size((q.w - 1f) * d, (q.h - 1f) * d), style = pens.first,
                )
                brush.draw(
                    this, door, Offset(q.cx * d, (q.y + GlassOfDoors.iconDrop(wide)) * d), GlassOfDoors.iconSize(wide) * d,
                    now + i * GlassOfDoors.STAGGER_S, cream, beam, reduced, 1.4f * d, fade,
                )
                val name = words.names[i]
                drawText(
                    name, cream.copy(alpha = 0.9f * ink),
                    Offset(q.cx * d - name.size.width / 2f, (q.bottom - GlassOfDoors.nameRise(wide)) * d - name.firstBaseline),
                )
            }
            val quickTop = plan.quick.first().y - GlassOfDoors.quickLabelRise(wide)
            drawText(words.quick, cream.copy(alpha = 0.6f * ink), Offset(inset, quickTop * d - words.quick.firstBaseline))
            drawText(
                words.later, cream.copy(alpha = 0.34f * ink),
                Offset(size.width - inset - words.later.size.width, quickTop * d - words.later.firstBaseline),
            )
            for ((i, q) in plan.quick.withIndex()) {
                val fl = GlassOfDoors.flash(now - state.quickFlashAt[i], GlassOfDoors.QUICK_FLASH_S)
                drawRect(
                    cream.copy(alpha = (0.2f + 0.4f * fl) * ink),
                    Offset((q.x + 0.5f) * d, (q.y + 0.5f) * d), Size((q.w - 1f) * d, (q.h - 1f) * d), style = pens.second,
                )
                val plus = cream.copy(alpha = (0.22f + 0.5f * fl) * ink)
                val mid = Offset(q.cx * d, q.cy * d)
                drawLine(plus, Offset(mid.x - 5f * d, mid.y), Offset(mid.x + 5f * d, mid.y), d)
                drawLine(plus, Offset(mid.x, mid.y - 5f * d), Offset(mid.x, mid.y + 5f * d), d)
            }
        }
        // A door is drawn above, and it is a key here: a screen reader finds it by its name and
        // what it holds, and a finger presses the same box (seen missing on the S25, 2026-12-05).
        for (door in SettingsDoor.entries) {
            val q = plan.tile(door)
            val interaction = remember(door) { MutableInteractionSource() }
            Box(
                Modifier.offset(q.x.dp, q.y.dp).size(q.w.dp, q.h.dp)
                    .semantics { contentDescription = door.title + ", " + door.holds }
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                        state.enter(door, clock.now())
                        clock.nudge()
                        onOpen(door)
                    },
            )
        }
    }
}

/**
 * The way back from an open door: its icon in a half-moon on the left edge, a glow in the
 * beam's colour, an arrow under it. It is as big as what a finger can hit (the page's back
 * box) and draws past that; its rim's bloom it ends itself, on the glass's border. [edge] is how far left of the page
 * the glass's own border lies: the moon's flat side stands on that border, as the mock drew it.
 */
@Composable
internal fun DoorMoon(
    state: DoorGlassState, clock: BarClock, page: DoorPagePlan, cream: Color, beam: Color, reduced: Boolean,
    modifier: Modifier = Modifier, edge: Float = 0f, onBack: () -> Unit = {},
) {
    val door = state.open ?: return
    val density = LocalDensity.current
    val d = density.density
    val brush = remember { DoorIconBrush() }
    val half = remember { Path() }
    val moonTouch = remember { MutableInteractionSource() }
    val mx = (page.moonX - page.back.x) * d
    val my = (page.moonY - page.back.y) * d
    val r = page.moonR * d
    val reach = r * GlassOfDoors.MOON_GLOW_REACH
    // The mock's glow starts half a radius out and is gone at 2.3; its strongest moment is drawn, and the pulse dims it.
    val glow = remember(beam, mx, my, r) {
        Brush.radialGradient(
            0f to beam.copy(alpha = 0.5f), 0.5f / GlassOfDoors.MOON_GLOW_REACH to beam.copy(alpha = 0.5f),
            (0.5f + 0.45f * 1.8f) / GlassOfDoors.MOON_GLOW_REACH to beam.copy(alpha = 0.14f), 1f to beam.copy(alpha = 0f),
            center = Offset(mx, my), radius = reach,
        )
    }
    val pens = remember(d) {
        val blur = 11.5f * d
        Triple(
            Stroke(1.2f * d), Stroke(1.5f * d),
            Array(GlassMath.GLOW_LAYERS) { Stroke(GlassMath.glowWidth(1.5f * d, blur, it)) },
        )
    }
    Canvas(
        modifier.offset((page.back.x - edge).dp, page.back.y.dp).size((page.back.w + edge).dp, page.back.h.dp)
            .semantics { contentDescription = "Back to all settings" }
            .clickable(interactionSource = moonTouch, indication = null, role = Role.Button) {
                state.leave(clock.now())
                clock.nudge()
                onBack()
            },
    ) {
        val now = clock.read()
        val t = if (reduced) 0f else now
        val fade = GlassOfDoors.arrive(now - state.openedAt, reduced) * GlassOfDoors.dim(state.clear)
        if (!(fade > 0.003f)) return@Canvas
        val pulse = if (reduced) 0.5f else GlassOfDoors.moonPulse(t)
        val back = GlassOfDoors.flash(now - state.backFlashAt, GlassOfDoors.BACK_FLASH_S)
        drawRect(glow, Offset(mx, my - reach), Size(reach, 2f * reach), alpha = fade * (0.72f + 0.28f * pulse))
        for (i in 0 until GlassOfDoors.RINGS) {
            val w = GlassOfDoors.ringPhase(t, i)
            val rr = r * GlassOfDoors.ringRadius(w)
            drawArc(
                beam.copy(alpha = GlassOfDoors.ringAlpha(w) * fade), -90f, 180f, false,
                Offset(mx - rr, my - rr), Size(2f * rr, 2f * rr), style = pens.first,
            )
        }
        for (i in 0 until GlassOfDoors.RAYS) {
            val a = GlassOfDoors.rayAngle(i)
            val l = GlassOfDoors.rayReach(t, i)
            drawLine(
                beam.copy(alpha = 0.5f * fade),
                Offset(mx + cos(a) * r * GlassOfDoors.RAY_FROM, my + sin(a) * r * GlassOfDoors.RAY_FROM),
                Offset(mx + cos(a) * r * l, my + sin(a) * r * l), 1.2f * d,
            )
        }
        half.rewind()
        half.arcTo(Rect(Offset(mx, my), r), -90f, 180f, true)
        half.close()
        drawPath(half, DoorIcons.DARK.copy(alpha = 0.95f * fade))
        drawPath(half, beam.copy(alpha = (0.07f + 0.2f * back) * fade))
        val edge = 0.95f * fade
        // The rim's bloom ends on the glass's border, where the moon's flat side stands: the mock
        // clips the whole room to its pane, and unclipped the bloom lay past the border as a faint box.
        clipRect(left = mx, top = -reach, right = size.width + reach, bottom = size.height + reach) {
            for (g in 0 until GlassMath.GLOW_LAYERS) {
                drawPath(
                    half, beam.copy(alpha = edge * GlassMath.glowAlpha(1.5f * d, 11.5f * d, g) * (0.8f + 0.4f * pulse)),
                    style = pens.third[g],
                )
            }
        }
        drawPath(half, beam.copy(alpha = edge), style = pens.second)
        val ix = mx + r * GlassOfDoors.MOON_ICON_IN
        brush.draw(
            this, door, Offset(ix, my - GlassOfDoors.MOON_ICON_RISE * d), GlassOfDoors.MOON_ICON * d,
            now, cream, beam, reduced, 1.3f * d, fade,
        )
        val arrow = cream.copy(alpha = cream.alpha * 0.95f * fade)
        val ay = my + GlassOfDoors.MOON_ARROW_DROP * d
        drawLine(arrow, Offset(ix + 10f * d, ay), Offset(ix - 10f * d, ay), 1.7f * d, StrokeCap.Round)
        drawLine(arrow, Offset(ix - 4f * d, ay - 6f * d), Offset(ix - 10f * d, ay), 1.7f * d, StrokeCap.Round)
        drawLine(arrow, Offset(ix - 10f * d, ay), Offset(ix - 4f * d, ay + 6f * d), 1.7f * d, StrokeCap.Round)
    }
}

/** How much of a column's edge fades where more rows wait beyond it. */
private const val MORE_FADE = 30f

/** The page's name is no row a finger can hold: it clears with the rest. */
private const val PAGE_HEAD_ROW = -2

/**
 * Where a page's second column begins, for a page that reads in order: a row of no height, set in the
 * list just ahead of the row that should lead the right-hand column. Upright it shows nothing.
 */
internal val PageFold: @Composable () -> Unit = {}

/**
 * An open door's page: its name and what it holds, its rows in the page's columns, and the
 * half-moon back. It stands as tall as the pane it is given (the mock measures the moon from
 * the pane's own foot), or as tall as the twelve where nothing bounds it. Sideways the rows are
 * dealt over two columns: at the page's [PageFold] where it names one, else half and half.
 */
@Composable
internal fun DoorPage(
    state: DoorGlassState, clock: BarClock, wide: Boolean, p: Palette, cream: Color, beam: Color, reduced: Boolean,
    rows: List<@Composable () -> Unit>, modifier: Modifier = Modifier,
) {
    val door = state.open ?: return
    // No clip of its own: the columns clip their scroll, and the moon's glow runs out to the
    // glass's border, where the glass's own shape ends it. A box clipped here cut the glow on
    // a hard line a little inside the border (seen on Ben's phone, 2026-12-05).
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthDp = maxWidth.value
        val full = remember(wide, widthDp) { Doors.grid(wide, widthDp).height }
        val heightDp = if (constraints.hasBoundedHeight) maxHeight.value else full
        val page = remember(wide, widthDp, heightDp) { Doors.page(wide, widthDp, heightDp) }
        // Read where it is drawn: a frame moves the layers' alpha and composes nothing again.
        fun lit(row: Int): Modifier = Modifier.graphicsLayer {
            alpha = GlassOfDoors.rowAlpha(
                GlassOfDoors.arrive(clock.read() - state.openedAt, reduced), state.clear, row == state.heldRow,
            )
        }
        val holds = remember(state, clock, rows.size) {
            List(rows.size) { row -> { on: Boolean -> state.hold(row, on); clock.nudge() } }
        }
        val dress = remember(reduced) { GlassDress(reduced) }
        Box(Modifier.fillMaxWidth().height(heightDp.dp)) {
            // A door's own scroll: the next door starts at its top.
            key(door) {
                // The door's name alone, as the mock writes it: what the door holds is said on its tile.
                Box(Modifier.matchParentSize().then(lit(PAGE_HEAD_ROW))) {
                    RoomWord(
                        door.title, page.columns.first().x, Doors.pageTitleBaseline(wide), GlassType.TITLE,
                        roomCream(0.95f), quiet = false,
                    )
                }
                val fold = rows.indexOf(PageFold)
                val cut = if (page.columns.size > 1) (if (fold >= 0) fold else (rows.size + 1) / 2) else rows.size
                page.columns.forEachIndexed { i, box ->
                    val scroll = rememberScrollState()
                    Column(
                        Modifier.offset(box.x.dp, box.y.dp).size(box.w.dp, box.h.dp)
                            // Where a column holds more than it shows, its rows fade out at that edge
                            // instead of ending on a cut: the fade says there is more to draw up.
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithCache {
                                val reach = MORE_FADE * density
                                val foot = Brush.verticalGradient(
                                    0f to Color.Black, 1f to Color.Transparent, startY = size.height - reach, endY = size.height,
                                )
                                val head = Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = reach)
                                // Upright the rows pass beside the moon: they fade only round it, and
                                // everything to its right stays to be read and pressed.
                                val moonAt = Offset((page.moonX - box.x) * density, (page.moonY - box.y) * density)
                                val moonReach = page.moonClears * density
                                val moon = if (moonReach > 0f) {
                                    Brush.radialGradient(
                                        0f to Color.Black, page.moonHides / page.moonClears to Color.Black, 1f to Color.Transparent,
                                        center = moonAt, radius = moonReach,
                                    )
                                } else {
                                    null
                                }
                                onDrawWithContent {
                                    drawContent()
                                    if (moon != null) {
                                        drawRect(
                                            moon, Offset(0f, moonAt.y - moonReach), Size(moonAt.x + moonReach, 2f * moonReach),
                                            blendMode = BlendMode.DstOut,
                                        )
                                    }
                                    if (scroll.canScrollForward) {
                                        drawRect(foot, Offset(0f, size.height - reach), Size(size.width, reach), blendMode = BlendMode.DstIn)
                                    }
                                    if (scroll.canScrollBackward) {
                                        drawRect(head, Offset.Zero, Size(size.width, reach), blendMode = BlendMode.DstIn)
                                    }
                                }
                            }
                            .verticalScroll(scroll, overscrollEffect = null),
                    ) {
                        val from = if (i == 0) 0 else cut
                        val until = if (i == 0) cut else rows.size
                        for (k in from until until) {
                            // A slider in this row tells the glass which row the finger is on. Each row
                            // rules itself off (GlassRows.kt), as the mock rules its rows off one by one.
                            Column(Modifier.fillMaxWidth().then(lit(k))) {
                                CompositionLocalProvider(LocalSliderHold provides holds[k], LocalGlassDress provides dress) {
                                    rows[k]()
                                }
                            }
                        }
                        // Under the last row, so it can be drawn up clear of the moon.
                        if (page.footRest > 0f) Spacer(Modifier.height(page.footRest.dp))
                    }
                    // Upright the rows can end at the pane's foot exactly between two groups, where a
                    // fade has nothing to fade. The strip under them says it with an arrow.
                    if (!wide && scroll.canScrollForward) {
                        MoreBelow(p, Modifier.offset(box.x.dp, (box.bottom - 4f).dp).size(box.w.dp, 14.dp).then(lit(PAGE_HEAD_ROW)))
                    }
                }
            }
            DoorMoon(state, clock, page, cream, beam, reduced)
        }
    }
}

/** Under a column that holds more than it shows: a small arrow down, and no word (Ben, 2026-12-05: "arrow only"). */
@Composable
private fun MoreBelow(p: Palette, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(8.dp, 5.dp)) {
            val w = 1.2f * density
            drawLine(p.muted, Offset(0f, 0f), Offset(size.width / 2f, size.height), w, StrokeCap.Round)
            drawLine(p.muted, Offset(size.width / 2f, size.height), Offset(size.width, 0f), w, StrokeCap.Round)
        }
    }
}

/** A key the app cannot press yet: dashed, and saying so, so nobody takes it for a promise kept. */
@Composable
internal fun UnwiredKey(label: String, p: Palette, modifier: Modifier = Modifier) {
    val d = LocalDensity.current.density
    val dash = remember(d) { Stroke(1.1f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * d, 4f * d))) }
    // The mock's key that is not there yet: the same box as a key, its rim dashed, and the words at its far end.
    Row(
        modifier.glassRow().padding(vertical = 5.dp).height(40.dp)
            .drawBehind {
                drawRect(p.ink.copy(alpha = 0.03f))
                drawRect(p.lineStrong, Offset(0.55f * d, 0.55f * d), Size(size.width - 1.1f * d, size.height - 1.1f * d), style = dash)
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mono(label, p.ink, glassSp(GlassType.NAME), Modifier.weight(1f))
        Mono("not wired yet", p.muted, glassSp(GlassType.WORD))
    }
}
