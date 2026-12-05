package dev.phosphor.mobil3.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// The glass stone: a port of the design mock's stone(). A glyph is a set of flat
// outlines in a 2 x 2 box; each is pushed out into a solid of near-black plum glass and
// turned so its left wall and its top show. The lights are fixed: a pink rim from
// back-left on the left walls, violet on top, gold gathering on the low-right bevel.
// The key light leans toward the beam's colour as the music gets louder (StoneLook.lit).
//
// Two things differ from the mock. The scope's own picture is not mirrored on the face:
// the app cannot sample its SurfaceView. And a canvas shadowBlur glow is drawn as one
// wider, fainter stroke under the line: GLOW_SPREAD of the blur wider, carrying the
// line's alpha thinned over that width, so a thin line glows as little as it does
// under a real blur.
//
// The mock draws in dp; here every length is px. Its dp constants are multiplied by the
// density, the glyph's own units by half the stone's height.

internal object GlassMath {
    const val TAU = 6.2831855f
    const val DEG = 0.017453292f

    fun clamp(u: Float): Float = u.coerceIn(0f, 1f)

    fun smooth(u: Float): Float {
        val c = clamp(u)
        return c * c * (3f - 2f * c)
    }

    // ── A line's glow. The mock writes a line with a canvas shadowBlur under it: the line
    //    again, blurred by a Gaussian half the blur wide. Here it is laid as three strokes
    //    under the line, widest and faintest first, that step down along that same bell. One
    //    wide stroke read as a second border around every lit key (Ben, 2026-12-05: "some
    //    discrepencies, especially around the boarders and the design of the buttons"). ──

    const val GLOW_LAYERS = 3

    /** How far each layer reaches to either side of the line, in Gaussian widths. */
    private val GLOW_REACH = floatArrayOf(2f, 1.2f, 0.6f)

    /** What each layer adds, as a share of the bell's height at the line. */
    private val GLOW_SHARE = floatArrayOf(0.278f, 0.389f, 0.289f)

    /** √(2π) / 2: a line [width] wide blurred by [blur] is width / (this × blur) high at its middle. */
    private const val GLOW_BELL = 1.2533f

    /** The width of glow stroke [layer] under a line [width] wide, for a blur of [blur] px. */
    fun glowWidth(width: Float, blur: Float, layer: Int): Float = width + GLOW_REACH[layer] * blur

    /** The share of the line's alpha that stroke carries. A blur of nothing leaves the line itself. */
    fun glowAlpha(width: Float, blur: Float, layer: Int): Float {
        val height = if (blur > 0f) width / (GLOW_BELL * blur) else 1f
        return GLOW_SHARE[layer] * min(1f, height)
    }
}

/**
 * Front silhouettes in glyph space, x right, y down, -1..1, every outline wound clockwise
 * on the screen. A wall's outward side is read from that winding.
 */
internal object StoneGlyphs {
    private val prev = wound(
        floatArrayOf(1f, -0.88f, 1f, 0.88f, 0.05f, 0f),
        floatArrayOf(-0.05f, -0.88f, -0.05f, 0.88f, -1f, 0f),
    )
    private val play = wound(floatArrayOf(-0.78f, -1f, 0.98f, 0f, -0.78f, 1f))
    private val pause = wound(
        floatArrayOf(-0.8f, -1f, -0.22f, -1f, -0.22f, 1f, -0.8f, 1f),
        floatArrayOf(0.22f, -1f, 0.8f, -1f, 0.8f, 1f, 0.22f, 1f),
    )
    private val next = wound(
        floatArrayOf(-1f, -0.88f, -0.05f, 0f, -1f, 0.88f),
        floatArrayOf(0.05f, -0.88f, 1f, 0f, 0.05f, 0.88f),
    )

