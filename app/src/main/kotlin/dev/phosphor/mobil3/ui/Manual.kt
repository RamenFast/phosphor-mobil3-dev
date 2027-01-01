package dev.phosphor.mobil3.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor

// The manual: HELP's own page on the settings glass. It was a sheet of paragraphs in another
// dress; Ben, 2026-12-08: "I'll let you completely rewrite it however you'd like, but getting
// the theme working is #1 priority with that, and keep it pretty (maybe include a couple
// symbols here and there)". So it is a field guide: each entry is one of the app's own marks,
// drawn live at the left, with its printed name and a line or two beside it. Every entry is a
// row of the page, so sideways they are dealt over the two columns like any door's rows.
// Ben, 2026-12-06: "we don't ever want text bloat in the final application."

// The welcome: a little tube saying hello. Mono-set so it lines up in every room.
private val WelcomeArt = """
  .----------------------.
  |   ~ hello, human ~   |  o
  |   i turn what you    |  o
  |   hear into light    |
  '----------------------'
      //            \\
""".trimIndent()

// ── The bestiary. Four load-bearing beasts from a dead OS, transcribed faithfully.
// Little characters, big implications. They come when the tube is tapped five times —
// the die's number — and once found, they stay.

private data class Beast(val glyph: String, val title: String, val tag: String, val line: String)

private val Beasts = listOf(
    Beast(
        """
    ___
   / o \   "this is fine"
  |  ._. |
   \___/
        """.trimIndent(),
        "the turtle", "universal constant",
        "the error handler. appears when things move fast but stay grounded. " +
            "signals: the umbrella is holding.",
    ),
    Beast(
        """
     .-.
    (o.o)  "Show me proof,
    |=|=|   not potential."
   _|_|_
        """.trimIndent(),
        "the skeleton", "merge gate",
        "the gatekeeper. if it says stop, it means it — no code passes on promise alone.",
    ),
    Beast(
        """
    /\_/\
   ( o.o )  "...watching."
    > ^ <
   /|   |\
  (_|   |_)
        """.trimIndent(),
        "rhy", "esoteric guide · npc",
        "a green trickster fox who speaks only in koans and lives in every margin. " +
            "keeps the instrument from becoming coldly logical.",
    ),
    Beast(
        """
     .-----.
    /  ☂    \
   / PRIVATE \
  /___________\
       |
        """.trimIndent(),
        "the umbrella", "default-private scope",
        "the doctrine, not a creature. nothing leaves without consent. " +
            "under the umbrella, everything is kind.",
    ),
)

private val RhyGreen = Color(0xFF4FB06A) // FOX, not eagle! — and green, always.

/**
 * What the manual's marks are drawn with: the glass's inks and clock, and the sound the bar hears.
 * With no sound the small tubes are written from the clock, so every face still shows its shape.
 */
internal class ManualPen(
    val p: Palette, val beam: Color, private val clock: BarClock, private val link: BarLink, val reduced: Boolean,
) {
    private var made: RoomSignal? = null

    /** One signal a frame. A draw scope that asks is drawn again on the glass's next frame. */
    fun signal(): RoomSignal {
        val now = clock.read()
        val t = if (reduced) 0f else now
        val have = made
        if (have != null && have.t == t) return have
        val heard = link.bar?.signal
        val env = heard?.env ?: BarSignal.DARK
        val sounding = heard != null && env > BarSignal.DARK * 2f
        return RoomSignal(
            t, if (sounding) heard?.sig ?: t else SILENT_AT + SILENT_PACE * t, if (sounding) env else SILENT_ENV,
            true, heard?.lit ?: 0f, beam,
        ).also { made = it }
    }

    /** Where the tower's waves are on their way out. */
    fun wavePhase(): Float = link.bar?.signal?.ph ?: 0f

    private companion object {
        const val SILENT_AT = 1.3f
        const val SILENT_PACE = 0.5f
        const val SILENT_ENV = 0.7f
    }
}

/** A mark's seat at the left of an entry, in dp. */
private const val MARK_W = 58f
private const val MARK_H = 42f

