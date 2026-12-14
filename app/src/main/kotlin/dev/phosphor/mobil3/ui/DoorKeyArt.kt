package dev.phosphor.mobil3.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// The three door keys, raised: take B of the design mock's icon(). Each is a glass stone
// like the transport keys (GlassStone.kt), and the beam writes on it: the scope's figure
// on the TV's tube, sound climbing the tower's leg with waves leaving its lamp, a lit dot
// on every fader. A press squashes the key and floods it gold; its open room keeps it lit.
//
// A written dot's canvas shadowBlur is drawn as a halo that fades out `blur` past the
// dot's rim; a written line's, as GlassStone.kt's wider stroke underneath.

/** What a door key's art reads each frame: the mock's S (see IS() in frame()). */
internal class DoorSignal(
    val t: Float, val sig: Float, val env: Float,
    val mode: Int,            // the mock's face order: 0 xy, 1 xy45, 2 wave, 3 ring, 4 spec
    val live: Boolean,        // a source feeds the beam (the mock's src)
    val beam: Color, val ph: Float, val rxAt: Float, val beatAt: Float, val lit: Float,
    val press: Float,         // fl: a press, 1..0
    val open: Float,          // its room, 0..1
    val turn: Float,          // -1..1, its sway; in its room a finger turns the tower further (TowerSpin)
    val pitch: Float = -0.26f,
    // The tower's waves: which way they leave the lamp, half their width, and how far they
    // travel in dp at key size. On a key they go toward the TV, as wide as the key lets them
    // be (NaN); grown in its room the tower sends them up and out.
    val waveAim: Float = GlassMath.TAU / 2f,
    val waveHalf: Float = Float.NaN,
    val waveReach: Float = Float.NaN,
    // How bright the tower's lamp burns, 0..1. Steady on a key.
    val lamp: Float = 1f,
)

/** Where the tower's near foot and its lamp stand, so a room can run cords to them. */
internal class DoorAnchors(val foot: Offset, val lamp: Offset)

/** The stand-in signal the TV's tube shows: one closed figure a face, about -1..1 each way. */
internal object DoorFigure {
    const val STEPS = 90

    /** Writes STEPS + 1 points into [out] as x, y pairs. [mode] is DoorSignal.mode. */
    fun fill(mode: Int, t: Float, env: Float, out: FloatArray) {
        for (i in 0..STEPS) {
            val u = i / STEPS.toFloat()
            val p = u * GlassMath.TAU
            val x: Float
            val y: Float
            when (mode) {
                0 -> { // xy: scope art
                    x = (sin(2f * p + t * 0.31f) + 0.38f * sin(5f * p + t * 0.9f)) * 0.68f * env
                    y = (sin(3f * p + t * 0.17f) + 0.38f * sin(7f * p - t * 0.6f)) * 0.68f * env
                }
                1 -> { // xy45, the goniometer: mostly mid, a little side
                    x = (0.3f * sin(5f * p + t * 0.9f) + 0.12f * sin(13f * p - t * 0.4f)) * env
                    y = (0.74f * sin(3f * p + t * 0.31f) + 0.2f * sin(8f * p + t * 0.6f)) * env
                }
                2 -> { // waveform
                    x = u * 2f - 1f
                    y = (sin(3f * p + t * 2.2f) * 0.6f + sin(11f * p + t * 3.1f) * 0.25f) * env * sin(p / 2f)
                }
                3 -> { // ring: the waveform, bent round
                    val r = 0.62f + 0.3f * env * (sin(9f * p + t * 2.2f) * 0.6f + sin(17f * p - t * 3.1f) * 0.3f)
                    x = r * cos(p) * 0.92f
                    y = r * sin(p) * 0.92f
                }
                else -> { // spectrum
                    x = u * 2f - 1f
                    y = 0.72f - 1.35f * env * exp(-2.2f * u) *
                        abs(0.55f + 0.45f * sin(34f * u - t * 2.6f) * sin(9f * u + t * 0.7f))
                }
            }
            out[2 * i] = x
            out[2 * i + 1] = y
        }
    }
}

