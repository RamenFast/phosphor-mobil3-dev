package dev.phosphor.mobil3.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Chips on as many rows as their words need. A row of even shares cut "120 · panel max" short
// on a door's page (seen on Ben's phone, 2026-12-05), and a share by word count still cut every
// chip in the narrow columns a page has while the phone is held sideways (seen the same morning
// in the room pictures). Here a chip is never narrower than its own words while the column can
// hold it: a row takes chips in order until the next would not fit, then a new row begins.
// A chip is as wide as its word (Ben, 2026-12-05: the mock's buttons, honestly; the mock pads a
// word by 5 to 11 a side), so a row starts at the column's left and ends where its chips end.

internal object ChipPacking {
    /** The rows, as indices into [needs], for a column [width] wide with [gap] between chips. */
    fun rows(needs: List<Float>, width: Float, gap: Float): List<List<Int>> {
        val rows = mutableListOf<MutableList<Int>>()
        var used = 0f
        for (i in needs.indices) {
            val row = rows.lastOrNull()
            if (row != null && used + gap + needs[i] <= width) {
                row += i
                used += gap + needs[i]
            } else {
                rows += mutableListOf(i)
                used = needs[i]
            }
        }
        return rows
    }

    /** The least a chip keeps between its word and its rim, a side, in dp. */
    const val WORD_PAD = 5f

    /** The most a roomy row adds to that, a side, in dp. */
    const val GROW_PAD = 6f

    /**
     * One row's widths in whole pixels: each chip its own [needs], and the row's spare room dealt
     * out evenly, at most [grow] to a chip. A chip wider than the whole row is cut to it.
     */
    fun widths(needs: List<Float>, width: Int, gap: Int, grow: Int): List<Int> {
        if (needs.isEmpty()) return emptyList()
        val room = (width - gap * (needs.size - 1)).coerceAtLeast(0)
        val add = ((room - needs.sum()) / needs.size).coerceIn(0f, grow.toFloat())
        return needs.map { (it + add).toInt().coerceIn(0, room) }
    }
}

/** Lays [content]'s chips out by [ChipPacking], from the left. Each child is one chip that fills the width it is given. */
@Composable
internal fun ChipRows(modifier: Modifier = Modifier, gap: Dp = 6.dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val growPx = (2f * ChipPacking.GROW_PAD).dp.roundToPx()
        val needs = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity).toFloat() }
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            needs.sum().toInt() + needs.size + gapPx * (needs.size - 1).coerceAtLeast(0)
        }
        val placed = mutableListOf<Triple<Placeable, Int, Int>>()
        var y = 0
        for (row in ChipPacking.rows(needs, width.toFloat(), gapPx.toFloat())) {
            val widths = ChipPacking.widths(row.map { needs[it] }, width, gapPx, growPx)
            var x = 0
            var tall = 0
            row.forEachIndexed { k, i ->
                val chip = measurables[i].measure(Constraints.fixedWidth(widths[k]))
                placed += Triple(chip, x, y)
                x += widths[k] + gapPx
                tall = maxOf(tall, chip.height)
            }
            y += tall
        }
        layout(width, y.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            placed.forEach { (chip, x, top) -> chip.place(x, top) }
        }
    }
}
