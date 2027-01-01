package dev.phosphor.mobil3.ui

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// ── The bar's geometry as plain numbers, in dp: where the plate's edges run, where each key
//    is drawn, and how much glass around it answers a finger. One source for the layout, the
//    drawing and the tests. (0, 0) is the plate's own top-left corner. ──

internal enum class BarProfile { Upright, Sideways }

internal class BarBox(val x: Float, val y: Float, val w: Float, val h: Float) {
    val right: Float get() = x + w
    val bottom: Float get() = y + h
    val cx: Float get() = x + w / 2f
    val cy: Float get() = y + h / 2f
    fun contains(px: Float, py: Float): Boolean = px >= x && px < right && py >= y && py < bottom
    fun overlaps(o: BarBox): Boolean = x < o.right && o.x < right && y < o.bottom && o.y < bottom
}

internal class BarPlan(
    val profile: BarProfile,
    val width: Float,
    val height: Float,
    /** The plate's outline, clockwise from the low end of its top-left cut: x0, y0, x1, y1, … */
    val outline: FloatArray,
    /** How many of the outline's first points make the top edge. */
    val topCount: Int,
    private val drawn: Array<BarBox?>,
    private val touched: Array<BarBox?>,
    private val stones: FloatArray,
    /** The line the transport stones stand on. */
    val floorY: Float,
    /** How much larger than a 30 dp glyph a door key's picture is drawn. */
    val doorScale: Float,
    /** The title and the seek wire answer a finger as one strip. Null when the bar has neither. */
    val strip: BarBox?,
    /** Where the title is drawn inside the strip. */
    val title: BarBox?,
    /** The time's own key, on the title's line and left of it. Null when it is off or has no room. */
    val time: BarBox?,
    val wireX0: Float,
    val wireX1: Float,
    val wireY: Float,
    /** Upright only: the empty place a thumb starts its swipe up from. */
    val quiet: BarBox?,
) {
    /** The same outline moved in by the bevel's width. */
    val inner: FloatArray = BarLayout.inset(outline, BarLayout.BEVEL)

    private val topRuns = FloatArray(max(0, topCount - 1)) { i ->
        hypot(outline[2 * i + 2] - outline[2 * i], outline[2 * i + 3] - outline[2 * i + 1])
    }

    /** The length of the top edge, the wire a tap runs out along. */
    val topLength: Float = topRuns.sum()

    /** Where a seat's key is drawn, or null when the bar does not show it. */
    fun key(seat: BarSeat): BarBox? = drawn[seat.ordinal]

    /** The glass that answers a finger for a seat: never smaller than the drawn key. */
    fun touch(seat: BarSeat): BarBox? = touched[seat.ordinal]

    fun stoneHeight(seat: BarSeat): Float = stones[seat.ordinal]

    fun stoneCenterY(seat: BarSeat): Float = floorY - stones[seat.ordinal] / 2f

    /**
     * A tap in the strip, [yInStrip] dp below its top: is it on the title's words rather than
     * on the wire? The line between them runs a little under the title.
     */
    fun stripTapIsTitle(yInStrip: Float): Boolean {
        val s = strip ?: return false
        val t = title ?: return false
        return yInStrip < t.bottom + BarLayout.TITLE_SKIRT - s.y
    }

    /** A tap on the strip, both ways from its top-left corner: is it on the time's key? */
    fun stripTapIsTime(xInStrip: Float, yInStrip: Float): Boolean {
        val s = strip ?: return false
        val k = time ?: return false
        return stripTapIsTitle(yInStrip) && s.x + xInStrip < k.right + BarLayout.TIME_GAP / 2f
    }

    /** The seat under a finger, or null. */
    fun seatAt(x: Float, y: Float): BarSeat? =
        BarSeat.entries.firstOrNull { touched[it.ordinal]?.contains(x, y) == true }

    /** The point [d] dp along the top edge from its left end, as x (NaN once past either end). */
    fun topX(d: Float): Float = along(d, 0)

    fun topY(d: Float): Float = along(d, 1)

    private fun along(d: Float, axis: Int): Float {
        if (d < 0f || d > topLength + 0.001f || topRuns.isEmpty()) return Float.NaN
        var left = d
        for (i in topRuns.indices) {
            val run = topRuns[i]
            if (left <= run) {
                val f = if (run <= 0f) 0f else left / run
                val a = outline[2 * i + axis]
                return a + (outline[2 * i + 2 + axis] - a) * f
            }
            left -= run
        }
        return outline[2 * (topCount - 1) + axis]
    }

    /** How far along the top edge the point above (or below) [x] lies. */
    fun topDistanceAt(x: Float): Float {
        var d = 0f
        for (i in topRuns.indices) {
            val x0 = outline[2 * i]
            val x1 = outline[2 * i + 2]
            if (x <= x1) return d + topRuns[i] * ((x - x0) / max(1e-6f, x1 - x0)).coerceIn(0f, 1f)
            d += topRuns[i]
        }
        return d
    }
}