private object Door {
    val CREAM = Color(0xFFECE2CD)
    val KNOB = Color(0xFFF1BF40).copy(alpha = 0.85f)
    val TUBE = Color(0xFF020203)

    // The set is a slab; its antennas are rods and its feet stand a little shallower.
    val TV_DEPTHS = floatArrayOf(1f, 0.3f, 0.3f, 0.62f, 0.62f)

    // Three faders: where each rail stands, where its dot rests, where it slides while the room is open.
    val FADER_X = floatArrayOf(-0.62f, 0f, 0.62f)
    val FADER_REST = floatArrayOf(-0.42f, 0.36f, -0.04f)
    val FADER_OPEN = floatArrayOf(0.3f, -0.5f, 0.46f)
    const val KNOB_RADIUS = 0.25f

    /** How far the tower's waves travel from its lamp, in dp at key size. */
    const val WAVE_REACH = 22f

    /** The fraction of [x], 0 until 1: where one of three evenly spaced things is on its loop. */
    fun cycle(x: Float): Float = x - floor(x)
}

/** Take B (raised) of the mock's icon() for Tv, Tower, Faders. scale 1 = key size (a glyph spans about 30 dp). */
internal fun DrawScope.drawDoorKey(
    kind: StoneKind, center: Offset, scale: Float, s: DoorSignal, scratch: StoneScratch,
): DoorAnchors? {
    if (kind != StoneKind.Tv && kind != StoneKind.Tower && kind != StoneKind.Faders) return null
    if (!(scale > 0f)) return null
    val dp = 1.dp.toPx()
    val hot = max(s.press, 0.85f * s.open)
    val pose = scratch.pose
    pose.x = 0f; pose.y = 0f; pose.s = 1f
    pose.rx = 0f; pose.ry = 0f; pose.rz = 0f
    pose.phase = 0f; pose.live = 0f; pose.parts = null
    pose.sy = 1f - 0.13f * s.press
    pose.gold = max(GlassMath.smooth(s.press * 1.6f), 0.9f * s.open)
    pose.flash = 0.35f * s.press
    val height = 30f * scale * dp
    return when (kind) {
        StoneKind.Tv -> {
            drawTv(center, height, scale, dp, s, hot, scratch)
            null
        }
        StoneKind.Tower -> drawTower(center, height, scale, dp, s, scratch)
        else -> {
            drawFaders(center, height, scale, dp, s, hot, scratch)
            null
        }
    }
}

private fun doorLook(s: DoorSignal, depth: Float, partDepth: FloatArray? = null) = StoneLook(
    yaw = 0.36f * s.turn, pitch = s.pitch, beam = s.beam, depth = depth, lit = s.lit,
    solid = true, partDepth = partDepth,
)

