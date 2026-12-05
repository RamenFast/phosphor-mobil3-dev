package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

// The rows of an open door, in the glass's own dress (design mock 5, settings-glass.js
// 161-208). Ben, 2026-12-01, on what the interface lacked: "visual distinction between
// settings at a glance and what they do". So each kind of row has its own shape: a fader is
// a ticked rule with a tall knob that carries the beam, a switch says its state as a word and
// as a block that crosses its box, a choice shows every value with the chosen one lit, and a
// key is a box as wide as its column.

/** On the settings glass. Anywhere else there is none, and a rule keeps the other sheets' plain dress. */
internal class GlassDress(val reduced: Boolean)

internal val LocalGlassDress = staticCompositionLocalOf<GlassDress?> { null }

/**
 * The glass's words are sized in dp, as a room's are, so a page keeps the proportions it was
 * drawn in whatever size the phone sets its letters (settings-glass.js 163-197). A note keeps
 * the phone's size: it is there to be read at length.
 */
internal object GlassType {
    const val TITLE = 14f
    const val NAME = 11.5f
    const val VALUE = 12.5f
    const val CHIP = 10.5f
    const val WORD = 10f
}

@Composable
internal fun glassSp(dp: Float): TextUnit = with(LocalDensity.current) { dp.dp.toSp() }

/** How tall the mock draws each kind of row, and the air under it, in dp. */
internal object GlassRow {
    const val SWITCH = 50f
    const val NOTE = 40f
    const val GAP = 8f
    const val GAP_WIDE = 6f
    /** The hairline that rules a row off stands this far under it. */
    const val RULE_DROP = 2.5f
    const val RULE_INK = 0.08f

    fun gap(wide: Boolean): Float = if (wide) GAP_WIDE else GAP
}

/**
 * One row of a page. The mock rules its rows off one by one: a hairline under each, then air
 * before the next. Sideways the air is a little less.
 */
@Composable
internal fun Modifier.glassRow(): Modifier {
    val gap = GlassRow.gap(LocalChromeLandscape.current)
    return this
        .fillMaxWidth()
        .drawBehind {
            drawRect(
                roomCream(GlassRow.RULE_INK),
                Offset(0f, size.height - (gap - GlassRow.RULE_DROP) * density), Size(size.width, density),
            )
        }
        .padding(bottom = gap.dp)
}