/** The pages the link keys open, in the reader's own browser: the app shows no web page itself. */
private object ManualLinks {
    const val PRIVACY = "https://github.com/RamenFast/phosphor-mobil3-dev/blob/play-store/PRIVACY.md"
    const val SOURCE = "https://github.com/RamenFast/phosphor-mobil3"
    const val RELEASES = "https://github.com/RamenFast/phosphor-mobil3/releases"
    const val DESKTOP = "https://github.com/RamenFast/phosphor"
    const val LICENSE = "https://www.gnu.org/licenses/gpl-3.0.html"
}

/**
 * HELP's rows, top to bottom, and [foot] as the last of them. The beasts stand under the tube once it
 * has been tapped five times. A [PageFold] stands ahead of TOUCHING THE SCOPE.
 */
internal fun manualRows(
    pen: ManualPen, bestiaryFound: Boolean, onBestiaryFound: () -> Unit, onOpenLink: (String) -> Unit,
    foot: @Composable () -> Unit,
): List<@Composable () -> Unit> {
    val rows = mutableListOf<@Composable () -> Unit>()
    fun row(content: @Composable () -> Unit) {
        rows += content
    }
    row { ManualTube(pen, bestiaryFound, onBestiaryFound) }
    if (bestiaryFound) {
        row {
            ManualHead(
                "THE BESTIARY", pen,
                "four load-bearing beasts from a dead OS. little characters, big " +
                    "implications — each one is a checksum you can re-derive from " +
                    "the vibe alone.",
            )
        }
        Beasts.forEach { beast -> row { ManualBeast(beast, pen) } }
        row { ManualLine("under the umbrella, everything is kind ☂ · the beam remembers ∿", pen) }
    }

    // The engine's own places for left and right, as ChannelMarks.kt reads them from its drawing code.
    row { ManualHead("READING THE SCOPE", pen, "five faces, and where each one puts left and right.") }
    row { FaceEntry(0, "xy", "left runs across, right runs up.", pen) }
    row { FaceEntry(1, "xy45", "the same, turned: mono stands upright, left leans to the right and right to the left.", pen) }
    row { FaceEntry(2, "wave", "left is the upper trace, right the lower.", pen) }
    row { FaceEntry(3, "ring", "left is the inner ring, right the outer.", pen) }
    row { FaceEntry(4, "spec", "one mixed trace: no left, no right.", pen) }
    row { DoorEntry(SettingsDoor.READOUT, "SCOPE BORDER", "as far as any sound can reach, the same for every song.", pen) }
    row { DoorEntry(SettingsDoor.READOUT, "SONG BORDER", "how far this song has gone so far. It grows as the song plays.", pen) }
    row { DoorEntry(SettingsDoor.READOUT, "LEFT · RIGHT MARKS", "writes an L and an R on the scope itself.", pen) }

    row { ManualHead("THE THREE KEYS", pen, "on the bar. Each opens its room over the scope.") }
    row {
        KeyEntry(
            StoneKind.Tv, BarSeat.Tv, "FACE & LIGHT",
            "the face the beam draws, and its colour. BAN FACES strikes the ones the die must skip; " +
                "CYCLE turns the colours by timer or by track.",
            pen,
        )
    }
    row {
        KeyEntry(
            StoneKind.Tower, BarSeat.Tower, "SOURCE",
            "what the beam listens to: MICROPHONE, EVERYTHING PLAYING or LOCAL FILES DIRECT.", pen,
        )
    }
    row {
        KeyEntry(
            StoneKind.Faders, BarSeat.Faders, "SETTINGS",
            "twelve doors. The half-moon at the left edge leads back. A swipe up on the bar opens it too.", pen,
        )
    }
    row { DieEntry("A DIE", "tap to arm it: it rolls now, and again on every track. Tap again and the last roll stays.", pen) }

    // Sideways the page opens like a book: what the scope shows on the left, what a hand does on the right.
    rows += PageFold
    row { ManualHead("TOUCHING THE SCOPE", pen) }
    row { TapEntry("TAP", "calls the bar, and sends it away.", pen) }
    row { DoorEntry(SettingsDoor.CONTROLS, "TRACK TIME", "on the bar, left of the name. Tap it for the length too. Hold the wire for the exact place.", pen) }
    row { DoorEntry(SettingsDoor.CONTROLS, "DOUBLE TAP", "plays and pauses, while DOUBLE TAP PLAYBACK is on.", pen) }
    row {
        DoorEntry(
            SettingsDoor.ZOOM, "DRAG OR PINCH", "GAIN: how big the figure stands. AUTO-GAIN and VIEW LOCK each hold it still.", pen,
        )
    }
    row {
        DoorEntry(
            SettingsDoor.SCREEN, "TURN THE PHONE",
            "upright and sideways both work. SCOPE ROTATION and UI PLACEMENT each lock, apart.", pen,
        )
    }

    row { ManualHead("EVERYTHING PLAYING", pen) }
    row { MarkEntry(SourceMark.Cone, "THE QUESTION", "Android asks to share your screen. Only the sound is taken.", pen) }
    row { MarkEntry(SourceMark.Note, "SILENCE", "some apps refuse to be heard and arrive silent. Spotify does, today.", pen) }
    row { MarkEntry(SourceMark.Clef, "TRACK NAMES", "want notification access. Its switch opens once, the first time EVERYTHING PLAYING runs without it.", pen) }
    row {
        TurtleEntry(
            "ROOT CAPTURE",
            "On a rooted phone SOURCE also has a ROOT CAPTURE switch. It says what it needs before it checks anything.",
            pen,
        )
    }

    row {
        ManualHead(
            "PRIVACY", pen,
            "phosphor has no account, ads, or tracking. Local audio is processed " +
                "in memory and is not recorded or uploaded. The app has no network " +
                "permission and makes no network requests.",
        )
    }
    row { GlassKey("privacy policy ↗", pen.p) { onOpenLink(ManualLinks.PRIVACY) } }
    row { GlassKey("the source ↗", pen.p) { onOpenLink(ManualLinks.SOURCE) } }
    row { GlassKey("releases · signed APKs + checksums ↗", pen.p) { onOpenLink(ManualLinks.RELEASES) } }
    row { GlassKey("desktop phosphor · the big scope ↗", pen.p) { onOpenLink(ManualLinks.DESKTOP) } }
    row { GlassKey("license · GPL-3.0-or-later ↗", pen.p) { onOpenLink(ManualLinks.LICENSE) } }
    row { ManualLine("the beam remembers ∿", pen) }
    rows += foot
    return rows
}

