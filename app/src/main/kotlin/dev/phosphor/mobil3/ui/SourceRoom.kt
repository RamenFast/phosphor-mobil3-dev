package dev.phosphor.mobil3.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

// ── SOURCE: the room behind the tower key. The key's own tower, grown, stands on LIVE, its
//    plinth. Three cards wear their marks and run a cord each to the tower's foot; only the
//    one carrying sound is written in the beam. Under them the station's licence: two plates
//    about Android's capture question. Now and then a wave strays from the lamp and a card's
//    corner catches it. What a source needs besides its card stands under the drawing. ──

private enum class SourcePanel { NONE, WHY, CONSENT }

private val SOURCE_NAMES = listOf("MICROPHONE", "EVERYTHING PLAYING", "LOCAL FILES DIRECT")
private val SOURCE_SPOKEN = listOf("Microphone", "Everything playing", "Local files")

/** The stamp on the licence: 54 x 16 dp, its right end 40 dp in from the plate's. */
private const val STAMP_W = 54f
private const val STAMP_H = 16f
private const val STAMP_INSET = 40f
private const val STAMP_TILT = -5f

/** The knife switch: 44 x 22 dp, 6 dp in from the plate's right end. */
private const val SWITCH_W = 44f
private const val SWITCH_H = 22f
private const val SWITCH_INSET = 6f

/** The open arm's knob stands 23.4 dp over the switch's foot, so the switch sits this far under the plate's middle. */
private const val SWITCH_DROP = 2f

/** The arm lands this long after the press; its spark starts then. */
private const val SWITCH_S = 0.16f