    // The set, its two antennas, its two feet.
    private val tv = wound(
        floatArrayOf(-1f, -0.3f, -0.9f, -0.4f, 0.9f, -0.4f, 1f, -0.3f, 1f, 0.72f, 0.9f, 0.82f, -0.9f, 0.82f, -1f, 0.72f),
        floatArrayOf(-0.16f, -0.44f, -0.08f, -0.44f, -0.52f, -1f, -0.59f, -0.96f),
        floatArrayOf(0.08f, -0.44f, 0.16f, -0.44f, 0.66f, -0.96f, 0.59f, -1f),
        floatArrayOf(-0.76f, 0.82f, -0.5f, 0.82f, -0.56f, 1f, -0.82f, 1f),
        floatArrayOf(0.5f, 0.82f, 0.76f, 0.82f, 0.82f, 1f, 0.56f, 1f),
    )

    // A lattice: two legs, the cap, the mast, two rings, and a brace in every bay.
    private val tower = wound(
        floatArrayOf(-0.74f, 1f, -0.58f, 1f, -0.1f, -0.62f, -0.2f, -0.62f),
        floatArrayOf(0.58f, 1f, 0.74f, 1f, 0.2f, -0.62f, 0.1f, -0.62f),
        floatArrayOf(-0.26f, -0.72f, 0.26f, -0.72f, 0.2f, -0.6f, -0.2f, -0.6f),
        floatArrayOf(-0.05f, -1f, 0.05f, -1f, 0.05f, -0.72f, -0.05f, -0.72f),
        floatArrayOf(-0.4f, 0.4f, 0.4f, 0.4f, 0.42f, 0.47f, -0.42f, 0.47f),
        floatArrayOf(-0.24f, -0.15f, 0.24f, -0.15f, 0.26f, -0.08f, -0.26f, -0.08f),
        floatArrayOf(-0.04f, 0.47f, 0.04f, 0.47f, -0.5f, 1f, -0.58f, 1f),
        floatArrayOf(-0.04f, 0.47f, 0.04f, 0.47f, 0.58f, 1f, 0.5f, 1f),
        floatArrayOf(-0.26f, -0.08f, -0.18f, -0.08f, 0.4f, 0.4f, 0.32f, 0.4f),
        floatArrayOf(0.18f, -0.08f, 0.26f, -0.08f, -0.32f, 0.4f, -0.4f, 0.4f),
        floatArrayOf(-0.11f, -0.6f, -0.04f, -0.6f, 0.24f, -0.15f, 0.17f, -0.15f),
        floatArrayOf(0.04f, -0.6f, 0.11f, -0.6f, -0.17f, -0.15f, -0.24f, -0.15f),
    )

    // Three fader rails.
    private val faders = wound(rail(-0.62f), rail(0f), rail(0.62f))

    private val listed: Map<StoneKind, List<List<Offset>>> = StoneKind.entries.associateWith { kind ->
        flat(kind).map { p -> List(p.size / 2) { Offset(p[2 * it], p[2 * it + 1]) } }
    }

    fun parts(kind: StoneKind): List<List<Offset>> = listed.getValue(kind)

    /** The same outlines as x, y pairs, one array a part: what the draw reads each frame. */
    fun flat(kind: StoneKind): Array<FloatArray> = when (kind) {
        StoneKind.Prev -> prev
        StoneKind.Play -> play
        StoneKind.Pause -> pause
        StoneKind.Next -> next
        StoneKind.Tv -> tv
        StoneKind.Tower -> tower
        StoneKind.Faders -> faders
    }

    private fun rail(x: Float) = floatArrayOf(x - 0.07f, -0.92f, x + 0.07f, -0.92f, x + 0.07f, 0.92f, x - 0.07f, 0.92f)

    /** The winding fix: an outline whose signed area is negative is read backwards. */
    private fun wound(vararg polys: FloatArray): Array<FloatArray> = Array(polys.size) { index ->
        val p = polys[index]
        val n = p.size / 2
        var area = 0f
        for (i in 0 until n) {
            val j = (i + 1) % n
            area += p[2 * i] * p[2 * j + 1] - p[2 * j] * p[2 * i + 1]
        }
        if (area >= 0f) p else FloatArray(p.size) { k ->
            val from = n - 1 - k / 2
            p[2 * from + k % 2]
        }
    }
}

