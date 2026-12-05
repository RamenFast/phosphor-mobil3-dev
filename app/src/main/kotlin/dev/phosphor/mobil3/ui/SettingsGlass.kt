package dev.phosphor.mobil3.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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

    fun enter(door: SettingsDoor, t: Float) {
        tileFlashAt[door.ordinal] = t
        open = door
        openedAt = t
    }

    /** The half-moon was tapped. */
    fun leave(t: Float) {
        backFlashAt = t
        backAt = t
        held = false
        open = Doors.afterMoon()
    }

    fun touchQuick(slot: Int, t: Float) {
        if (slot in quickFlashAt.indices) quickFlashAt[slot] = t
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
                    val x = at.x / d
                    val y = at.y / d
                    val door = plan.doorAt(x, y)
                    if (door != null) {
                        state.enter(door, clock.now())
                        clock.nudge()
                        onOpen(door)
                    } else {
                        val slot = plan.quick.indexOfFirst { it.contains(x, y) }
                        if (slot >= 0) {
                            state.touchQuick(slot, clock.now())
                            clock.nudge()
                        }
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
    }
}

/**
 * The way back from an open door: its icon in a half-moon on the left edge, a glow in the
 * beam's colour, an arrow under it. It is as big as what a finger can hit (the page's back
 * box) and draws past that; the glass it lies on clips it.
 */
@Composable
internal fun DoorMoon(
    state: DoorGlassState, clock: BarClock, page: DoorPagePlan, cream: Color, beam: Color, reduced: Boolean,
    modifier: Modifier = Modifier, onBack: () -> Unit = {},
) {
    val door = state.open ?: return
    val density = LocalDensity.current
    val d = density.density
    val brush = remember { DoorIconBrush() }
    val half = remember { Path() }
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
        Triple(Stroke(1.2f * d), Stroke(1.5f * d), Stroke(GlassMath.glowWidth(1.5f * d, blur)))
    }
    Canvas(
        modifier.offset(page.back.x.dp, page.back.y.dp).size(page.back.w.dp, page.back.h.dp).pointerInput(Unit) {
            detectTapGestures {
                state.leave(clock.now())
                clock.nudge()
                onBack()
            }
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
        drawPath(
            half, beam.copy(alpha = edge * GlassMath.glowAlpha(1.5f * d, 11.5f * d) * (0.8f + 0.4f * pulse)),
            style = pens.third,
        )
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