internal object BarLayout {
    /** A key's drawn box. */
    const val KEY = 46f

    /** No finger target on the bar is smaller than this in either direction. */
    const val MIN_TOUCH = 44f

    /** The width of the plate's cut edge. */
    const val BEVEL = 3.6f

    // The title's words and the wire are the same sizes in both profiles.
    const val TITLE_H = 16f
    const val TITLE_SP = 11f
    const val TITLE_TOP = 4f
    const val TITLE_SKIRT = 3f
    const val WIRE_DROP = 28f
    const val STRIP_H = 38f
    const val STRIP_TOUCH = 44f
    /** The glass between the time's key and the title. */
    const val TIME_GAP = 6f

    /** The time's key never leaves the title less than this. */
    const val TITLE_MIN_W = 96f

    /** Half the seek thumb: how far SliderGeometry's track starts inside its lane. */
    const val LANE_INSET = SliderGeometry.THUMB_DP / 2f

    /**
     * The bar stands on the glass's bottom edge (Ben, 2027-01-01: "floating on nothing rather than
     * being on the bottom of the screen"; then "please still show the edge/frame, just please ensure
     * there is not a gap there"). [SEAT] is the plate under its keys there. [FOOT_CUT] is the cut of its
     * two low corners: the phone's round ones would eat square ones, and the frame with them.
     */
    const val SEAT = 5f
    const val FOOT_CUT = 16f

    // Sideways: two shoulders for the keys and a low middle for the title and the wire. The middle
    // is filled from the foot of one slope to the foot of the other, as the upright strip fills its
    // plate (Ben, 2027-01-01: "the box ... doesn't really extend to the edges of where it looks
    // like it should vs the vertical player").
    const val SIDE_H = 74f
    const val SIDE_CUT = 10f
    const val SIDE_SHOULDER = 178f
    const val SIDE_SLANT = 34f
    const val SIDE_MIN_W = 560f
    const val SIDE_DOOR_SCALE = 1.27f

    // How far each key's middle stands from its own end of the plate. The ends match: the first
    // glyph's ink and the last one's stand 23 to 24 dp from the glass's edge, and the two inner
    // ones about as far from their slopes. The tower stands a little in, because its waves reach
    // out to its left. Measured on the drawn bar (Ben, 2027-01-01: "the spacing to the left and
    // right of the buttons on both sides doesn't quite line up with each other").
    const val SIDE_OUTER = 39f
    const val SIDE_MIDDLE = 97f
    const val SIDE_INNER = 155f
    const val SIDE_TOWER = 92f
    const val SIDE_TOWER_W = 50f

    // Upright: the strip on top, one row of keys under it. The strip starts at the plate's
    // top edge, so the title has about the air over it that it has in the sideways notch.
    const val UP_CUT = 14f
    const val UP_STRIP_TOP = 0f

    // Upright the plate's cut corners come down beside the title's line, so its two keys stand in
    // past the bevel's mitres and a little lower and shorter than sideways (Ben, 2027-01-01, on the
    // upright box: "maybe a pixel down and a pixel smaller, slightly over the bounds of the box").
    const val UP_STRIP_INSET = 16f
    const val UP_TITLE_TOP = 5f
    const val UP_TITLE_H = 15f
    const val UP_KEYS_TOP = 44f
    const val UP_UNDER = 8f
    const val UP_MIN_W = 316f
    /** The glass between the faders' key and the plate's right edge, upright. */
    const val UP_TRAIL = 1.8f
    const val UP_DOOR_SCALE = 1.2f
    const val QUIET_W = 38f
    const val QUIET_MIN_W = 16f
    /** The glass kept clear between the swipe-up mark's place and the key on either side of it. */
    const val QUIET_GAP = 7f

    /** How much of a transport stone shows while its source gives it nothing to do. */
    const val IDLE_STONE_ALPHA = 0.3f

    /** A wide chrome too narrow for two shoulders and a middle wears the upright bar. */
    fun profileFor(landscape: Boolean, widthDp: Float): BarProfile =
        if (landscape && widthDp >= SIDE_MIN_W) BarProfile.Sideways else BarProfile.Upright

    /**
     * The bar for a plate [widthDp] wide. The three doors are always there. So are the three
     * transport stones: one the source cannot serve is drawn dim in its own seat.
     */
    fun plan(
        profile: BarProfile,
        widthDp: Float,
        prev: Boolean,
        play: Boolean,
        next: Boolean,
        strip: Boolean,
        /** How wide the time's key is now, and how wide at its smallest. Nothing: no such key. */
        time: Float = 0f,
        timeBrief: Float = time,
    ): BarPlan =
        if (profile == BarProfile.Sideways) sideways(widthDp, prev, play, next, strip, time, timeBrief)
        else upright(widthDp, prev, play, next, strip, time, timeBrief)