/**
 * How one drawn stone stands: where a point of its glyph lands on the screen. Filled by
 * every draw; it holds the last stone drawn with its scratch.
 */
internal class StoneFront {
    private var cx = 0f
    private var cy = 0f
    private var r = 0f
    private var cw = 1f
    private var sw = 0f
    private var cp = 1f
    private var sp = 0f
    private var cr = 1f
    private var sr = 0f
    private var dx = 0f
    private var dy = 0f
    private var s = 1f
    private var sy = 1f
    private var wide = 1f
    private var half = 0f

    fun set(
        cx: Float, cy: Float, r: Float, cw: Float, sw: Float, cp: Float, sp: Float, cr: Float, sr: Float,
        pose: StonePose, half: Float,
    ) {
        this.cx = cx; this.cy = cy; this.r = r
        this.cw = cw; this.sw = sw; this.cp = cp; this.sp = sp; this.cr = cr; this.sr = sr
        dx = pose.x; dy = pose.y; s = pose.s; sy = pose.sy
        wide = 1f / sqrt(pose.sy)
        this.half = half
    }

    // A point of the turned solid, in glyph units, on the screen. Depth grows toward the eye.
    fun screenX(x: Float, z: Float): Float = cx + (x * cw + z * sw + dx) * r
    fun screenY(x: Float, y: Float, z: Float): Float = cy + (y * cp - (z * cw - x * sw) * sp - dy) * r
    fun depth(x: Float, y: Float, z: Float): Float = y * sp + (z * cw - x * sw) * cp

    /** A point of the glyph's front, [dz] glyph units proud of the face, in px. */
    fun x(gx: Float, gy: Float, dz: Float): Float {
        val xx = gx * wide
        val yy = 1f - (1f - gy) * sy
        return screenX((xx * cr - yy * sr) * s, half + dz)
    }

    fun y(gx: Float, gy: Float, dz: Float): Float {
        val xx = gx * wide
        val yy = 1f - (1f - gy) * sy
        return screenY((xx * cr - yy * sr) * s, (xx * sr + yy * cr) * s, half + dz)
    }
}

/** Reusable paths and arrays so a 120 Hz draw allocates little. The caller remembers one per key. */
internal class StoneScratch {
    val outline = Path()
    val quad = Path()
    val trace = Path()

    val front = StoneFront()
    /** What drawStone returns: it reads [front], so it holds until this scratch draws again. */
    val frontAt: (gx: Float, gy: Float, dz: Float) -> Offset = { gx, gy, dz ->
        Offset(front.x(gx, gy, dz), front.y(gx, gy, dz))
    }

    // What a door key keeps between frames: its pose, its fader knobs, its screen's figure.
    val pose = StonePose()
    val knobs = Array(3) { FloatArray(16) }
    val figure = FloatArray(2 * (DoorFigure.STEPS + 1))

    // Per point: the flat outline, its front and back on the screen, the way its edge faces.
    var flatX = FloatArray(0)
    var flatY = FloatArray(0)
    var frontX = FloatArray(0)
    var frontY = FloatArray(0)
    var frontZ = FloatArray(0)
    var backX = FloatArray(0)
    var backY = FloatArray(0)
    var backZ = FloatArray(0)
    var edgeX = FloatArray(0)
    var edgeY = FloatArray(0)

    // Per wall: the edge it hangs from, the way it faces, how far it is.
    var wallA = IntArray(0)
    var wallB = IntArray(0)
    var wallX = FloatArray(0)
    var wallY = FloatArray(0)
    var wallZ = FloatArray(0)
    var wallOrder = IntArray(0)