@Composable
internal fun SourceRoom(
    state: ScopeUiState,
    frame: RoomFrame,
    p: Palette,
    beam: Color,
    wide: Boolean,
    width: Float,
    reduced: Boolean,
    actions: ScopeActions,
    onDetailHeight: (Float) -> Unit,
) {
    val view = LocalView.current
    val d = LocalDensity.current.density
    val plan = remember(width, wide) { SourceLayout.plan(width, wide) }
    var panel by remember { mutableStateOf(SourcePanel.NONE) }
    // A room is dark glass in every theme, so the plain controls under it take cream inks.
    val rp = remember(p, beam) {
        p.copy(
            ink = roomCream(0.92f), ink2 = roomCream(0.8f), muted = roomCream(0.56f),
            line = roomCream(0.3f), lineStrong = roomCream(0.5f), accent = beam,
        )
    }
    val stone = remember { StoneScratch() }
    val scratch = remember { SourceScratch() }
    val lamp = remember { FloatArray(2) }
    val cordDp = remember { FloatArray(8) }
    val cordPx = remember { FloatArray(8) }

    val capturing = state.live && state.sourceLabel == "capture"
    fun carries(row: Int): Boolean = when (row) {
        0 -> state.sourceLabel == "mic"
        1 -> state.live && state.sourceLabel == "capture"
        else -> state.sourceLabel == "deck"
    }
    // Capture that must ask Android first shows why, then asks.
    val startCapture = {
        if (actions.captureConsentNeeded()) panel = SourcePanel.CONSENT else actions.startCapture()
    }

    RoomWord("SOURCE", SourceLayout.PAD, SourceLayout.HEAD_BASELINE, 10f, roomCream(0.9f), quiet = false)
    RoomWord(
        "src · ${state.sourceLabel}", width - SourceLayout.PAD, SourceLayout.HEAD_BASELINE, 9.5f,
        if (state.sourceLabel != "no source") beam else roomCream(0.6f), anchor = 1f, quiet = false,
    )

    // The tower and the cords, under every key.
    Box(
        Modifier.size(width.dp, plan.height.dp).drawBehind {
            val s = frame.signal()
            val spot = plan.tower
            val ph = frame.wavePhase()
            val door = DoorSignal(
                t = s.t, sig = s.sig, env = s.env, mode = 0, live = s.live, beam = s.beam,
                ph = ph, rxAt = frame.waveLeftAt(), beatAt = frame.beatAt(), lit = s.lit,
                press = 0f, open = 0f,
                turn = 0.6f * (if (reduced) 1f else BarMotion.swing(BarSeat.Tower, s.t)),
                // Up and out, away from the cards.
                waveAim = -0.2f * PI.toFloat(), waveHalf = 0.62f, waveReach = 6.6f,
                lamp = if (reduced) 1f else TowerLamp.glow(s.t),
            )
            val anchors = drawDoorKey(StoneKind.Tower, Offset(spot.cx * d, spot.cy * d), spot.scale, door, stone)
                ?: return@drawBehind
            lamp[0] = anchors.lamp.x
            lamp[1] = anchors.lamp.y
            for (row in 0..2) {
                SourceLayout.cord(plan.cell(SourceKey.Card, row).box, row, anchors.foot.x / d, anchors.foot.y / d, cordDp)
                for (i in 0 until 8) cordPx[i] = cordDp[i] * d
                drawSourceCord(cordPx, carries(row), s, ph, scratch)
            }
        },
    )

    for (row in 0..2) {
        key(row) {
            val cell = plan.cell(SourceKey.Card, row)
            val cardScratch = remember { SourceScratch() }
            val on = carries(row)
            RoomCellNode(
                cell.box, cell.touch, frame, SOURCE_SPOKEN[row] + if (on) ", carrying sound" else "",
                onClick = {
                    Haptics.medium(view)
                    // A card already carrying sound is not asked again: Android's question stays down.
                    when (row) {
                        0 -> if (!on) actions.startMic()
                        1 -> if (!on) startCapture()
                        else -> actions.openFile()
                    }
                },
            ) { box, s, flash ->
                // Sideways the LOCAL FILES card holds its two file keys where its mark stood.
                drawSourceCard(box, row, carries(row), s, flash, cardScratch, mark = !(plan.wide && row == 2))
            }
            RoomWord(
                SOURCE_NAMES[row], cell.box.x + 10f,
                if (cell.box.h > 36f) cell.box.y + 17f else cell.box.cy + 3.5f,
                9.5f, roomCream(if (on) 0.96f else 0.74f),
            )
        }
    }

    // Sideways there is no glass under the rows: the two file keys stand inside the LOCAL
    // FILES card (Ben's snip place-inside, 2026-12-05). Upright they are two plates under the drawing.
    if (plan.wide) for (i in 0..1) key(i) {
        val cell = plan.cell(SourceKey.File, i)
        val fileScratch = remember { SourceScratch() }
        RoomCellNode(
            cell.box, cell.touch, frame, if (i == 0) "Open a file" else "Open a folder",
            onClick = {
                Haptics.medium(view)
                if (i == 0) actions.openFile() else actions.openFolder()
            },
        ) { box, s, flash -> drawFileKey(box, i == 1, carries(2), s, flash, fileScratch) }
    }

    // The master switch is the plinth the tower stands on.
    val live = plan.cell(SourceKey.Live)
    RoomCellNode(
        live.box, live.touch, frame, if (state.live) "Live, on" else "Live, off",
        onClick = {
            Haptics.medium(view)
            if (state.live) actions.stopLive() else startCapture()
        },
    ) { box, s, flash -> drawLivePlinth(box, state.live, s, flash, scratch) }
    RoomWord(
        if (state.live) "LIVE" else "LIVE · off", live.box.x + 32f, live.box.cy + 4f, 10.5f,
        if (state.live) beam else roomCream(0.7f),
    )

    // The licence. Android grants playback capture one time at a time, so the stamp says only
    // what can be read: sharing now, a root helper that asks nothing, or that Android will ask.
    val permit = plan.cell(SourceKey.Permit)
    val stampLit = capturing
    val stampWord = when {
        capturing && state.captureRoot -> "ROOT"
        capturing -> "SHARING"
        state.rootCaptureEnabled -> "ROOT"
        else -> "ASK"
    }
    val stampSpoken = when {
        capturing && state.captureRoot -> "root capture is on"
        capturing -> "sharing now"
        state.rootCaptureEnabled -> "root capture, no question"
        else -> "Android asks each time"
    }
    RoomCellNode(
        permit.box, permit.touch, frame, "Screen recording, $stampSpoken",
        onClick = {
            Haptics.medium(view)
            if (capturing) actions.stopLive() else startCapture()
        },
    ) { box, s, flash ->
        val dp = 1.dp.toPx()
        drawPermitPlate(box, s, flash)
        val right = box.right - STAMP_INSET * dp
        drawStamp(
            Rect(right - STAMP_W * dp, box.center.y - STAMP_H / 2f * dp, right, box.center.y + STAMP_H / 2f * dp),
            capturing, STAMP_TILT, s, scratch,
        )
    }
    RoomWord("SCREEN RECORDING", permit.box.x + 14f, permit.box.cy + 3.5f, 9.5f, roomCream(0.86f))
    Box(
        Modifier
            .offset((permit.box.right - STAMP_INSET - STAMP_W).dp, (permit.box.cy - STAMP_H / 2f).dp)
            .size(STAMP_W.dp, STAMP_H.dp)
            .rotate(STAMP_TILT)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Mono(stampWord, if (stampLit) beam else roomCream(0.6f), with(LocalDensity.current) { 8.5f.dp.toSp() })
    }

    // Its small ? opens the why. It sits in the plate and is pressed on its own.
    val why = plan.cell(SourceKey.Why)
    val ringX = permit.box.right - 19f
    RoomCellNode(
        why.box, why.touch, frame, "Why Android calls this recording",
        onClick = { panel = if (panel == SourcePanel.WHY) SourcePanel.NONE else SourcePanel.WHY },
    ) { box, s, _ ->
        drawWhyRing(Offset(box.left + (ringX - why.box.x) * 1.dp.toPx(), box.center.y), panel == SourcePanel.WHY, s)
    }
    RoomWord(
        "?", ringX, permit.box.cy + 3.5f, 10f,
        if (panel == SourcePanel.WHY) beam else roomCream(0.86f), anchor = 0.5f,
    )

    // RECORD ON STARTUP: a knife switch on the second plate.
    val startup = plan.cell(SourceKey.Startup)
    val armed = state.captureOnStartup
    val closed by animateFloatAsState(
        if (armed) 1f else 0f, if (reduced) snap() else tween((SWITCH_S * 1000f).toInt()), label = "startup switch",
    )
    val sparkAt = remember { FloatArray(1) { BarMotion.NEVER } }
    RoomCellNode(
        startup.box, startup.touch, frame, if (armed) "Record on startup, on" else "Record on startup, off",
        onClick = {
            Haptics.medium(view)
            sparkAt[0] = if (armed) BarMotion.NEVER else frame.now() + SWITCH_S
            actions.setCaptureOnStartup(!armed)
        },
    ) { box, s, flash ->
        val dp = 1.dp.toPx()
        drawPermitPlate(box, s, flash)
        val right = box.right - SWITCH_INSET * dp
        drawKnifeSwitch(
            Rect(
                right - SWITCH_W * dp, box.center.y + (SWITCH_DROP - SWITCH_H / 2f) * dp,
                right, box.center.y + (SWITCH_DROP + SWITCH_H / 2f) * dp,
            ),
            closed, if (state.captureOnStartup) BarMotion.flash(s.t, sparkAt[0]) else 0f, s, scratch,
        )
    }
    RoomWord("RECORD ON STARTUP", startup.box.x + 14f, startup.box.cy + 3.5f, 9.5f, roomCream(0.86f))
    RoomWord(
        if (armed) "ON" else "OFF", startup.box.right - SWITCH_INSET - SWITCH_W - 6f, startup.box.cy + 3.5f, 9f,
        if (armed) beam else roomCream(0.6f), anchor = 1f,
    )

    // Over the keys: a wave that strays toward a card, and the corner that catches it.
    if (!reduced) {
        Box(
            Modifier.size(width.dp, plan.height.dp).drawBehind {
                val s = frame.signal()
                if (!s.live) return@drawBehind
                val dp = 1.dp.toPx()
                for (row in 0..2) {
                    val card = plan.cell(SourceKey.Card, row).box
                    val corner = Offset(card.x * dp, card.y * dp)
                    val u = SourceWaves.strayU(s.t, row)
                    if (u >= 0f) drawStrayWave(Offset(lamp[0], lamp[1]), corner, u, s, scratch)
                    // The card that carries the signal has something of its own to say.
                    val glint = max(SourceWaves.glint(s.t, row), if (carries(row)) TowerLamp.back(s.t) else 0f)
                    if (glint > 0f) {
                        drawEdgeCatch(corner, min(18f, card.h - 4f) * dp, 26f * dp, glint, s, scratch)
                    }
                }
            },
        )
    }

    if (panel != SourcePanel.NONE) {
        WhyPanel(
            panel == SourcePanel.CONSENT, frame, rp, width, plan.height,
            permit.box.x, permit.box.w, startup.box.bottom + 2f,
            onContinue = {
                panel = SourcePanel.NONE
                actions.startCapture()
            },
            onClose = { panel = SourcePanel.NONE },
            onSource = { actions.openLink("https://github.com/RamenFast/phosphor-mobil3") },
        )
    }

    // Upright the file plates stand as close under RECORD ON STARTUP as it stands under the licence.
    val lift = if (plan.wide) 0f else SourceLayout.PAD - 6f
    SourceDetail(
        state, frame, rp, beam, capturing, actions, fileKeys = !plan.wide,
        modifier = Modifier
            .offset(y = (plan.height - lift).dp)
            .width(width.dp)
            .wrapContentHeight(Alignment.Top, unbounded = true)
            .onSizeChanged { onDetailHeight(it.height / d - lift) }
            .padding(start = SourceLayout.PAD.dp, end = SourceLayout.PAD.dp, bottom = SourceLayout.PAD.dp),
    )
}