    /** [outline] with its foot at [foot] instead of the plate's own height: the last four points ride on it. */
    fun stood(outline: FloatArray, foot: Float): FloatArray = outline.copyOf().also {
        val n = it.size
        it[n - 7] = foot - FOOT_CUT
        it[n - 5] = foot
        it[n - 3] = foot
        it[n - 1] = foot - FOOT_CUT
    }

    /** The time's key at the head of a line [room] wide: as asked, or its small self, or none. */
    private fun timeWidth(room: Float, asked: Float, brief: Float): Float = when {
        asked <= 0f -> 0f
        room - asked - TIME_GAP >= TITLE_MIN_W -> asked
        room - brief - TIME_GAP >= TITLE_MIN_W -> brief
        else -> 0f
    }

    private fun sideways(
        w: Float, prev: Boolean, play: Boolean, next: Boolean, strip: Boolean, time: Float, timeBrief: Float,
    ): BarPlan {
        val h = SIDE_H
        val base = h + SEAT
        val low = h - STRIP_H
        val a = SIDE_SHOULDER
        val b = a + SIDE_SLANT
        val ky = (h - KEY) / 2f
        val drawn = arrayOfNulls<BarBox>(BarSeat.entries.size)
        val touched = arrayOfNulls<BarBox>(BarSeat.entries.size)
        fun seat(s: BarSeat, show: Boolean, middle: Float, kw: Float, t0: Float, t1: Float) {
            if (!show) return
            drawn[s.ordinal] = BarBox(middle - kw / 2f, ky, kw, KEY)
            touched[s.ordinal] = BarBox(t0, 0f, t1 - t0, base)
        }
        val near = (SIDE_OUTER + SIDE_MIDDLE) / 2f
        val far = (SIDE_MIDDLE + SIDE_INNER) / 2f
        seat(BarSeat.Prev, prev, SIDE_OUTER, KEY, 0f, near)
        seat(BarSeat.Play, play, SIDE_MIDDLE, KEY, near, far)
        seat(BarSeat.Next, next, SIDE_INNER, KEY, far, a)
        seat(BarSeat.Tv, true, w - SIDE_INNER, KEY, w - a, w - far)
        seat(BarSeat.Tower, true, w - SIDE_TOWER, SIDE_TOWER_W, w - far, w - near + 3f)
        seat(BarSeat.Faders, true, w - SIDE_OUTER, KEY, w - near + 3f, w)
        val x0 = b
        val x1 = w - b
        val timeW = if (strip) timeWidth(x1 - x0, time, timeBrief) else 0f
        val titleX = if (timeW > 0f) x0 + timeW + TIME_GAP else x0
        return BarPlan(
            profile = BarProfile.Sideways,
            width = w,
            height = base,
            outline = floatArrayOf(
                0f, SIDE_CUT, SIDE_CUT, 0f, a, 0f, b, low, w - b, low, w - a, 0f,
                w - SIDE_CUT, 0f, w, SIDE_CUT,
                w, base - FOOT_CUT, w - FOOT_CUT, base, FOOT_CUT, base, 0f, base - FOOT_CUT,
            ),
            topCount = 8,
            drawn = drawn,
            touched = touched,
            stones = floatArrayOf(30f, 38f, 30f, 0f, 0f, 0f),
            floorY = ky + KEY / 2f + 38f / 2f,
            doorScale = SIDE_DOOR_SCALE,
            // The strip reaches up into the notch between the shoulders: slim to look at, 44 to
            // touch. It is the seek lane, so its inset track ends exactly on the wire's ends.
            strip = if (strip) BarBox(x0 - LANE_INSET, h - STRIP_TOUCH, x1 - x0 + 2f * LANE_INSET, STRIP_TOUCH) else null,
            title = if (strip) BarBox(titleX, low + TITLE_TOP, x1 - titleX, TITLE_H) else null,
            time = if (timeW > 0f) BarBox(x0, low + TITLE_TOP, timeW, TITLE_H) else null,
            wireX0 = x0,
            wireX1 = x1,
            wireY = low + WIRE_DROP,
            quiet = null,
        )
    }

