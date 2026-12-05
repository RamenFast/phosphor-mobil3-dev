package dev.phosphor.mobil3.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView

// ── FACE & LIGHT: the room behind the TV key. What the beam draws, and what it wears.
//    Five small tubes show the faces on a stand-in signal that breathes with the sound;
//    they are pictures of the faces, not five live scopes. The die arms a roll on every new
//    track; BAN strikes faces the die must skip. The light half is LightSheet.kt. ──
@Composable
internal fun FaceLightRoom(
    state: ScopeUiState,
    frame: RoomFrame,
    beam: Color,
    wide: Boolean,
    width: Float,
    onPick: (Int) -> Unit,
    onPickPreset: (Int) -> Unit,
    onLightDie: () -> Unit,
    onCustomChange: (List<Color>, Int) -> Unit,
    onCycleChange: (Float, Boolean) -> Unit,
    onCycleOn: (Boolean) -> Unit,
    epilepsyAcknowledged: () -> Boolean,
    ackEpilepsy: () -> Unit,
) {
    val view = LocalView.current
    val plan = remember(width, wide) { FaceLightLayout.plan(width, wide) }
    val presets = remember { BeamColors.map { it.color } }
    var banEditing by remember { mutableStateOf(false) }
    val banned = state.randomBanModes

    RoomWord(
        "FACE & LIGHT", FaceLightLayout.PAD, FaceLightLayout.HEAD_BASELINE, 10f, roomCream(0.9f),
        quiet = false,
    )
    RoomWord(
        "${state.modeTag} · ${lightName(state)}", width - FaceLightLayout.PAD, FaceLightLayout.HEAD_BASELINE,
        9.5f, beam, anchor = 1f, quiet = false,
    )
    plan.labels.firstOrNull { it.text == "FACE" }?.let {
        RoomWord(it.text, it.x, it.baseline, 8.5f, roomCream(0.5f), quiet = false)
    }

    ScopeModes.forEachIndexed { i, face ->
        key(face.engine) {
            val cell = plan.cell(RoomKey.Face, i)
            val scratch = remember { RoomScratch() }
            val onGlass = state.modeIndex == face.engine
            val struck = face.engine in banned
            RoomCellNode(
                cell, frame,
                face.label + (if (onGlass) ", on the glass" else "") + (if (struck) ", banned" else ""),
                onClick = {
                    if (!banEditing) {
                        Haptics.medium(view)
                        onPick(face.engine)
                    } else {
                        // At least two faces stay in play: the tap that would starve the die is refused.
                        val now = state.randomBanModes
                        state.randomBanModes = when {
                            face.engine in now -> now - face.engine
                            ScopeModes.size - now.size > 2 -> now + face.engine
                            else -> now
                        }
                    }
                },
            ) { box, s, flash ->
                drawFaceTube(
                    box, i, s, state.modeIndex == face.engine, face.engine in state.randomBanModes,
                    banEditing, wide, flash, scratch,
                )
            }
            FaceWord(face.tag, cell, wide, if (onGlass) beam else roomCream(if (struck) 0.34f else 0.66f))
        }
    }

    // The die is a toggle: armed, it rolls now and on every new track; tapped again, the
    // face on the glass stays and the die rests.
    val die = plan.cell(RoomKey.FaceDie)
    val armed = state.randomModeArmed
    RoomCellNode(
        die, frame, if (armed) "Random face, armed" else "Random face",
        onClick = {
            Haptics.medium(view)
            if (state.randomModeArmed) onPick(state.modeIndex) else state.requestRandomMode()
        },
    ) { box, s, flash -> drawDieCell(box, false, state.randomModeArmed, wide, s, presets, flash) }
    FaceWord("random", die, wide, if (armed) beam else roomCream(0.66f))

    val ban = plan.cell(RoomKey.Ban)
    val banLit = banEditing || banned.isNotEmpty()
    val count = if (banned.isEmpty()) "none" else banned.size.toString()
    RoomCellNode(
        ban, frame, "Ban faces, $count banned" + if (banEditing) ", choosing" else "",
        onClick = { banEditing = !banEditing },
    ) { box, s, flash ->
        drawRoomKey(box, banEditing || state.randomBanModes.isNotEmpty(), s, flash, chip = true)
    }
    RoomWord(
        (if (wide) "BAN · " else "BAN FACES · ") + count, ban.box.x + 8f, ban.box.cy + 3f, 9f,
        if (banLit) beam else roomCream(0.72f),
    )

    LightCells(
        state, plan, frame, beam,
        onPickPreset = onPickPreset,
        onLightDie = onLightDie,
        onCustomChange = onCustomChange,
        onCycleChange = onCycleChange,
        onCycleOn = onCycleOn,
        epilepsyAcknowledged = epilepsyAcknowledged,
        ackEpilepsy = ackEpilepsy,
    )
}

/** A face's short name: beside its tube sideways, under it upright. */
@Composable
private fun FaceWord(text: String, cell: RoomCell, wide: Boolean, color: Color) {
    if (wide) RoomWord(text, cell.box.x + 5f, cell.box.cy + 3f, 8f, color)
    else RoomWord(text, cell.box.x + 1f, cell.box.bottom + 11f, 9f, color)
}

/** What the beam wears, in the room's head. */
private fun lightName(state: ScopeUiState): String = when {
    state.customCount == 0 -> BeamColors.getOrNull(state.beamIndex)?.label ?: "?"
    state.customCount == 1 -> "custom"
    !state.cycleOn -> "cycle of ${state.customCount} · off"
    else -> "cycle of ${state.customCount} · " + if (state.cyclePerTrack) "track" else "timer"
}