    // Per part: its points, its depth, its place in the draw order, its walls.
    var start = IntArray(0)
    var count = IntArray(0)
    var partZ = FloatArray(0)
    var order = IntArray(0)
    var wallFrom = IntArray(0)
    var wallTo = IntArray(0)

    private val strokeWidths = FloatArray(STROKES) { -1f }
    private val strokes = arrayOfNulls<Stroke>(STROKES)
    private var strokeNext = 0

    fun reserve(points: Int, parts: Int) {
        if (flatX.size < points) {
            val n = max(points, 48)
            flatX = FloatArray(n); flatY = FloatArray(n)
            frontX = FloatArray(n); frontY = FloatArray(n); frontZ = FloatArray(n)
            backX = FloatArray(n); backY = FloatArray(n); backZ = FloatArray(n)
            edgeX = FloatArray(n); edgeY = FloatArray(n)
            wallA = IntArray(n); wallB = IntArray(n)
            wallX = FloatArray(n); wallY = FloatArray(n); wallZ = FloatArray(n)
            wallOrder = IntArray(n)
        }
        if (start.size < parts) {
            val n = max(parts, 12)
            start = IntArray(n); count = IntArray(n); partZ = FloatArray(n)
            order = IntArray(n); wallFrom = IntArray(n); wallTo = IntArray(n)
        }
    }

    /** A round-capped, round-joined stroke of this width, kept from frame to frame. */
    fun stroke(width: Float): Stroke {
        for (i in 0 until STROKES) {
            val kept = strokes[i]
            if (kept != null && strokeWidths[i] == width) return kept
        }
        val made = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        strokes[strokeNext] = made
        strokeWidths[strokeNext] = width
        strokeNext = (strokeNext + 1) % STROKES
        return made
    }

    private companion object {
        const val STROKES = 24
    }
}

internal class StoneLook(
    val yaw: Float, val pitch: Float, val beam: Color,
    val depth: Float = 0.46f, val lit: Float = 0f,
    val solid: Boolean = false, val partDepth: FloatArray? = null, val floorY: Float? = null,
)

private object Glass {
    val FACE_TOP = Color(0xFF1D1527).copy(alpha = 0.96f)
    val FACE_FOOT = Color(0xFF07050B).copy(alpha = 0.96f)
    val SHEEN = Color(0xFF92709C).copy(alpha = 0.30f)
    val SHEEN_CLEAR = Color(0xFF92709C).copy(alpha = 0f)
    val FLOOD_CLEAR = Color(0xFF7A5200).copy(alpha = 0f)
    val FLOOD_MID = Color(0xFF926200)
    val FLOOD_EDGE = Color(0xFFE8A61E)
    val GOLD = Color(0xFFF1BF40)
    val DIM = Color(0xFFC8AAC8).copy(alpha = 0.22f)
    val FLASH = Color(0xFFFFE296)
    val SPARK = Color(0xFFFFF3C4)
}

/** Port of the mock's stone(). Sizes in px. Returns where a point of the glyph's front lies on the screen. */
internal fun DrawScope.drawStone(
    kind: StoneKind, center: Offset, heightPx: Float, pose: StonePose, look: StoneLook, scratch: StoneScratch,
): (gx: Float, gy: Float, dz: Float) -> Offset =
    drawStoneParts(StoneGlyphs.flat(kind), center, heightPx, pose, look, scratch)

/**
 * The same stone for outlines that are not a named glyph (the fader knobs move each
 * frame). [polys] holds x, y pairs, one array a part, each wound clockwise on the screen.
 */