    private fun upright(
        w: Float, prev: Boolean, play: Boolean, next: Boolean, strip: Boolean, time: Float, timeBrief: Float,
    ): BarPlan {
        // Narrower than any phone this was drawn for: the row squeezes rather than spills.
        val k = min(1f, w / UP_MIN_W)
        val top = if (strip) UP_KEYS_TOP else UP_UNDER
        val h = top + KEY + UP_UNDER + SEAT
        val touchTop = if (strip) top else 0f
        val touchH = h - touchTop
        val drawn = arrayOfNulls<BarBox>(BarSeat.entries.size)
        val touched = arrayOfNulls<BarBox>(BarSeat.entries.size)
        fun seat(s: BarSeat, show: Boolean, x: Float, kw: Float, t0: Float, t1: Float) {
            if (!show) return
            drawn[s.ordinal] = BarBox(x, top, kw, KEY)
            touched[s.ordinal] = BarBox(t0, touchTop, t1 - t0, touchH)
        }
        val nextRight = 255f * k
        // The faders' ink stands as far from the plate's right edge as the TV's does from its left,
        // measured on the drawn bar: the TV's ink begins 4.3 dp inside its key, the faders' ends 6.8 dp
        // inside theirs. Their key stood 11 dp from the edge, and their ink 8.5 dp further from it than
        // the TV's from the other (Ben, 2026-12-07: "the spacing on the left seems a bit narrow compared
        // to the right ... move the settings a bit closer to match").
        val trail = UP_TRAIL
        val fadersX = max(w - (KEY + trail) * k, nextRight + 4f * k)
        val fadersTouch = max(fadersX - 4f * k, 257f * k)
        seat(BarSeat.Tv, true, 5f * k, KEY * k, 0f, 53.5f * k)
        seat(BarSeat.Tower, true, 56f * k, 48f * k, 53.5f * k, 106.5f * k)
        seat(BarSeat.Prev, prev, 109f * k, KEY * k, 106.5f * k, 157f * k)
        seat(BarSeat.Play, play, 159f * k, KEY * k, 157f * k, 207f * k)
        seat(BarSeat.Next, next, 209f * k, KEY * k, 207f * k, 257f * k)
        seat(BarSeat.Faders, true, fadersX, KEY * k, fadersTouch, w)
        // The swipe-up mark stands midway between the Next key and the faders' key. The two keys
        // are one width and each picture is centred in its key, so that is midway between the
        // pictures (Ben, 2026-12-08: "isn't in the center of the next button and the settings icon").
        val room = fadersX - QUIET_GAP - (nextRight + QUIET_GAP)
        val quiet = if (room < QUIET_MIN_W) null else {
            val qw = min(QUIET_W, room)
            BarBox(nextRight + QUIET_GAP + (room - qw) / 2f, top + 3f, qw, 40f)
        }
        val x0 = UP_STRIP_INSET
        val x1 = w - UP_STRIP_INSET
        val timeW = if (strip) timeWidth(x1 - x0, time, timeBrief) else 0f
        val titleX = if (timeW > 0f) x0 + timeW + TIME_GAP else x0
        return BarPlan(
            profile = BarProfile.Upright,
            width = w,
            height = h,
            outline = floatArrayOf(
                0f, UP_CUT, UP_CUT, 0f, w - UP_CUT, 0f, w, UP_CUT,
                w, h - FOOT_CUT, w - FOOT_CUT, h, FOOT_CUT, h, 0f, h - FOOT_CUT,
            ),
            topCount = 4,
            drawn = drawn,
            touched = touched,
            stones = floatArrayOf(30f, 40f, 30f, 0f, 0f, 0f),
            floorY = top + KEY / 2f + 40f / 2f,
            doorScale = UP_DOOR_SCALE,
            strip = if (strip) BarBox(x0 - LANE_INSET, 0f, x1 - x0 + 2f * LANE_INSET, STRIP_TOUCH) else null,
            title = if (strip) BarBox(titleX, UP_STRIP_TOP + UP_TITLE_TOP, x1 - titleX, UP_TITLE_H) else null,
            time = if (timeW > 0f) BarBox(x0, UP_STRIP_TOP + UP_TITLE_TOP, timeW, UP_TITLE_H) else null,
            wireX0 = x0,
            wireX1 = x1,
            wireY = UP_STRIP_TOP + WIRE_DROP,
            quiet = quiet,
        )
    }

    /** A clockwise outline moved in by [d], corners mitred. */
    fun inset(outline: FloatArray, d: Float): FloatArray {
        val n = outline.size / 2
        val out = FloatArray(outline.size)
        for (i in 0 until n) {
            val p = (i + n - 1) % n
            val q = (i + 1) % n
            val x = outline[2 * i]
            val y = outline[2 * i + 1]
            var ax = x - outline[2 * p]
            var ay = y - outline[2 * p + 1]
            var bx = outline[2 * q] - x
            var by = outline[2 * q + 1] - y
            val la = hypot(ax, ay)
            val lb = hypot(bx, by)
            ax /= la
            ay /= la
            bx /= lb
            by /= lb
            val s = d / (1f + ax * bx + ay * by)
            out[2 * i] = x + (-ay - by) * s
            out[2 * i + 1] = y + (ax + bx) * s
        }
        return out
    }
}