/** Words that explain the rows above them. */
@Composable
internal fun GlassNote(text: String, p: Palette) {
    Box(Modifier.glassRow().heightIn(min = GlassRow.NOTE.dp).padding(vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
        Prose(text, p.muted)
    }
}

/** The fader's lengths, in dp, and where its ticks stand. Nothing here draws. */
internal object GlassFader {
    const val KNOB_W = 18f
    const val KNOB_H = 30f
    /** The knob is wider than the plain rule's thumb: the lane stands in by the difference, so the knob never leaves its column. */
    const val LANE_INSET = (KNOB_W - SliderGeometry.THUMB_DP) / 2f
    const val TICKS = 10
    const val TICK_DROP = 9f
    const val TICK = 3f
    const val LONG_TICK = 6f

    /** The die at a fader's end, and the seat it takes from the lane: 9 clear of the knob, then the die. */
    const val DIE = 30f
    const val DIE_SEAT = 39f

    const val SWITCH_W = 52f
    const val SWITCH_H = 24f
    const val SWITCH_BLOCK = 16f
    const val SWITCH_PAD = 4f

    /** Tick [i] of the rule between [start] and [end]. */
    fun tickX(i: Int, start: Float, end: Float): Float = start + (end - start) * i / TICKS

    /** The ends and the middle are marked longer. */
    fun tickLength(i: Int): Float = if (i % 5 == 0) LONG_TICK else TICK

    /** The left side of a switch's block, [on] of the way across (0 off, 1 on). */
    fun blockX(on: Float): Float = SWITCH_PAD + (SWITCH_W - 2f * SWITCH_PAD - SWITCH_BLOCK) * GlassMath.clamp(on)
}

/**
 * The glass's fader, drawn on SliderGeometry's own track so the knob stands where the finger
 * reads. With [hi] it is a kept range: a band between two bars, in the beam's colour once [armed].
 * With [band] the fader's die is armed, and the range it rolls in is marked on the track under the knob.
 */
internal fun Modifier.glassFaderTrack(
    p: Palette, lo: Float, hi: Float?, armed: Boolean, held: Boolean,
    band: ClosedFloatingPointRange<Float>? = null,
): Modifier = drawWithCache {
    val d = density
    val rim = Stroke(1.3f * d)
    onDrawBehind {
        val geometry = SliderGeometry(size.width, d)
        val midY = size.height / 2f
        val x0 = geometry.start
        val x1 = geometry.end
        val beam = sliderAccent(p)
        drawRect(p.line, Offset(x0, midY - d / 2f), Size(x1 - x0, d))
        for (i in 0..GlassFader.TICKS) {
            drawRect(
                p.line, Offset(GlassFader.tickX(i, x0, x1) - d / 2f, midY + GlassFader.TICK_DROP * d),
                Size(d, GlassFader.tickLength(i) * d),
            )
        }
        if (hi == null) {
            if (band != null) {
                val a0 = geometry.xAt(band.start)
                val a1 = geometry.xAt(band.endInclusive)
                drawRect(beam.copy(alpha = 0.2f), Offset(a0, midY - 5f * d), Size(a1 - a0, 10f * d))
                drawRect(beam.copy(alpha = 0.9f), Offset(a0 - d, midY - 8f * d), Size(2f * d, 16f * d))
                drawRect(beam.copy(alpha = 0.9f), Offset(a1 - d, midY - 8f * d), Size(2f * d, 16f * d))
            }
            val kx = geometry.xAt(lo)
            drawRect(beam.copy(alpha = 0.95f), Offset(x0, midY - d), Size(kx - x0, 2f * d))
            val w = GlassFader.KNOB_W * d
            val h = GlassFader.KNOB_H * d
            drawRect(DoorIcons.DARK.copy(alpha = 0.94f), Offset(kx - w / 2f, midY - h / 2f), Size(w, h))
            drawRect(
                if (held) p.ink.copy(alpha = 1f) else p.ink2,
                Offset(kx - w / 2f + 0.5f * d, midY - h / 2f + 0.5f * d), Size(w - d, h - d), style = rim,
            )
            // The beam in the knob, and its light on the knob's face: wider while a finger holds it.
            val halo = (if (held) 5f else 3.2f) * d
            drawRect(beam.copy(alpha = if (held) 0.34f else 0.2f), Offset(kx - halo, midY - 11f * d), Size(2f * halo, 22f * d))
            drawRect(beam, Offset(kx - 1.2f * d, midY - 9f * d), Size(2.4f * d, 18f * d))
        } else {
            val a0 = geometry.xAt(lo)
            val a1 = geometry.xAt(hi)
            val ink = if (armed) beam else p.ink2
            drawRect(ink.copy(alpha = ink.alpha * 0.2f), Offset(a0, midY - 5f * d), Size(a1 - a0, 10f * d))
            for (x in floatArrayOf(a0, a1)) {
                drawRect(DoorIcons.DARK.copy(alpha = 0.94f), Offset(x - 3f * d, midY - 10f * d), Size(6f * d, 20f * d))
                drawRect(ink.copy(alpha = ink.alpha * 0.95f), Offset(x - 1.5f * d, midY - 9f * d), Size(3f * d, 18f * d))
            }
        }
    }
}

/**
 * The die at a fader's end: five pips in a box, lit in the beam's colour while armed. A tap arms
 * or disarms it. It is drawn 30 dp and takes a finger over its whole seat and the lane's height.
 */
@Composable
internal fun GlassDie(armed: Boolean, name: String, p: Palette, onTap: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(GlassFader.DIE_SEAT.dp, SliderGeometry.HIT_LANE_DP.dp)
            .toggleable(
                value = armed, interactionSource = touch, indication = null,
                role = Role.Checkbox, onValueChange = { onTap() },
            )
            .semantics { contentDescription = "$name die" },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Canvas(Modifier.size(GlassFader.DIE.dp)) {
            val d = density
            val beam = sliderAccent(p)
            drawRect(if (armed) beam.copy(alpha = 0.14f) else p.ink.copy(alpha = 0.03f))
            drawRect(
                if (armed) beam.copy(alpha = 0.95f) else p.lineStrong,
                Offset(0.6f * d, 0.6f * d), Size(size.width - 1.2f * d, size.height - 1.2f * d), style = Stroke(1.2f * d),
            )
            val pip = if (armed) beam else p.ink.copy(alpha = 0.7f)
            for ((px, py) in DIE_PIPS) {
                drawCircle(pip, 1.9f * d, Offset(center.x + px * 7f * d, center.y + py * 7f * d))
            }
        }
    }
}

private val DIE_PIPS = listOf(-1f to -1f, 1f to -1f, 0f to 0f, -1f to 1f, 1f to 1f)

/**
 * A switch: its name, its state as a word, and a block that crosses its box. The whole row is
 * the key. [word] says more than on or off where there is more to say (HDR on a screen that
 * does not offer it).
 */
