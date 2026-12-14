package dev.phosphor.mobil3.ui

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

// ── The SOURCE room as plain numbers, in dp: where every key is drawn, where a finger may land
//    for it, a card's cord to the tower's foot, and when a stray wave travels. One source for the
//    drawing, the taps and the tests. (0, 0) is the pane's own top-left corner. ──

/** The mock's ids: s2 s1 s0 are the cards of rows 0 1 2, then live, perm, why and boot. */
internal enum class SourceKey { Card, File, Live, Permit, Why, Startup }

/** One pressable thing: where it is drawn and where a finger may land for it. dp, pane space. */
internal class SourceCell(val key: SourceKey, val index: Int, val box: BarBox, val touch: BarBox)

/** Where the room's tower stands (the mock's towerBox): its middle, and its scale (1 = key size, a glyph about 30 dp tall). */
internal class TowerSpot(val cx: Float, val cy: Float, val scale: Float)

internal class SourcePlan(
    val wide: Boolean,
    val width: Float,
    val height: Float,
    val cells: List<SourceCell>,
    val tower: TowerSpot,
    /** Where a finger turns the tower: its box, which nothing else grows into. */
    val towerBox: BarBox,
) {
    /** The cell, or an IllegalArgumentException. */
    fun cell(key: SourceKey, index: Int = 0): SourceCell =
        requireNotNull(cells.firstOrNull { it.key == key && it.index == index }) { "no cell $key $index" }

    /** The cell whose touch box holds the point. The Why sits inside the Permit and is tested first. */
    fun at(x: Float, y: Float): SourceCell? =
        cells.firstOrNull { it.key == SourceKey.Why && it.touch.contains(x, y) }
            ?: cells.firstOrNull { it.touch.contains(x, y) }
}

internal object SourceLayout {
    /** The mock's x0 - X. */
    const val PAD = 14f

    /** The room's name and its value sit on this line. */
    const val HEAD_BASELINE = 24f

    /** The startup row ends at 362; 14 under it. */
    const val UPRIGHT_HEIGHT = 376f

    /** The LIVE plinth ends at 234; 14 under it. */
    const val WIDE_HEIGHT = 248f
    const val MIN_TOUCH = 44f

    /** Narrower than this a card cannot hold its name; the caller never asks for less. */
    const val UPRIGHT_MIN_W = 326f
    const val WIDE_MIN_W = 372f

    /** Nothing grows above this line. */
    private const val HEAD_LINE = 30f
    private const val EPS = 0.001f

    /** How far the Why's touch box reaches past its drawn box on each side. */
    private const val WHY_GROW = 5f

    /**
     * OPEN FILE and OPEN FOLDER are two plates side by side, this far apart, over the licence. They are
     * in the plan only while LOCAL FILES is chosen, and the licence stands lower by their row while they
     * are (Ben, 2026-12-06: "should intelligently pop up when local files direct is selected, and
     * disappear when it's not. Above screenrecording indicator and record on startup indicator").
     */
    const val FILE_GAP = 6f

    /** The tower's box: nothing may grow into it. Its left edge, its top and its right edge in each form. */
    private const val TOWER_LEFT = 14f
    private const val TOWER_TOP = 50f
    private const val TOWER_RIGHT_UPRIGHT = 180f
    private const val TOWER_RIGHT_WIDE = 146f

    private class Drawn(val key: SourceKey, val index: Int, val box: BarBox)

    /** A box a touch box must not grow into, with how far that box itself would grow. */
    private class Near(val box: BarBox, val needX: Float, val needY: Float)

    /** How much lower the licence and all under it stand while the file plates are up. */
    private fun filesDrop(wide: Boolean, files: Boolean): Float = if (files) (if (wide) 28f else 30f) + FILE_GAP else 0f

