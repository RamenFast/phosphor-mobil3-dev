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

    // Ben, 2026-12-05: the mock's buttons, honestly. The mock's chips are as wide as their words.
    @Test fun aChipIsAsWideAsItsWordAndARoomyRowAddsALittleToEach() {
        val needs = listOf(30f, 30f, 108f, 66f)
        // Room to spare: each chip takes the same small share, never more than the cap, and the row ends short of the column.
        val roomy = ChipPacking.widths(needs, 928, 17, 36)
        assertEquals(listOf(66, 66, 144, 102), roomy)
        assertTrue(roomy.sum() + 3 * 17 < 928)
        // A tight row: what is spare is dealt out evenly and nothing overflows.
        val tight = ChipPacking.widths(needs, 300, 6, 36)
        assertEquals(listOf(42, 42, 120, 78), tight)
        assertEquals(300, tight.sum() + 3 * 6)
        // No room to spare: every chip keeps exactly what its word needs.
        assertEquals(listOf(30, 30, 108, 66), ChipPacking.widths(needs, 252, 6, 36))
        // A chip wider than the column is cut to the column.
        assertEquals(listOf(150), ChipPacking.widths(listOf(400f), 150, 6, 36))
        assertEquals(listOf(36, 36), ChipPacking.widths(listOf(0f, 0f), 150, 6, 36))
        assertTrue(ChipPacking.widths(emptyList(), 150, 6, 36).isEmpty())
        assertTrue(ChipPacking.WORD_PAD + ChipPacking.GROW_PAD <= 11f)
    }
}