@Composable
internal fun GlassSwitch(
    label: String,
    active: Boolean,
    p: Palette,
    enabled: Boolean = true,
    word: String = if (active) "on" else "off",
    onClick: () -> Unit,
) {
    val reduced = LocalGlassDress.current?.reduced ?: false
    val on by animateFloatAsState(if (active) 1f else 0f, if (reduced) snap() else tween(140), label = "glassSwitch")
    val touch = remember { MutableInteractionSource() }
    Row(
        Modifier
            .glassRow()
            .heightIn(min = GlassRow.SWITCH.dp)
            .toggleable(
                value = active, interactionSource = touch, indication = null, enabled = enabled,
                role = Role.Switch, onValueChange = { onClick() },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mono(label, if (enabled) p.ink else p.muted, glassSp(GlassType.NAME), Modifier.weight(1f))
        Mono(word, if (active && enabled) p.accent else p.muted, glassSp(GlassType.WORD), Modifier.padding(horizontal = 9.dp))
        Canvas(Modifier.size(GlassFader.SWITCH_W.dp, GlassFader.SWITCH_H.dp)) {
            val d = density
            val beam = if (enabled) p.accent else p.muted
            drawRect(beam.copy(alpha = beam.alpha * 0.16f * on))
            drawRect(
                if (active) beam.copy(alpha = beam.alpha * 0.95f) else p.lineStrong,
                Offset(0.6f * d, 0.6f * d), Size(size.width - 1.2f * d, size.height - 1.2f * d), style = Stroke(1.2f * d),
            )
            val x = GlassFader.blockX(on) * d
            val block = GlassFader.SWITCH_BLOCK * d
            val top = (size.height - block) / 2f
            if (on > 0f) drawRect(beam.copy(alpha = beam.alpha * 0.22f * on), Offset(x - 3f * d, top - 3f * d), Size(block + 6f * d, block + 6f * d))
            drawRect(androidx.compose.ui.graphics.lerp(p.muted, beam, on), Offset(x, top), Size(block, block))
        }
    }
}

/** A choice: its name, and under it every value it can take, the chosen one lit. */
@Composable
internal fun GlassChoice(
    label: String,
    options: List<String>,
    selected: Int,
    p: Palette,
    enabled: Boolean = true,
    onPick: (Int) -> Unit,
) {
    Column(Modifier.glassRow().padding(top = 4.dp)) {
        Mono(label, if (enabled) p.ink else p.muted, glassSp(GlassType.NAME))
        ChipRows(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, option ->
                GlassChip(option, selected = i == selected, p = p, enabled = enabled) { onPick(i) }
            }
        }
    }
}

/** One value of a choice, as wide as its word. It is drawn 30 dp tall and takes a finger over 38. */
@Composable
internal fun GlassChip(
    text: String,
    selected: Boolean,
    p: Palette,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(38.dp)
            .selectable(
                selected = selected, interactionSource = touch, indication = null, enabled = enabled,
                role = Role.RadioButton, onClick = onClick,
            )
            .padding(vertical = 4.dp)
            .drawBehind {
                val lit = selected && enabled
                drawRect(if (lit) p.accent.copy(alpha = 0.16f) else p.ink.copy(alpha = 0.03f))
                drawRect(
                    if (lit) p.accent.copy(alpha = 0.95f) else p.line,
                    Offset(0.5f * density, 0.5f * density), Size(size.width - density, size.height - density),
                    style = Stroke(density),
                )
            }
            .padding(horizontal = ChipPacking.WORD_PAD.dp),
        contentAlignment = Alignment.Center,
    ) {
        Mono(
            text,
            when {
                !enabled -> p.muted
                selected -> p.accent
                else -> p.ink2
            },
            glassSp(GlassType.CHIP), maxLines = 1,
        )
    }
}

/**
 * One room of the THEME choice, painted in that room's own plane and ink, so the choice
 * shows what it will do. The chosen one wears the beam's colour as a rim and a foot.
 */
@Composable
internal fun RoomChip(
    room: Palette,
    selected: Boolean,
    p: Palette,
    onClick: () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(38.dp)
            .selectable(
                selected = selected, interactionSource = touch, indication = null,
                role = Role.RadioButton, onClick = onClick,
            )
            .padding(vertical = 4.dp)
            .drawBehind {
                val d = density
                drawRect(room.plane)
                if (selected) {
                    drawRect(p.accent, Offset(0.75f * d, 0.75f * d), Size(size.width - 1.5f * d, size.height - 1.5f * d), style = Stroke(1.5f * d))
                    drawRect(p.accent, Offset(0f, size.height - 3f * d), Size(size.width, 3f * d))
                } else {
                    drawRect(p.line, Offset(0.5f * d, 0.5f * d), Size(size.width - d, size.height - d), style = Stroke(d))
                }
            }
            .padding(horizontal = ChipPacking.WORD_PAD.dp),
        contentAlignment = Alignment.Center,
    ) {
        Mono(room.label, room.ink, glassSp(GlassType.CHIP), maxLines = 1)
    }
}

/** A key as wide as its column: something to do, or with [leads] a way to another room. */
@Composable
internal fun GlassKey(
    label: String,
    p: Palette,
    modifier: Modifier = Modifier,
    glyph: SettingsGlyph? = null,
    leads: Boolean = false,
    onClick: () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    Row(
        modifier
            .glassRow()
            .padding(vertical = 5.dp)
            .height(40.dp)
            .drawBehind {
                drawRect(p.ink.copy(alpha = if (pressed) 0.15f else 0.03f))
                drawRect(
                    if (pressed) p.ink else p.lineStrong,
                    Offset(0.55f * density, 0.55f * density), Size(size.width - 1.1f * density, size.height - 1.1f * density),
                    style = Stroke(1.1f * density),
                )
            }
            .clickable(interactionSource = touch, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        glyph?.let {
            SettingsGlyphIcon(it, p, 17.dp)
            Spacer(Modifier.width(Dim.gap))
        }
        Mono(label, p.ink, glassSp(GlassType.NAME), Modifier.weight(1f))
        if (leads) Mono("›", p.ink2, Type.dataXl)
    }
}
