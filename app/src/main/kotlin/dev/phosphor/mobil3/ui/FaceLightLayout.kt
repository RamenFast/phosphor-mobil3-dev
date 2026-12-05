package dev.phosphor.mobil3.ui

import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// ── The FACE & LIGHT room as plain numbers, in dp: where every key is drawn and where a finger
//    may land for it. One source for the drawing, the taps and the tests. (0, 0) is the pane's
//    own top-left corner. ──

internal enum class RoomKey { Face, FaceDie, Ban, Light, LightDie, Slot, Count, Sv, Hue, CycleSwitch, Timer, Track, Leg }

/** One pressable thing: where it is drawn and where a finger may land for it. dp, pane space. */
internal class RoomCell(val key: RoomKey, val index: Int, val box: BarBox, val touch: BarBox)

/** A word that is not a key. x is its left edge, or its right edge when [end] is true; y is its baseline. */
internal class RoomLabel(val text: String, val x: Float, val baseline: Float, val end: Boolean = false)

internal class FaceLightPlan(
    val wide: Boolean,
    val width: Float,
    val height: Float,
    val cells: List<RoomCell>,
    val labels: List<RoomLabel>,
) {
    /** The cell, or an IllegalArgumentException. */
    fun cell(key: RoomKey, index: Int = 0): RoomCell =
        requireNotNull(cells.firstOrNull { it.key == key && it.index == index }) { "no cell $key $index" }

    /** The cell whose touch box holds the point. */
    fun at(x: Float, y: Float): RoomCell? = cells.firstOrNull { it.touch.contains(x, y) }
}

internal object FaceLightLayout {
    /** The mock's x0 - X. */
    const val PAD = 14f

    /** The room's name and its value sit on this line. */
    const val HEAD_BASELINE = 24f

    /** The CYCLE row ends at 368; 14 under it. */
    const val UPRIGHT_HEIGHT = 382f
    const val WIDE_HEIGHT = 282f
    const val MIN_TOUCH = 44f

    /** The sideways face column at the sideways pane's drawn width. */
    const val WIDE_FACE_W = 66f
    const val WIDE_DRAWN_W = 390f

    /** Narrower than this the LEG rule has no rail; the caller never asks for less. */
    const val UPRIGHT_MIN_W = 316f

    /** Narrower than this the slots meet the count keys. */
    const val WIDE_MIN_W = 372f

    /** Nothing grows above this line. */
    private const val HEAD_LINE = 30f
    private const val GAP = 6f
    private const val EPS = 0.001f
    private const val LEG_RAIL_LEFT = 26f
    private const val LEG_RAIL_TRAIL = 40f
    private const val LEG_MIN = 0.1f
    private const val LEG_MAX = 60f
    private const val LEG_RANGE = 600f

    private class Drawn(val key: RoomKey, val index: Int, val box: BarBox)

    /** The mock's tvLayout with X = 0, Y = 0, Wd = [width]. [wide] is the sideways form. */
    fun plan(width: Float, wide: Boolean): FaceLightPlan {
        val drawn = ArrayList<Drawn>(28)
        val labels = ArrayList<RoomLabel>(5)
        fun add(key: RoomKey, index: Int, x: Float, y: Float, w: Float, h: Float) {
            drawn.add(Drawn(key, index, BarBox(x, y, w, h)))
        }
        val x0 = PAD
        if (!wide) {
            val iw = width - 2f * PAD
            val fw = (iw - 30f) / 6f
            val cw = (iw - 24f) / 5f
            labels.add(RoomLabel("FACE", x0, 47f))
            add(RoomKey.Ban, 0, x0 + iw - 118f, 34f, 118f, 18f)
            for (i in 0 until 6) {
                val x = x0 + i * (fw + GAP)
                if (i < 5) add(RoomKey.Face, i, x, 58f, fw, 44f) else add(RoomKey.FaceDie, 0, x, 58f, fw, 44f)
            }
            labels.add(RoomLabel("COLOR", x0, 133f))
            for (i in 0 until 10) {
                val x = x0 + (i % 5) * (cw + GAP)
                val y = 140f + (i / 5) * 34f
                if (i < 9) add(RoomKey.Light, i, x, y, cw, 28f) else add(RoomKey.LightDie, 0, x, y, cw, 28f)
            }
            labels.add(RoomLabel("CUSTOM", x0, 230f))
            labels.add(RoomLabel("colors", x0 + iw - 102f, 230f, end = true))
            for (i in 0 until 3) add(RoomKey.Slot, i, x0 + 62f + i * 36f, 212f, 30f, 28f)
            for (i in 0 until 3) add(RoomKey.Count, i + 1, x0 + iw - 96f + i * 32f, 215f, 32f, 22f)
            add(RoomKey.Sv, 0, x0, 248f, iw, 68f)
            add(RoomKey.Hue, 0, x0, 322f, iw, 12f)
            labels.add(RoomLabel("CYCLE", x0, 361f))
            // The switch stands right of the word and left of TIMER (Ben, 2026-12-05).
            add(RoomKey.CycleSwitch, 0, x0 + 36f, 346f, 22f, 22f)
            add(RoomKey.Timer, 0, x0 + 62f, 346f, 50f, 22f)
            add(RoomKey.Track, 0, x0 + 112f, 346f, 50f, 22f)
            add(RoomKey.Leg, 0, x0 + 176f, 346f, iw - 176f, 22f)
        } else {
            val fw = WIDE_FACE_W + max(0f, width - WIDE_DRAWN_W) * 0.25f
            val rx = x0 + fw + PAD
            val rw = width - 2f * PAD - fw - PAD
            val cw = (rw - 24f) / 5f
            for (i in 0 until 6) {
                val y = 36f + i * 35f
                if (i < 5) add(RoomKey.Face, i, x0, y, fw, 30f) else add(RoomKey.FaceDie, 0, x0, y, fw, 30f)
            }
            add(RoomKey.Ban, 0, x0, 248f, fw, 18f)
            for (i in 0 until 10) {
                val x = rx + (i % 5) * (cw + GAP)
                val y = 36f + (i / 5) * 31f
                if (i < 9) add(RoomKey.Light, i, x, y, cw, 26f) else add(RoomKey.LightDie, 0, x, y, cw, 26f)
            }
            labels.add(RoomLabel("CUSTOM", rx, 120f))
            for (i in 0 until 3) add(RoomKey.Slot, i, rx + 62f + i * 36f, 102f, 30f, 28f)
            for (i in 0 until 3) add(RoomKey.Count, i + 1, rx + rw - 96f + i * 32f, 105f, 32f, 22f)
            add(RoomKey.Sv, 0, rx, 138f, rw, 60f)
            add(RoomKey.Hue, 0, rx, 203f, rw, 11f)
            labels.add(RoomLabel("CYCLE", rx, 239f))
            add(RoomKey.CycleSwitch, 0, rx + 36f, 224f, 22f, 22f)
            add(RoomKey.Timer, 0, rx + 62f, 224f, 50f, 22f)
            add(RoomKey.Track, 0, rx + 112f, 224f, 50f, 22f)
            add(RoomKey.Leg, 0, rx + 176f, 224f, rw - 176f, 22f)
        }
        val height = if (wide) WIDE_HEIGHT else UPRIGHT_HEIGHT
        val cells = drawn.map { RoomCell(it.key, it.index, it.box, touchOf(it, drawn, width, height)) }
        return FaceLightPlan(wide, width, height, cells, labels)
    }