    /**
     * The room's height over its detail, the file plates' row in it while they are up. The host grows the
     * room by this in the same frame the plates come up: told back from inside the room, the growth came
     * three frames late and the rows under the plates jumped down and back (Ben, 2026-12-13: "Flicker when
     * "Open file" and "open folder" pops in on local files direct source selection").
     */
    fun roomHeight(wide: Boolean, files: Boolean): Float =
        // Sideways the LIVE plinth is the lowest thing until the licence drops under it.
        if (!wide) UPRIGHT_HEIGHT + filesDrop(false, files) else max(WIDE_HEIGHT, 198f + filesDrop(true, files) + 28f + PAD)

    /**
     * The mock's srcLayout and towerBox with X = 0, Y = 0, Wd = [width]. [wide] is the sideways form.
     * With [files] the two file plates stand where the licence began and the licence a row lower.
     */
    fun plan(width: Float, wide: Boolean, files: Boolean = false): SourcePlan {
        val drawn = ArrayList<Drawn>(9)
        fun add(key: SourceKey, index: Int, x: Float, y: Float, w: Float, h: Float) {
            drawn.add(Drawn(key, index, BarBox(x, y, w, h)))
        }
        val height: Float
        if (!wide) {
            val drop = filesDrop(false, files)
            val half = (width - 28f - FILE_GAP) / 2f
            for (row in 0 until 3) add(SourceKey.Card, row, 196f, 62f + row * 52f, width - 210f, 44f)
            if (files) for (i in 0 until 2) add(SourceKey.File, i, 14f + i * (half + FILE_GAP), 296f, half, 30f)
            add(SourceKey.Live, 0, 22f, 254f, 150f, 28f)
            add(SourceKey.Permit, 0, 14f, 296f + drop, width - 28f, 30f)
            add(SourceKey.Why, 0, width - 48f, 296f + drop, 34f, 30f)
            add(SourceKey.Startup, 0, 14f, 332f + drop, width - 28f, 30f)
            height = roomHeight(false, files)
        } else {
            val drop = filesDrop(true, files)
            val half = (width - 174f - FILE_GAP) / 2f
            for (row in 0 until 3) add(SourceKey.Card, row, 160f, 40f + row * 40f, width - 174f, 34f)
            if (files) for (i in 0 until 2) add(SourceKey.File, i, 160f + i * (half + FILE_GAP), 164f, half, 28f)
            add(SourceKey.Live, 0, 14f, 208f, 132f, 26f)
            add(SourceKey.Permit, 0, 160f, 164f + drop, width - 174f, 28f)
            add(SourceKey.Why, 0, width - 48f, 164f + drop, 34f, 28f)
            add(SourceKey.Startup, 0, 160f, 198f + drop, width - 174f, 28f)
            height = roomHeight(true, files)
        }
        val live = drawn.first { it.key == SourceKey.Live }.box
        val towerBox = BarBox(TOWER_LEFT, TOWER_TOP, (if (wide) TOWER_RIGHT_WIDE else TOWER_RIGHT_UPRIGHT) - TOWER_LEFT, live.y - TOWER_TOP)
        // the Why is drawn inside the Permit: it is no neighbour to anything, and nothing is one to it
        val near = ArrayList<Near>(7)
        for (d in drawn) if (d.key != SourceKey.Why) near.add(Near(d.box, need(d.box.w), need(d.box.h)))
        near.add(Near(towerBox, 0f, 0f))
        val cells = ArrayList<SourceCell>(7)
        var permit = drawn.first { it.key == SourceKey.Permit }.box
        for (d in drawn) {
            val touch = when (d.key) {
                // widened by WHY_GROW each side, with the Permit's own top and height (the Permit comes first)
                SourceKey.Why -> BarBox(d.box.x - WHY_GROW, permit.y, d.box.w + 2f * WHY_GROW, permit.h)
                else -> touchOf(d.box, near, width, height)
            }
            if (d.key == SourceKey.Permit) permit = touch
            cells.add(SourceCell(d.key, d.index, d.box, touch))
        }
        return SourcePlan(wide, width, height, cells, towerSpot(wide), towerBox)
    }

    private fun towerSpot(wide: Boolean): TowerSpot {
        val top = if (wide) 50f else 58f
        val foot = if (wide) 206f else 252f
        return TowerSpot(if (wide) 80f else 97f, (top + foot) / 2f, (foot - top) / 30f)
    }