/**
 * Why Android calls it recording, standing over the rows it explains; with [asking] it is the
 * last word before Android's own question. A tap anywhere else puts it away.
 */
@Composable
private fun WhyPanel(
    asking: Boolean,
    frame: RoomFrame,
    rp: Palette,
    paneW: Float,
    paneH: Float,
    x: Float,
    w: Float,
    foot: Float,
    onContinue: () -> Unit,
    onClose: () -> Unit,
    onSource: () -> Unit,
) {
    Box(
        Modifier.size(paneW.dp, paneH.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .clearAndSetSemantics { },
    )
    Box(
        Modifier.offset(x.dp, KeyRoomPolicy.HEAD.dp).size(w.dp, (foot - KeyRoomPolicy.HEAD).dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind { drawWhyPanel(Rect(Offset.Zero, size), frame.signal()) }
                .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(11.dp),
        ) {
            Prose(
                (if (asking) "Android is about to say" else "Android says") +
                    " “start recording or casting” and ask you to " +
                    "SHARE YOUR SCREEN. That's the system's blanket wording for media " +
                    "capture — what phosphor actually takes is the AUDIO: the sound " +
                    "other apps play becomes light on this glass.",
                rp.ink, modifier = Modifier.padding(bottom = Dim.gap),
            )
            Prose(
                "Nothing is recorded, nothing leaves your phone, no data is taken — " +
                    "ever. The source is public, so you don't have to take our word " +
                    "for it. LIVE turns it off any time.",
                rp.muted, modifier = Modifier.padding(bottom = Dim.gap),
            )
            LinkCard("read the source", "github.com/RamenFast/phosphor-mobil3", rp, onSource)
            Spacer(Modifier.height(Dim.gap))
            Row(horizontalArrangement = Arrangement.spacedBy(Dim.gap)) {
                if (asking) {
                    FlatKey("CONTINUE", rp, active = true, onClick = onContinue)
                    FlatKey("NOT NOW", rp, onClick = onClose)
                } else {
                    FlatKey("CLOSE", rp, onClick = onClose)
                }
            }
        }
    }
}

/**
 * What a source needs besides its card: upright the two file keys, then capture's status and grants. The
 * queue's list and the manual's key stood here until Ben took them out (2026-12-06: "Could you remove the
 * queue part? The button for the manual?").
 */
@Composable
private fun SourceDetail(
    state: ScopeUiState,
    frame: RoomFrame,
    rp: Palette,
    beam: Color,
    capturing: Boolean,
    actions: ScopeActions,
    fileKeys: Boolean,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dim.gap)) {
        // Two plates like the two above them (Ben, 2026-12-06: "make those open as file and open as folder
        // buttons fit the style a little bit more").
        if (fileKeys) Row(horizontalArrangement = Arrangement.spacedBy(FILE_PLATE_GAP.dp)) {
            val carrying = state.sourceLabel == "deck"
            FilePlate("OPEN FILE", "Open a file", false, carrying, frame, Modifier.weight(1f)) { actions.openFile() }
            FilePlate("OPEN FOLDER", "Open a folder", true, carrying, frame, Modifier.weight(1f)) { actions.openFolder() }
        }
        if (state.captureStatus.isNotBlank()) {
            Prose(
                buildString {
                    append(state.captureStatus)
                    if (state.captureFix.isNotBlank()) append(" · fix: ${state.captureFix}")
                },
                if (state.live) beam else rp.muted,
            )
        }
        if (!state.captureMetadataAccess) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dim.gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Prose(
                    "Track names and cover art need NOTIFICATION ACCESS — a different " +
                        "switch than “allow notifications”. grant… opens the right one. " +
                        "Sound capture works without it.",
                    rp.muted, modifier = Modifier.weight(1f),
                )
                FlatKey("grant…", rp) { actions.openCaptureMetadataSettings() }
            }
        }
        if (state.rootCaptureEnabled || state.captureRoot) {
            Prose(
                "Root input: 16 kHz mono · duplicated mono. Protected or NO_SYSTEM_CAPTURE sources remain excluded.",
                rp.muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Dim.gap)) {
                FlatKey("STANDARD CAPTURE", rp, active = capturing && !state.captureRoot) {
                    actions.startStandardCapture()
                }
                if (!state.live) {
                    if (state.rootCaptureEnabled) FlatKey("RETRY ROOT", rp) { actions.startCapture() }
                    FlatKey("ROOT MANAGER", rp) { actions.openRootManager() }
                }
            }
        }
        Prose(
            "Standard capture uses Android's “share your screen” consent for audio and respects " +
                "apps that opt out of playback capture. Enabled, authorized root capture uses its " +
                "private helper instead. Nothing is recorded or sent away.",
            rp.muted,
        )
    }
}