    /** How far a side of a box of this extent must grow, at most, to reach [MIN_TOUCH]. */
    private fun need(extent: Float): Float = max(0f, (MIN_TOUCH - extent) / 2f)

    /**
     * The drawn box grown so a finger can land on it, never onto a neighbour. A side grows by
     * min(need, free / 2): free is the run to the nearest drawn box in that direction, or to the
     * pane's edge, or to the head line going up. A box counts as a neighbour when its span on
     * the other axis, widened by its own need, meets this box's span widened by this box's need,
     * so two boxes always agree on whether they share a gap. The colour square does not grow.
     */
    private fun touchOf(me: Drawn, all: List<Drawn>, width: Float, height: Float): BarBox {
        val b = me.box
        if (me.key == RoomKey.Sv) return b
        val nx = need(b.w)
        val ny = need(b.h)
        var left = b.x
        var right = width - b.right
        var up = max(0f, b.y - HEAD_LINE)
        var down = height - b.bottom
        for (o in all) {
            if (o === me) continue
            val ob = o.box
            val onx = need(ob.w)
            val ony = need(ob.h)
            val sharesRows = ob.y - ony < b.bottom + ny && ob.bottom + ony > b.y - ny
            val sharesCols = ob.x - onx < b.right + nx && ob.right + onx > b.x - nx
            if (sharesRows) {
                if (ob.right <= b.x + EPS) left = min(left, b.x - ob.right)
                if (ob.x >= b.right - EPS) right = min(right, ob.x - b.right)
            }
            if (sharesCols) {
                if (ob.bottom <= b.y + EPS) up = min(up, b.y - ob.bottom)
                if (ob.y >= b.bottom - EPS) down = min(down, ob.y - b.bottom)
            }
        }
        val gl = min(nx, max(0f, left) / 2f)
        val gr = min(nx, max(0f, right) / 2f)
        val gu = min(ny, max(0f, up) / 2f)
        val gd = min(ny, max(0f, down) / 2f)
        return BarBox(b.x - gl, b.y - gu, b.w + gl + gr, b.h + gu + gd)
    }

    /** ln(seconds / 0.1) / ln(600), clamped to 0..1. */
    fun legToU(seconds: Float): Float =
        if (!(seconds > LEG_MIN)) 0f else (ln(seconds / LEG_MIN) / ln(LEG_RANGE)).coerceIn(0f, 1f)

    /** 0.1 * 600^u rounded to one decimal, inside 0.1..60. */
    fun uToLeg(u: Float): Float {
        val raw = LEG_MIN * LEG_RANGE.pow(u)
        return (floor(raw * 10f + 0.5f) / 10f).coerceIn(LEG_MIN, LEG_MAX)
    }

    /** The mock's pickAt for LEG: x is measured from the Leg cell's left edge, in dp. */
    fun legAtX(x: Float, cellWidth: Float): Float {
        val rail = max(1f, cellWidth - (LEG_RAIL_LEFT + LEG_RAIL_TRAIL))
        return uToLeg(((x - LEG_RAIL_LEFT) / rail).coerceIn(0f, 1f))
    }
}