    /** How far a side of a box of this extent must grow, at most, to reach [MIN_TOUCH]. */
    private fun need(extent: Float): Float = max(0f, (MIN_TOUCH - extent) / 2f)

    /**
     * The drawn box grown so a finger can land on it, never onto a neighbour. A side grows by
     * min(need, free / 2): free is the run to the nearest neighbour in that direction, or to the
     * pane's edge, or to the head line going up. A box counts as a neighbour when its span on
     * the other axis, widened by its own need, meets this box's span widened by this box's need,
     * so two boxes always agree on whether they share a gap. The tower's box has no need of its own.
     */
    private fun touchOf(b: BarBox, all: List<Near>, width: Float, height: Float): BarBox {
        val nx = need(b.w)
        val ny = need(b.h)
        var left = b.x
        var right = width - b.right
        var up = max(0f, b.y - HEAD_LINE)
        var down = height - b.bottom
        for (o in all) {
            val ob = o.box
            if (ob === b) continue
            val sharesRows = ob.y - o.needY < b.bottom + ny && ob.bottom + o.needY > b.y - ny
            val sharesCols = ob.x - o.needX < b.right + nx && ob.right + o.needX > b.x - nx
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

    /**
     * A card's cord to the tower's foot, as the mock's `bz` (838): four points, x0 y0 .. x3 y3, written to
     * [out] (8 floats). [row] is the card's row; the foot is where the drawn tower says its foot is.
     */
    fun cord(card: BarBox, row: Int, footX: Float, footY: Float, out: FloatArray) {
        val my = card.cy
        out[0] = card.x
        out[1] = my
        out[2] = card.x - 22f - 5f * row
        out[3] = my + 8f
        out[4] = footX + 16f + 11f * (2 - row)
        out[5] = footY + 5f
        out[6] = footX
        out[7] = footY
    }

    /** The point at [u] (0..1) on a cord from [cord]: x to out[0], y to out[1]. */
    fun cordAt(cord: FloatArray, u: Float, out: FloatArray) {
        val v = 1f - u
        val a = v * v * v
        val b = 3f * v * v * u
        val c = 3f * v * u * u
        val d = u * u * u
        out[0] = a * cord[0] + b * cord[2] + c * cord[4] + d * cord[6]
        out[1] = a * cord[1] + b * cord[3] + c * cord[5] + d * cord[7]
    }
}

/** A wave that strays from the tower's lamp toward a card now and then, and the glint where the card's edge catches it. */
internal object SourceWaves {
    /** How long a wave takes to reach its card. */
    const val TRAVEL_S = 0.9f

    /** How long the card's corner keeps its glint after the wave arrives. */
    const val GLINT_S = 1.2f
    const val GLINT_TAU_S = 0.35f

    /** Each row's own clock, so the three rarely meet. Rows 0, 1, 2. */
    val PERIOD_S: FloatArray = floatArrayOf(9.1f, 12.7f, 15.3f)
    val OFFSET_S: FloatArray = floatArrayOf(2.0f, 6.5f, 11.0f)

    /** Where row's clock stands at [t]: (t + OFFSET_S) mod PERIOD_S, never negative. */
    private fun local(t: Float, row: Int): Float {
        val period = PERIOD_S[row]
        val l = (t + OFFSET_S[row]) % period
        return if (l < 0f) l + period else l
    }

    /** 0..1 while the wave travels (local < TRAVEL_S), else -1. */
    fun strayU(t: Float, row: Int): Float {
        val l = local(t, row)
        return if (l < TRAVEL_S) l / TRAVEL_S else -1f
    }

    /** 1 falling to 0: exp(-(local - TRAVEL_S) / GLINT_TAU_S) for TRAVEL_S <= local < TRAVEL_S + GLINT_S, else 0. */
    fun glint(t: Float, row: Int): Float {
        val l = local(t, row)
        return if (l >= TRAVEL_S && l < TRAVEL_S + GLINT_S) exp(-(l - TRAVEL_S) / GLINT_TAU_S) else 0f
    }
}