private fun DrawScope.drawTv(
    center: Offset, height: Float, scale: Float, dp: Float, s: DoorSignal, hot: Float, scratch: StoneScratch,
) {
    drawStone(StoneKind.Tv, center, height, scratch.pose, doorLook(s, 0.5f, Door.TV_DEPTHS), scratch)
    val f = scratch.front

    // The tube, set into the face.
    val tube = scratch.outline
    tube.rewind()
    tube.moveTo(f.x(-0.8f, -0.22f, 0.01f), f.y(-0.8f, -0.22f, 0.01f))
    tube.lineTo(f.x(0.5f, -0.22f, 0.01f), f.y(0.5f, -0.22f, 0.01f))
    tube.lineTo(f.x(0.5f, 0.64f, 0.01f), f.y(0.5f, 0.64f, 0.01f))
    tube.lineTo(f.x(-0.8f, 0.64f, 0.01f), f.y(-0.8f, 0.64f, 0.01f))
    tube.close()
    drawPath(tube, Door.TUBE)
    drawPath(tube, s.beam.copy(alpha = GlassMath.clamp(0.03f + 0.05f * s.env + 0.16f * hot)))
    drawPath(tube, Door.CREAM.copy(alpha = 0.4f), style = scratch.stroke(max(0.7f, 0.5f * scale) * dp))

    if (s.live) {
        // The figure: a thin halo, then a crisp bright core.
        val points = scratch.figure
        DoorFigure.fill(s.mode, s.sig, min(1f, 0.62f + 0.5f * s.env), points)
        val wire = scratch.trace
        wire.rewind()
        for (i in 0..DoorFigure.STEPS) {
            val gx = -0.15f + points[2 * i] * 0.6f
            val gy = 0.21f + points[2 * i + 1] * 0.38f
            val x = f.x(gx, gy, 0.01f)
            val y = f.y(gx, gy, 0.01f)
            if (i == 0) wire.moveTo(x, y) else wire.lineTo(x, y)
        }
        val width = max(1.2f, scale) * dp
        val blur = 2f * dp
        clipPath(tube) {
            for (g in 0 until GlassMath.GLOW_LAYERS) {
                drawPath(
                    wire, s.beam.copy(alpha = 0.55f * GlassMath.glowAlpha(width, blur, g)),
                    style = scratch.stroke(GlassMath.glowWidth(width, blur, g)),
                )
            }
            drawPath(wire, s.beam.copy(alpha = 0.55f), style = scratch.stroke(width))
            drawPath(
                wire, ZoomDialMath.hot(s.beam, 0.5f).copy(alpha = 1f),
                style = scratch.stroke(max(0.75f, 0.5f * scale) * dp),
            )
        }
    }

    // Its two knobs.
    val knob = max(0.9f, 1.1f * scale) * dp
    drawCircle(Door.KNOB, knob, Offset(f.x(0.75f, -0.02f, 0.01f), f.y(0.75f, -0.02f, 0.01f)))
    drawCircle(Door.KNOB, knob, Offset(f.x(0.75f, 0.36f, 0.01f), f.y(0.75f, 0.36f, 0.01f)))

    // What the tower sent arrives at the tip of the right antenna.
    val rx = if (s.live) exp(-(s.t - s.rxAt) / 0.14f) else 0f
    if (rx > 0.02f) {
        val tip = Offset(f.x(0.625f, -0.975f, 0f), f.y(0.625f, -0.975f, 0f))
        writeDot(tip, (1f + 1.5f * rx) * scale * dp, s.beam.copy(alpha = GlassMath.clamp(rx)), 8f * dp)
    }
}

