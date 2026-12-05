package dev.phosphor.mobil3.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.max

internal fun applyGuardedCycle(
    state: ScopeUiState,
    seconds: Float,
    perTrack: Boolean,
    acknowledged: Boolean,
    publish: (Float, Boolean) -> Unit,
    warn: (Float) -> Unit,
) {
    val guarded = !perTrack && seconds < 1f && !acknowledged
    state.cycleSeconds = if (guarded) 1f else seconds
    state.cyclePerTrack = perTrack
    publish(state.cycleSeconds, perTrack)
    if (guarded) warn(seconds)
}

// ── The light half of the FACE & LIGHT room: the nine presets and their die, colours of
//    one's own with their picker, the cycle's clock, and the photosensitivity question.
//    Every key sits where FaceLightLayout plans it; the face half is FaceLightRoom.kt. ──
@Composable
internal fun LightCells(
    state: ScopeUiState,
    plan: FaceLightPlan,
    frame: RoomFrame,
    beam: Color,
    onPickPreset: (Int) -> Unit,
    onLightDie: () -> Unit,
    onCustomChange: (List<Color>, Int) -> Unit,
    onCycleChange: (Float, Boolean) -> Unit,
    onCycleOn: (Boolean) -> Unit,
    epilepsyAcknowledged: () -> Boolean,
    ackEpilepsy: () -> Unit,
) {
    var guardCard by remember { mutableStateOf(false) }
    var pendingSeconds by remember { mutableFloatStateOf(1.0f) }
    // The slot in hand: the one the picker shows and changes.
    var editSlot by remember { mutableIntStateOf(0) }
    fun requestCycle(seconds: Float, perTrack: Boolean) = applyGuardedCycle(
        state, seconds, perTrack, epilepsyAcknowledged(), onCycleChange,
    ) { pending ->
        pendingSeconds = pending
        guardCard = true
    }
    val customChange by rememberUpdatedState(onCustomChange)
    val custom = state.customCount > 0
    // The clock has work when there are two colours to walk between or a die is armed, and
    // it does that work while its switch is on.
    val alive = CycleClock.alive(state.customCount, state.lightRandomArmed, state.randomModeArmed)
    val cycles = alive && state.cycleOn
    val presets = remember { BeamColors.map { it.color } }
    val d = LocalDensity.current.density

    // ── The presets. A preset picked by hand takes the beam back from one's own colours.
    //    Slots 2 and 3 keep their colours while they wait. ──
    for (i in BeamColors.indices) key(i) {
        val sw = BeamColors[i]
        val scratch = remember { RoomScratch() }
        val worn = !custom && i == state.beamIndex
        RoomCellNode(
            plan.cell(RoomKey.Light, i), frame, if (worn) "${sw.label}, on the beam" else sw.label,
            onClick = {
                state.customCount = 0
                onCustomChange(state.customColors, 0)
                onPickPreset(i)
            },
        ) { box, s, flash ->
            drawSwatch(box, i, sw.color, state.customCount == 0 && i == state.beamIndex, s, flash, scratch)
        }
    }
    RoomCellNode(
        plan.cell(RoomKey.LightDie), frame,
        if (state.lightRandomArmed) "Random color, armed" else "Random color",
        onClick = onLightDie,
    ) { box, s, flash ->
        drawDieCell(box, true, state.lightRandomArmed, plan.wide, s, presets, flash)
    }
    for (label in plan.labels) {
        val mine = label.text != "FACE" && (!guardCard || label.text == "COLOR")
        if (mine) {
            val lit = (label.text == "CUSTOM" && custom) || (label.text == "CYCLE" && cycles)
            RoomWord(
                label.text, label.x, label.baseline, 8.5f,
                if (label.end) roomCream(0.45f) else if (lit) beam.copy(alpha = 0.95f) else roomCream(0.5f),
                anchor = if (label.end) 1f else 0f, quiet = false,
            )
        }
    }

    val sv = plan.cell(RoomKey.Sv)
    val leg = plan.cell(RoomKey.Leg)
    if (guardCard) {
        // The question stands where the picker and the cycle were; the faces and the presets
        // stay. Serious but warm, in the reading face, and deliberately without a haptic.
        val top = plan.cell(RoomKey.Slot, 0).box.y
        Column(
            Modifier
                .offset(sv.box.x.dp, top.dp)
                .size(sv.box.w.dp, (leg.box.bottom - top).dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Prose(
                "Below one second, the whole screen changes color rapidly. For some " +
                    "people with photosensitive epilepsy this can trigger seizures. " +
                    "Only continue if that's safe for you and anyone watching.",
                roomCream(0.92f), modifier = Modifier.padding(bottom = 4.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GuardKey("KEEP 1 s", frame, beam, active = true) {
                    guardCard = false
                    state.cycleSeconds = 1.0f
                    onCycleChange(1.0f, state.cyclePerTrack)
                }
                GuardKey("I understand — allow faster", frame, beam, active = false) {
                    ackEpilepsy()
                    guardCard = false
                    state.cycleSeconds = pendingSeconds
                    onCycleChange(pendingSeconds, state.cyclePerTrack)
                }
            }
        }
        return
    }

    // ── CUSTOM: a slot or a count is the way in. A slot beyond the count joins it when
    //    touched; a smaller count lets the far slots wait with their colours. ──
    for (i in 0..2) key(i) {
        val inHand = custom && editSlot == i
        RoomCellNode(
            plan.cell(RoomKey.Slot, i), frame, if (inHand) "Own color ${i + 1}, in hand" else "Own color ${i + 1}",
            onClick = {
                editSlot = i
                val count = max(state.customCount, i + 1)
                state.customCount = count
                onCustomChange(state.customColors, count)
            },
        ) { box, _, flash ->
            drawColourSlot(
                box, state.customColors[i], used = i < state.customCount,
                selected = state.customCount > 0 && editSlot == i, flash = flash,
            )
        }
    }
    for (n in 1..3) key(n) {
        val cell = plan.cell(RoomKey.Count, n)
        val chosen = state.customCount == n
        val word = if (n == 1) "1 color" else "$n colors"
        RoomCellNode(
            cell, frame, if (chosen) "$word, chosen" else word,
            onClick = {
                if (editSlot >= n) editSlot = n - 1
                state.customCount = n
                onCustomChange(state.customColors, n)
            },
        ) { box, s, flash -> drawRoomKey(box, state.customCount == n, s, flash) }
        RoomWord(
            n.toString(), cell.box.cx, cell.box.cy + 3.5f, 9.5f,
            if (chosen) beam else roomCream(0.72f), anchor = 0.5f,
        )
    }

    // ── The picker, for the slot in hand. With a preset on the beam it waits, faint, and
    //    the first touch takes the beam for one's own colours. ──
    val pick = remember { HsvPick() }
    // A hue moved across a grey changes no colour, so the finger's moves are counted too.
    var picks by remember { mutableIntStateOf(0) }
    val colour = state.customColors[editSlot]
    val shown = remember(editSlot, colour, picks) {
        pick.hold(editSlot, colour.red, colour.green, colour.blue)
        floatArrayOf(pick.hue, pick.sat, pick.value)
    }
    fun wear() {
        val count = max(state.customCount, editSlot + 1)
        state.customColors = state.customColors.toMutableList().also {
            it[editSlot] = Color(pick.red(), pick.green(), pick.blue())
        }
        state.customCount = count
        customChange(state.customColors, count)
        picks++
    }
    val fade = if (custom) 1f else 0.6f
    val svBox = remember(sv, d) { sv.drawnIn(sv.touch, d) }
    Box(
        Modifier
            .offset(sv.touch.x.dp, sv.touch.y.dp)
            .size(sv.touch.w.dp, sv.touch.h.dp)
            .semantics { contentDescription = "Saturation and brightness" }
            .pointerInput(sv) {
                fingerHeld { at ->
                    pick.setSatValue(at.x / size.width, 1f - at.y / size.height)
                    wear()
                }
            }
            .drawBehind { drawSvSquare(svBox, shown[0], shown[1], shown[2], fade) },
    )
    val hue = plan.cell(RoomKey.Hue)
    val hueBox = remember(hue, d) { hue.drawnIn(hue.touch, d) }
    Box(
        Modifier
            .offset(hue.touch.x.dp, hue.touch.y.dp)
            .size(hue.touch.w.dp, hue.touch.h.dp)
            .semantics { contentDescription = "Hue" }
            .pointerInput(hue) {
                fingerHeld { at ->
                    pick.setHue(at.x / size.width * HsvPick.HUE_MAX)
                    wear()
                }
            }
            .drawBehind { drawHueRule(hueBox, shown[0], fade) },
    )

    // ── CYCLE: the clock for two or three colours of one's own and for any armed die.
    //    Its switch turns it on and off. TIMER steps on its own clock, one LEG a step;
    //    TRACK holds and steps when the song changes. A tap on either turns the clock on. ──
    RoomCellNode(
        plan.cell(RoomKey.CycleSwitch), frame, if (cycles) "Cycle, on" else "Cycle, off",
        enabled = alive, dim = !alive,
        onClick = { onCycleOn(!state.cycleOn) },
    ) { box, s, flash ->
        drawRoomKey(box, cycles, s, flash)
        drawPowerSign(box, if (cycles) s.beam.copy(alpha = 0.95f) else roomCream(0.6f))
    }
    val timer = plan.cell(RoomKey.Timer)
    val onTimer = cycles && !state.cyclePerTrack
    RoomCellNode(
        timer, frame, if (onTimer) "Cycle on a timer, chosen" else "Cycle on a timer",
        enabled = alive, dim = !alive,
        onClick = {
            if (!state.cycleOn) onCycleOn(true)
            requestCycle(state.cycleSeconds, false)
        },
    ) { box, s, flash -> drawRoomKey(box, onTimer, s, flash) }
    RoomWord(
        "TIMER", timer.box.cx, timer.box.cy + 3.5f, 9.5f,
        (if (onTimer) beam else roomCream(0.72f)).faded(if (alive) 1f else DIM), anchor = 0.5f,
    )
    val track = plan.cell(RoomKey.Track)
    val onTrack = cycles && state.cyclePerTrack
    RoomCellNode(
        track, frame, if (onTrack) "Cycle by track, chosen" else "Cycle by track",
        enabled = alive, dim = !alive,
        onClick = {
            if (!state.cycleOn) onCycleOn(true)
            requestCycle(state.cycleSeconds, true)
        },
    ) { box, s, flash -> drawRoomKey(box, onTrack, s, flash) }
    RoomWord(
        "TRACK", track.box.cx, track.box.cy + 3.5f, 9.5f,
        (if (onTrack) beam else roomCream(0.72f)).faded(if (alive) 1f else DIM), anchor = 0.5f,
    )
    LegRule("LEG", state.cycleSeconds, 0.1f, 60f, leg, frame, beam, enabled = onTimer) { v ->
        requestCycle(v, state.cyclePerTrack)
    }
}

private fun Color.faded(by: Float): Color = copy(alpha = alpha * by)

/** The power sign: a ring open at the top, and the bar standing in the opening. */
private fun DrawScope.drawPowerSign(box: Rect, ink: Color) {
    val dp = 1.dp.toPx()
    val cx = (box.left + box.right) / 2f
    val cy = (box.top + box.bottom) / 2f + 0.5f * dp
    val r = 4.5f * dp
    val stroke = Stroke(1.3f * dp, cap = StrokeCap.Round)
    drawArc(ink, -50f, 280f, false, Offset(cx - r, cy - r), Size(2f * r, 2f * r), style = stroke)
    drawLine(ink, Offset(cx, cy - 6f * dp), Offset(cx, cy - 0.5f * dp), 1.3f * dp, StrokeCap.Round)
}

/** How long each colour holds on the timer, on a rule that reads evenly from 0.1 s to a minute. */
@Composable
private fun LegRule(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    cell: RoomCell,
    frame: RoomFrame,
    beam: Color,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    val d = LocalDensity.current.density
    val box = remember(cell, d) { cell.drawnIn(cell.touch, d) }
    val change by rememberUpdatedState(onChange)
    val fade = if (enabled) 1f else DIM
    val reads = "%.1f s".format(value)
    Box(
        Modifier
            .offset(cell.touch.x.dp, cell.touch.y.dp)
            .size(cell.touch.w.dp, cell.touch.h.dp)
            .semantics { contentDescription = "$label, $reads" }
            .then(
                if (enabled) Modifier.pointerInput(cell) {
                    fingerHeld { at ->
                        val x = at.x / density + cell.touch.x - cell.box.x
                        change(FaceLightLayout.legAtX(x, cell.box.w).coerceIn(min, max))
                    }
                } else Modifier
            )
            .drawBehind { drawLegRule(box, FaceLightLayout.legToU(value), frame.signal(), fade) },
    )
    RoomWord(label, cell.box.x, cell.box.cy + 3f, 8.5f, roomCream(0.5f * fade))
    RoomWord(reads, cell.box.right, cell.box.cy + 3.5f, 10f, beam.faded(fade), anchor = 1f)
}

/** One of the question's two answers: a room key as wide as its words, a full finger tall. */
@Composable
private fun GuardKey(text: String, frame: RoomFrame, beam: Color, active: Boolean, onClick: () -> Unit) {
    val textSize = with(LocalDensity.current) { 9.5.dp.toSp() }
    val pressAt = remember { FloatArray(1) { BarMotion.NEVER } }
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .heightIn(min = FaceLightLayout.MIN_TOUCH.dp)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                pressAt[0] = frame.now()
                frame.nudge()
                onClick()
            }
            .drawBehind {
                val s = frame.signal()
                val inset = (size.height - GUARD_KEY_H.dp.toPx()) / 2f
                drawRoomKey(
                    Rect(0f, inset, size.width, size.height - inset), active, s,
                    BarMotion.flash(s.t, pressAt[0]),
                )
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Mono(text, if (active) beam else roomCream(0.72f), textSize)
    }
}

private const val GUARD_KEY_H = 30f

/**
 * A finger held on the square or on a rule. It reports where it is from the moment it
 * lands, and takes every move, so the room neither scrolls nor is pulled down under it.
 */
private suspend fun PointerInputScope.fingerHeld(onAt: (Offset) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    onAt(down.position)
    drag(down.id) { change ->
        change.consume()
        onAt(change.position)
    }
}
