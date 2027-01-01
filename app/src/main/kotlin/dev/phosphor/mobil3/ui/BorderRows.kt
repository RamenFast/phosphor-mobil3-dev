package dev.phosphor.mobil3.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// A border's row in SETTINGS (Ben, 2027-01-01: "Probably able to set color as well? Little color
// box?"). On, auto or off, and at the end of that lane a box in the border's own colour. A tap on
// the box opens the picker under it. While a finger picks, the glass clears and the border is up.

internal fun rgbColor(rgb: Int): Color = Color(0xFF000000.toInt() or rgb)

@Composable
internal fun BorderChoice(
    label: String,
    mode: Int,
    rgb: Int,
    plain: Int,
    p: Palette,
    onMode: (Int) -> Unit,
    /** The colour under the finger, and whether the finger has let it go. */
    onColor: (Int, Boolean) -> Unit,
    onPicking: (Boolean) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val touch = remember { MutableInteractionSource() }
    Column(Modifier.glassRow().padding(top = 4.dp)) {
        Mono(label, p.ink, glassSp(GlassType.NAME))
        // The box stands in the values' own lane, at its right end and as tall as they are, so the row
        // is as tall as any other choice (Ben, 2027-01-01: "the color box could be in the same lane").
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChipRows(Modifier.weight(1f)) {
                listOf("on", "auto", "off").forEachIndexed { i, word ->
                    GlassChip(word, selected = i == mode, p = p) { onMode(i) }
                }
            }
            Box(
                Modifier
                    .size(BOX_W, BOX_H)
                    .clickable(interactionSource = touch, indication = null, role = Role.Button) { open = !open }
                    .semantics { contentDescription = "$label, its color" }
                    .drawBehind {
                        val side = BOX.toPx()
                        val at = Offset(size.width - side, (size.height - side) / 2f)
                        drawRect(rgbColor(rgb), at, Size(side, side))
                        drawRect(
                            if (open) p.accent else p.lineStrong, at + Offset(0.6f * density, 0.6f * density),
                            Size(side - 1.2f * density, side - 1.2f * density), style = Stroke(1.2f * density),
                        )
                    },
            )
        }
        if (open) BorderPicker(label, rgb, onColor, onPicking)
        if (open && rgb != plain) GlassKey("back to gray", p) { onColor(plain, true) }
    }
}

@Composable
private fun BorderPicker(label: String, rgb: Int, onColor: (Int, Boolean) -> Unit, onPicking: (Boolean) -> Unit) {
    val pick = remember { HsvPick() }
    // A hue moved across a grey changes no colour, so the finger's moves are counted too.
    var picks by remember { mutableIntStateOf(0) }
    val shown = remember(rgb, picks) {
        val c = rgbColor(rgb)
        pick.hold(0, c.red, c.green, c.blue)
        floatArrayOf(pick.hue, pick.sat, pick.value)
    }
    val say by rememberUpdatedState(onColor)
    val picking by rememberUpdatedState(onPicking)
    val hold by rememberUpdatedState(LocalSliderHold.current)
    fun wear(done: Boolean) {
        say(Color(pick.red(), pick.green(), pick.blue()).toArgb() and 0xFFFFFF, done)
        picks++
    }
    DisposableEffect(Unit) { onDispose { picking(false) } }
    fun Modifier.finger(onAt: (Float, Float) -> Unit): Modifier = pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            hold(true)
            picking(true)
            try {
                onAt(down.position.x / size.width, down.position.y / size.height)
                wear(false)
                drag(down.id) {
                    it.consume()
                    onAt(it.position.x / size.width, it.position.y / size.height)
                    wear(false)
                }
            } finally {
                wear(true)
                picking(false)
                hold(false)
            }
        }
    }
    Box(
        Modifier.padding(top = 8.dp).fillMaxWidth().height(104.dp)
            .semantics { contentDescription = "$label, saturation and brightness" }
            .finger { x, y -> pick.setSatValue(x, 1f - y) }
            .drawBehind { drawSvSquare(Rect(Offset.Zero, size), shown[0], shown[1], shown[2], 1f) },
    )
    Box(
        Modifier.fillMaxWidth().height(44.dp)
            .semantics { contentDescription = "$label, hue" }
            .finger { x, _ -> pick.setHue(x * HsvPick.HUE_MAX) }
            .drawBehind {
                val inset = 12.dp.toPx()
                drawHueRule(Rect(0f, inset, size.width, size.height - inset), shown[0], 1f)
            },
    )
}

private val BOX = 30.dp
private val BOX_W = 44.dp
private val BOX_H = 38.dp