internal fun DrawScope.drawStoneParts(
    polys: Array<FloatArray>, center: Offset, heightPx: Float, pose: StonePose, look: StoneLook, scratch: StoneScratch,
): (gx: Float, gy: Float, dz: Float) -> Offset {
    val dp = 1.dp.toPx()
    val cx = center.x
    val cy = center.y
    val r = heightPx / 2f
    val half = look.depth / 2f * pose.s
    val yaw = look.yaw * (1f - 0.5f * pose.gold) + pose.ry * GlassMath.DEG
    val pit = look.pitch + pose.rx * GlassMath.DEG
    val roll = -pose.rz * GlassMath.DEG
    val cw = cos(yaw)
    val sw = sin(yaw)
    val cp = cos(pit)
    val sp = sin(pit)
    val cr = cos(roll)
    val sr = sin(roll)
    val front = scratch.front
    front.set(cx, cy, r, cw, sw, cp, sp, cr, sr, pose, half)

    val partCount = polys.size
    var total = 0
    for (poly in polys) total += poly.size / 2
    if (total == 0) return scratch.frontAt
    scratch.reserve(total, partCount)
    val flatX = scratch.flatX
    val flatY = scratch.flatY
    val frontX = scratch.frontX
    val frontY = scratch.frontY
    val frontZ = scratch.frontZ
    val backX = scratch.backX
    val backY = scratch.backY
    val backZ = scratch.backZ
    val edgeX = scratch.edgeX
    val edgeY = scratch.edgeY
    val start = scratch.start
    val count = scratch.count
    val order = scratch.order

    // Every part: squashed and stretched, rolled, pushed out to its own depth, turned.
    var x0 = Float.MAX_VALUE
    var y0 = Float.MAX_VALUE
    var x1 = -Float.MAX_VALUE
    var y1 = -Float.MAX_VALUE
    var at = 0
    for (pi in 0 until partCount) {
        val poly = polys[pi]
        val n = poly.size / 2
        val own = pose.parts?.getOrNull(pi)
        val tall = pose.sy * (own?.get(1) ?: 1f)
        val lift = own?.get(0) ?: 0f
        val wide = 1f / sqrt(tall)
        var mid = 0f
        if (own != null) {
            for (i in 0 until n) mid += poly[2 * i]
            mid /= n
        }
        // A part may be thinner than the body: an antenna is a rod, not a plank.
        val hz = half * (look.partDepth?.getOrNull(pi) ?: 1f)
        start[pi] = at
        count[pi] = n
        order[pi] = pi
        var z = 0f
        for (i in 0 until n) {
            val x = mid + (poly[2 * i] - mid) * wide
            val y = 1f - (1f - poly[2 * i + 1]) * tall - lift
            val fx = (x * cr - y * sr) * pose.s
            val fy = (x * sr + y * cr) * pose.s
            flatX[at] = fx
            flatY[at] = fy
            val px = front.screenX(fx, hz)
            val py = front.screenY(fx, fy, hz)
            frontX[at] = px
            frontY[at] = py
            frontZ[at] = front.depth(fx, fy, hz)
            backX[at] = front.screenX(fx, -hz)
            backY[at] = front.screenY(fx, fy, -hz)
            backZ[at] = front.depth(fx, fy, -hz)
            z += frontZ[at]
            x0 = min(x0, px); x1 = max(x1, px)
            y0 = min(y0, py); y1 = max(y1, py)
            at++
        }
        scratch.partZ[pi] = z / n
    }
    // Loose parts draw far to near. The parts of one solid keep their order: sorted, they
    // swap at far turns and a leg pops over the body.
    if (!look.solid) sortByDepth(order, scratch.partZ, 0, partCount)

    val fl = GlassMath.clamp(pose.flash)
    val lit = look.lit
    val beamR = look.beam.red * 255f
    val beamG = look.beam.green * 255f
    val beamB = look.beam.blue * 255f
    // The cool key light leans toward the beam.
    val key = Color(
        red = (255f + (beamR - 255f) * 0.7f * lit).coerceIn(0f, 255f) / 255f,
        green = (214f + (beamG - 214f) * 0.7f * lit).coerceIn(0f, 255f) / 255f,
        blue = (228f + (beamB - 228f) * 0.7f * lit).coerceIn(0f, 255f) / 255f,
    )

    // Contact shadow: tighter and darker the nearer the floor.
    val floorY = look.floorY
    if (floorY != null && r > 0f) {
        val up = GlassMath.clamp(pose.y / 0.6f)
        val wd = r * (1.1f - 0.3f * up)
        val foot = Offset(cx + pose.x * r, floorY)
        scale(1f, 0.15f, foot) {
            drawCircle(
                Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.78f - 0.4f * up), Color.Transparent), foot, wd),
                wd, foot,
            )
        }
    }

    // The walls that face the eye, and the way every edge faces (the bevel reads it).
    val wallA = scratch.wallA
    val wallB = scratch.wallB
    val wallOrder = scratch.wallOrder
    var walls = 0
    for (oi in 0 until partCount) {
        val pi = order[oi]
        val s0 = start[pi]
        val n = count[pi]
        scratch.wallFrom[oi] = walls
        for (i in 0 until n) {
            val a = s0 + i
            val b = s0 + (i + 1) % n
            val ex = flatX[b] - flatX[a]
            val ey = flatY[b] - flatY[a]
            var len = sqrt(ex * ex + ey * ey)
            if (!(len > 0f)) len = 1f
            val nx = ey / len
            val ny = -ex / len
            val z1 = -nx * sw
            val wx = nx * cw
            val wy = ny * cp - z1 * sp
            val wz = ny * sp + z1 * cp
            edgeX[a] = wx
            edgeY[a] = wy
            if (wz > 0.02f) {
                wallA[walls] = a
                wallB[walls] = b
                scratch.wallX[walls] = wx
                scratch.wallY[walls] = wy
                scratch.wallZ[walls] = (frontZ[a] + frontZ[b] + backZ[b] + backZ[a]) / 4f
                wallOrder[walls] = walls
                walls++
            }
        }
        scratch.wallTo[oi] = walls
    }
    val wallStroke = scratch.stroke(0.6f * dp)
    // One solid: all its walls, far to near, and only then the faces.
    if (look.solid) paintWalls(scratch, 0, walls, fl, lit, beamR, beamG, beamB, wallStroke)

    val faceBrush = Brush.verticalGradient(0f to Glass.FACE_TOP, 1f to Glass.FACE_FOOT, startY = y0, endY = y1 + 0.01f)
    // The sheen: one soft band across the face, sliding as the stone turns.
    val band = (0.34f - (yaw - 0.36f) * 0.45f).coerceIn(0.2f, 0.8f)
    val sheen = Brush.linearGradient(
        0f to Glass.SHEEN_CLEAR, band - 0.18f to Glass.SHEEN_CLEAR, band to Glass.SHEEN,
        band + 0.16f to Glass.SHEEN_CLEAR, 1f to Glass.SHEEN_CLEAR,
        start = Offset(x0, y0), end = Offset(x1, y1 + 0.01f),
    )
    // Hover or a held finger: gold floods in from the right.
    val flood = if (pose.gold > 0.01f) {
        Brush.linearGradient(
            0f to Glass.FLOOD_CLEAR, 0.18f to Glass.FLOOD_CLEAR,
            0.68f to Glass.FLOOD_MID.copy(alpha = GlassMath.clamp(0.8f * pose.gold)),
            1f to Glass.FLOOD_EDGE.copy(alpha = GlassMath.clamp(0.92f * pose.gold)),
            start = Offset(x0, 0f), end = Offset(x1 + 0.01f, 0f),
        )
    } else null
    val pad = 2f * dp
    val washAt = Offset(x0 - pad, y0 - pad)
    val washSize = Size(x1 - x0 + 2f * pad, y1 - y0 + 2f * pad)

    val lw = max(dp, heightPx * 0.02f)
    val outline = scratch.outline
    for (oi in 0 until partCount) {
        val pi = order[oi]
        val s0 = start[pi]
        val n = count[pi]
        if (!look.solid) {
            paintWalls(scratch, scratch.wallFrom[oi], scratch.wallTo[oi], fl, lit, beamR, beamG, beamB, wallStroke)
        }
        outline.rewind()
        for (i in 0 until n) {
            if (i == 0) outline.moveTo(frontX[s0], frontY[s0]) else outline.lineTo(frontX[s0 + i], frontY[s0 + i])
        }
        outline.close()
        drawPath(outline, faceBrush)
        clipPath(outline) {
            drawRect(sheen, washAt, washSize)
            if (flood != null) drawRect(flood, washAt, washSize)
        }

        // The bevel: gold low-right, the cool key light up-left.
        for (i in 0 until n) {
            val a = s0 + i
            val b = s0 + (i + 1) % n
            val lr = (edgeX[a] + edgeY[a]) * 0.7071f
            val from = Offset(frontX[a], frontY[a])
            val to = Offset(frontX[b], frontY[b])
            if (lr > 0.12f) {
                // The gold comes from below: it gathers toward the foot of an edge.
                val ga = min(1f, 0.52f + 0.4f * lr + fl)
                drawLine(
                    Brush.verticalGradient(
                        0f to Glass.GOLD.copy(alpha = min(1f, 0.14f + fl)),
                        0.5f to Glass.GOLD.copy(alpha = ga * 0.62f),
                        1f to Glass.GOLD.copy(alpha = ga),
                        startY = y0, endY = y1 + 0.01f,
                    ),
                    from, to, lw, cap = StrokeCap.Round,
                )
            } else {
                val ink = if (lr < -0.12f) key.copy(alpha = min(1f, 0.3f - 0.25f * lr)) else Glass.DIM
                drawLine(ink, from, to, lw, cap = StrokeCap.Round)
            }
        }
        if (fl > 0.02f) {
            val width = lw * 1.2f
            val blur = 10f * dp * fl
            for (g in 0 until GlassMath.GLOW_LAYERS) {
                drawPath(
                    outline, Glass.GOLD.copy(alpha = fl * GlassMath.glowAlpha(width, blur, g)),
                    style = Stroke(GlassMath.glowWidth(width, blur, g), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            drawPath(outline, Glass.FLASH.copy(alpha = fl), style = scratch.stroke(width))
        }
        // The glint that travels the bevel on a press.
        if (pose.live > 0f && stretchOf(scratch.trace, frontX, frontY, s0, n, pose.phase - 0.1f, pose.phase + 0.1f)) {
            val width = lw * 1.9f
            val blur = 12f * dp
            for (g in 0 until GlassMath.GLOW_LAYERS) {
                drawPath(
                    scratch.trace, Glass.GOLD.copy(alpha = GlassMath.glowAlpha(width, blur, g)),
                    style = scratch.stroke(GlassMath.glowWidth(width, blur, g)),
                )
            }
            drawPath(scratch.trace, Glass.SPARK, style = scratch.stroke(width))
        }
    }
    return scratch.frontAt
}

/**
 * Walls, far to near. A wall's colour is where it faces: left is the pink rim, up is
 * violet plus the beam, right (when it turns that way) is the gold kicker at its foot.
 * The rim light is a strip, so the pink sits on the wall's upper part and lets go fast.
 */
private fun DrawScope.paintWalls(
    scratch: StoneScratch, from: Int, to: Int, fl: Float, lit: Float,
    beamR: Float, beamG: Float, beamB: Float, stroke: Stroke,
) {
    val order = scratch.wallOrder
    sortByDepth(order, scratch.wallZ, from, to)
    val quad = scratch.quad
    for (k in from until to) {
        val w = order[k]
        val wx = scratch.wallX[w]
        val wy = scratch.wallY[w]
        val left = max(0f, -wx)
        val top = max(0f, -wy)
        val right = max(0f, wx)
        val dark = right + max(0f, wy)
        val lean = (top * 0.5f + left * 0.1f) * lit
        val a = scratch.wallA[w]
        val b = scratch.wallB[w]
        val ya = scratch.frontY[a]
        val yb = scratch.frontY[b]
        val yc = scratch.backY[b]
        val yd = scratch.backY[a]
        quad.rewind()
        quad.moveTo(scratch.frontX[a], ya)
        quad.lineTo(scratch.frontX[b], yb)
        quad.lineTo(scratch.backX[b], yc)
        quad.lineTo(scratch.backX[a], yd)
        quad.close()
        val brush = Brush.verticalGradient(
            0f to wallInk(1f, left, top, right, dark, fl, lean, beamR, beamG, beamB),
            0.36f to wallInk(0.88f, left, top, right, dark, fl, lean, beamR, beamG, beamB),
            0.56f to wallInk(0.2f, left, top, right, dark, fl, lean, beamR, beamG, beamB),
            1f to wallInk(0.06f, left, top, right, dark, fl, lean, beamR, beamG, beamB),
            startY = min(min(ya, yb), min(yc, yd)), endY = max(max(ya, yb), max(yc, yd)) + 0.01f,
        )
        drawPath(quad, brush)
        drawPath(quad, brush, style = stroke)
    }
}

/** A wall's colour at one height: [pink] is how much of the rim light reaches it there. */
private fun wallInk(
    pink: Float, left: Float, top: Float, right: Float, dark: Float, fl: Float, lean: Float,
    beamR: Float, beamG: Float, beamB: Float,
): Color {
    val kick = right * (1f - pink)
    return Color(
        red = (11f + left * (40f + 200f * pink) + top * 58f + dark * 30f + fl * 60f + lean * beamR + kick * 150f)
            .coerceIn(0f, 255f) / 255f,
        green = (8f + left * (28f + 148f * pink) + top * 44f + dark * 20f + fl * 44f + lean * beamG + kick * 100f)
            .coerceIn(0f, 255f) / 255f,
        blue = (16f + left * (46f + 154f * pink) + top * 84f + dark * 4f + lean * beamB + kick * 14f)
            .coerceIn(0f, 255f) / 255f,
    )
}

/** Orders idx[from until to] by [key], smallest first; equal keys keep their order. */
private fun sortByDepth(idx: IntArray, key: FloatArray, from: Int, to: Int) {
    for (i in from + 1 until to) {
        val moved = idx[i]
        val z = key[moved]
        var j = i - 1
        while (j >= from && key[idx[j]] > z) {
            idx[j + 1] = idx[j]
            j--
        }
        idx[j + 1] = moved
    }
}

/**
 * The stretch of a closed outline between fractions [a]..[b] of its length, written into
 * [into]. The outline is the [n] points from [first]. False when there is nothing to draw.
 */
private fun stretchOf(into: Path, xs: FloatArray, ys: FloatArray, first: Int, n: Int, a: Float, b: Float): Boolean {
    val lo = GlassMath.clamp(a)
    val hi = GlassMath.clamp(b)
    if (hi <= lo) return false
    var whole = 0f
    for (i in 0 until n) {
        val p = first + i
        val q = first + (i + 1) % n
        val ex = xs[q] - xs[p]
        val ey = ys[q] - ys[p]
        whole += sqrt(ex * ex + ey * ey)
    }
    val d0 = lo * whole
    val d1 = hi * whole
    var run = 0f
    var started = false
    into.rewind()
    for (i in 0 until n) {
        val p = first + i
        val q = first + (i + 1) % n
        val ex = xs[q] - xs[p]
        val ey = ys[q] - ys[p]
        val len = sqrt(ex * ex + ey * ey)
        val before = run
        run += len
        if (run < d0 || before > d1 || len == 0f) continue
        val f0 = max(0f, (d0 - before) / len)
        val f1 = min(1f, (d1 - before) / len)
        if (!started) {
            into.moveTo(xs[p] + ex * f0, ys[p] + ey * f0)
            started = true
        }
        into.lineTo(xs[p] + ex * f1, ys[p] + ey * f1)
    }
    return started
}