private fun DrawScope.drawTower(
    center: Offset, height: Float, scale: Float, dp: Float, s: DoorSignal, scratch: StoneScratch,
): DoorAnchors {
    // A lattice of bars, not planks.
    drawStone(StoneKind.Tower, center, height, scratch.pose, doorLook(s, 0.3f), scratch)
    val f = scratch.front
    val lamp = Offset(f.x(0f, -1f, 0f), f.y(0f, -1f, 0f))
    val foot = Offset(f.x(0.66f, 1f, 0f), f.y(0.66f, 1f, 0f))

    if (s.live) {
        // The sound climbs the near leg.
        val ax = f.x(0.66f, 1f, 0.01f)
        val ay = f.y(0.66f, 1f, 0.01f)
        val bx = f.x(0.15f, -0.62f, 0.01f)
        val by = f.y(0.15f, -0.62f, 0.01f)
        val bead = max(1f, 0.8f * scale) * dp
        for (j in 0..2) {
            val u = Door.cycle(s.ph * 0.7f + j / 3f)
            writeDot(Offset(ax + (bx - ax) * u, ay + (by - ay) * u), bead, s.beam.copy(alpha = 1f - 0.5f * u), 6f * dp)
        }
    }

    // The lamp, a little larger on the beat.
    val beat = if (s.live) exp(-(s.t - s.beatAt) / 0.12f) else 0f
    val bulb = 1.7f * scale * dp * (1f + 0.3f * beat)
    if (s.live) writeDot(lamp, bulb, s.beam.copy(alpha = 0.95f * s.lamp), 7f * dp)
    else drawCircle(Door.CREAM.copy(alpha = 0.45f * s.lamp), bulb, lamp)

    if (s.live) {
        // Its waves leave the lamp, fading as they go.
        val near = 4f * scale * dp
        val far = (if (s.waveReach.isNaN()) Door.WAVE_REACH else s.waveReach) * scale * dp
        val width = (if (scale > 2f) 1.9f else 1.3f) * dp
        val blur = 7f * dp
        val arc = scratch.trace
        for (j in 0..2) {
            val u = Door.cycle(s.ph + j / 3f)
            val radius = near + u * (far - near)
            val spread = if (s.waveHalf.isNaN()) asin(min(1f, 7.5f * scale * dp / radius)) else s.waveHalf
            val alpha = GlassMath.clamp((1f - u).pow(0.8f) * (0.3f + 0.7f * s.env) + 0.12f)
            val steps = ceil(2f * spread * radius / (3f * dp)).toInt().coerceIn(6, 96)
            arc.rewind()
            for (i in 0..steps) {
                val a = s.waveAim - spread + 2f * spread * i / steps
                val x = lamp.x + radius * cos(a)
                val y = lamp.y + radius * sin(a)
                if (i == 0) arc.moveTo(x, y) else arc.lineTo(x, y)
            }
            for (g in 0 until GlassMath.GLOW_LAYERS) {
                drawPath(
                    arc, s.beam.copy(alpha = alpha * GlassMath.glowAlpha(width, blur, g)),
                    style = scratch.stroke(GlassMath.glowWidth(width, blur, g)),
                )
            }
            drawPath(arc, s.beam.copy(alpha = alpha), style = scratch.stroke(width))
        }
    }
    return DoorAnchors(foot, lamp)
}

private fun DrawScope.drawFaders(
    center: Offset, height: Float, scale: Float, dp: Float, s: DoorSignal, hot: Float, scratch: StoneScratch,
) {
    // The soundboard: thin rails, and a knob standing prouder on each.
    val slide = GlassMath.smooth(s.open)
    val knobs = scratch.knobs
    for (i in 0..2) {
        val y = Door.FADER_REST[i] + (Door.FADER_OPEN[i] - Door.FADER_REST[i]) * slide
        val knob = knobs[i]
        for (c in 0 until 8) {
            val a = (c + 0.5f) * GlassMath.TAU / 8f
            knob[2 * c] = Door.FADER_X[i] + Door.KNOB_RADIUS * cos(a)
            knob[2 * c + 1] = y + Door.KNOB_RADIUS * sin(a)
        }
    }
    drawStone(StoneKind.Faders, center, height, scratch.pose, doorLook(s, 0.2f), scratch)
    drawStoneParts(knobs, center, height, scratch.pose, doorLook(s, 0.62f), scratch)
    val f = scratch.front
    val dot = max(0.9f, 1.15f * scale) * dp
    val ink = s.beam.copy(alpha = GlassMath.clamp(0.55f + 0.45f * hot))
    for (i in 0..2) {
        val y = Door.FADER_REST[i] + (Door.FADER_OPEN[i] - Door.FADER_REST[i]) * slide
        writeDot(Offset(f.x(Door.FADER_X[i], y, 0.01f), f.y(Door.FADER_X[i], y, 0.01f)), dot, ink, 5f * dp)
    }
}

/**
 * A dot the beam writes. Under it lies its glow: about half the dot's alpha at the rim
 * (less for a dot smaller than the blur), gone [blur] px further out.
 */
private fun DrawScope.writeDot(at: Offset, radius: Float, ink: Color, blur: Float) {
    if (!(radius > 0f)) return
    val reach = radius + blur
    val rim = min(0.5f, 2f * radius * radius / (blur * blur))
    val heart = min(1f, rim * reach / blur) * ink.alpha
    drawCircle(Brush.radialGradient(listOf(ink.copy(alpha = heart), ink.copy(alpha = 0f)), at, reach), reach, at)
    drawCircle(ink, radius, at)
}