/** The gap between the two file plates, the same as between the plates above them. */
private const val FILE_PLATE_GAP = 6f

/** A file plate is drawn this tall, as the licence plates are, and takes a finger over [FILE_PLATE_TOUCH]. */
private const val FILE_PLATE_H = 30f
private const val FILE_PLATE_TOUCH = 44f

/**
 * A file key upright: a plate with its word at the left and its glyph at the right. The plate is drawn at
 * the top of its touch box, so it stands as close under RECORD ON STARTUP as that stands under the licence.
 */
@Composable
private fun FilePlate(
    word: String,
    spoken: String,
    folder: Boolean,
    carrying: Boolean,
    frame: RoomFrame,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    val pressAt = remember { FloatArray(1) { BarMotion.NEVER } }
    val touch = remember { MutableInteractionSource() }
    val scratch = remember { SourceScratch() }
    Box(
        modifier
            .height(FILE_PLATE_TOUCH.dp)
            .semantics { contentDescription = spoken }
            .clickable(interactionSource = touch, indication = null, role = Role.Button) {
                Haptics.medium(view)
                pressAt[0] = frame.now()
                frame.nudge()
                onClick()
            }
            .drawBehind {
                val s = frame.signal()
                drawFilePlate(
                    Rect(0f, 0f, size.width, FILE_PLATE_H * 1.dp.toPx()), folder, carrying, s,
                    BarMotion.flash(s.t, pressAt[0]), scratch,
                )
            },
    ) {
        Mono(
            word, roomCream(0.86f), with(LocalDensity.current) { 9.5f.dp.toSp() },
            Modifier.padding(start = 14.dp).height(FILE_PLATE_H.dp).wrapContentHeight().clearAndSetSemantics { },
        )
    }
}