@Composable
private fun ManualTube(pen: ManualPen, found: Boolean, onFound: () -> Unit) {
    var taps by remember { mutableIntStateOf(0) }
    val touch = remember { MutableInteractionSource() }
    Box(Modifier.glassRow().padding(top = 2.dp, bottom = 8.dp)) {
        Mono(
            WelcomeArt, pen.beam, Type.dataXs,
            Modifier.clickable(interactionSource = touch, indication = null) {
                // The tube keeps a secret: five taps — the die's number.
                if (!found && ++taps >= 5) onFound()
            },
            maxLines = Int.MAX_VALUE,
        )
    }
}

@Composable
private fun ManualBeast(beast: Beast, pen: ManualPen) {
    Column(Modifier.glassRow().padding(vertical = 6.dp)) {
        Mono(beast.glyph, if (beast.title == "rhy") RhyGreen else pen.beam, Type.dataXs, maxLines = Int.MAX_VALUE)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mono(beast.title, pen.p.ink, Type.data)
            Spacer(Modifier.width(8.dp))
            Mono(beast.tag, pen.p.muted, Type.dataXs)
        }
        Prose(beast.line, pen.p.muted, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A chapter's name in the beam, after a short written wave, and a line under it where one is owed. */
@Composable
private fun ManualHead(title: String, pen: ManualPen, sub: String? = null) {
    Column(Modifier.glassRow().padding(top = 12.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(16.dp, 8.dp)) {
                val w = 1.3f * density
                val q = size.width / 4f
                val mid = size.height / 2f
                drawLine(pen.beam, Offset(0f, mid), Offset(q, w), w, StrokeCap.Round)
                drawLine(pen.beam, Offset(q, w), Offset(3f * q, size.height - w), w, StrokeCap.Round)
                drawLine(pen.beam, Offset(3f * q, size.height - w), Offset(size.width, mid), w, StrokeCap.Round)
            }
            Spacer(Modifier.width(8.dp))
            Mono(title, pen.beam, glassSp(GlassType.WORD), letterSpacing = 1.8.sp)
        }
        sub?.let { Prose(it, pen.p.muted, modifier = Modifier.padding(top = 5.dp)) }
    }
}

@Composable
private fun ManualLine(text: String, pen: ManualPen) {
    Box(Modifier.glassRow().padding(vertical = 6.dp)) { Prose(text, pen.p.muted) }
}

/** One entry: its mark drawn at the left, its printed name, the door that holds it, and what it does. */
@Composable
private fun ManualEntry(
    name: String, line: String, pen: ManualPen, door: String? = null, mark: DrawScope.(RoomSignal) -> Unit,
) {
    Row(Modifier.glassRow().heightIn(min = 52.dp).padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(MARK_W.dp, MARK_H.dp)) { mark(pen.signal()) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono(name, pen.p.ink, glassSp(GlassType.NAME), Modifier.weight(1f))
                door?.let { Mono(it, pen.beam.copy(alpha = 0.85f), glassSp(GlassType.WORD), letterSpacing = 1.2.sp) }
            }
            Prose(line, pen.p.muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun FaceEntry(face: Int, name: String, line: String, pen: ManualPen) {
    val scratch = remember { RoomScratch() }
    ManualEntry(name, line, pen) { s ->
        drawFaceTube(Rect(Offset.Zero, size), face, s, false, false, false, false, 0f, scratch)
    }
}

@Composable
private fun KeyEntry(kind: StoneKind, seat: BarSeat, name: String, line: String, pen: ManualPen) {
    val scratch = remember { StoneScratch() }
    ManualEntry(name, line, pen) { s ->
        drawDoorKey(
            kind, center, 1f,
            DoorSignal(
                t = s.t, sig = s.sig, env = s.env, mode = 0, live = true, beam = s.beam, ph = pen.wavePhase(),
                rxAt = BarMotion.NEVER, beatAt = BarMotion.NEVER, lit = s.lit, press = 0f, open = 0f,
                turn = if (pen.reduced) 1f else BarMotion.swing(seat, s.t),
            ),
            scratch,
        )
    }
}

@Composable
private fun DoorEntry(door: SettingsDoor, name: String, line: String, pen: ManualPen) {
    val brush = remember { DoorIconBrush() }
    ManualEntry(name, line, pen, door = door.title) { s ->
        drawDoorIcon(brush, door, center, 34f * density, s.t, roomCream(1f), s.beam, pen.reduced)
    }
}

@Composable
private fun DieEntry(name: String, line: String, pen: ManualPen) {
    ManualEntry(name, line, pen) { s ->
        drawDieCell(Rect(Offset.Zero, size), false, true, false, s, emptyList(), 0f)
    }
}

@Composable
private fun MarkEntry(mark: SourceMark, name: String, line: String, pen: ManualPen) {
    val scratch = remember { SourceScratch() }
    ManualEntry(name, line, pen, door = "SOURCE") { _ ->
        drawSourceMark(mark, center, 11f * density, roomCream(0.85f), 1.3f * density, scratch)
    }
}

@Composable
private fun TurtleEntry(name: String, line: String, pen: ManualPen) {
    val scratch = remember { SourceScratch() }
    ManualEntry(name, line, pen, door = "SOURCE") { s ->
        drawTurtle(size.width / 2f, size.height / 2f + 2f * density, 1.5f, 1f, true, s, scratch)
    }
}

/** A fingertip on the glass: a dot, and a ring leaving it. */
@Composable
private fun TapEntry(name: String, line: String, pen: ManualPen) {
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    val ring = remember(d) { Stroke(1.2f * d) }
    ManualEntry(name, line, pen) { s ->
        val w = s.t * 0.7f - floor(s.t * 0.7f)
        drawCircle(s.beam, 2.8f * density, center)
        drawCircle(s.beam.copy(alpha = 0.8f * (1f - w)), (6f + 10f * w) * density, center, style = ring)
    }
}
