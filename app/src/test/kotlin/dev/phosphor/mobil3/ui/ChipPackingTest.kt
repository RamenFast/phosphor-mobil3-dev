package dev.phosphor.mobil3.ui

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class ChipPackingTest {
    @Test fun chipsThatFitStayOnOneRowInOrder() {
        assertEquals(listOf(listOf(0, 1, 2, 3)), ChipPacking.rows(listOf(30f, 30f, 108f, 66f), 330f, 6f))
        // Exactly full is still one row.
        assertEquals(listOf(listOf(0, 1)), ChipPacking.rows(listOf(40f, 54f), 100f, 6f))
    }

    @Test fun aRowBreaksBeforeTheChipThatWouldNotFit() {
        // A sideways page's column: the long chip and its neighbour each get a row of their own.
        assertEquals(
            listOf(listOf(0, 1), listOf(2), listOf(3)),
            ChipPacking.rows(listOf(30f, 30f, 108f, 66f), 150f, 6f),
        )
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), ChipPacking.rows(listOf(96f, 96f, 104f), 150f, 6f))
    }

    @Test fun aChipWiderThanTheColumnStillGetsItsOwnRow() {
        assertEquals(listOf(listOf(0), listOf(1)), ChipPacking.rows(listOf(400f, 20f), 150f, 6f))
        assertTrue(ChipPacking.rows(emptyList(), 150f, 6f).isEmpty())
    }

    @Test fun aRowsChipsShareItsWholeWidthByNeed() {
        val needs = listOf(30f, 30f, 108f, 66f)
        val widths = ChipPacking.widths(needs, 928, 17)
        assertEquals(928 - 3 * 17, widths.sum())
        // No chip gets less than its words need while the row has room for all of them.
        needs.zip(widths).forEach { (need, got) -> assertTrue(got >= need.toInt(), "$got for $need") }
        assertEquals(listOf(150), ChipPacking.widths(listOf(108f), 150, 6))
        assertEquals(listOf(72, 72), ChipPacking.widths(listOf(0f, 0f), 150, 6))
        assertTrue(ChipPacking.widths(emptyList(), 150, 6).isEmpty())
    }
}
