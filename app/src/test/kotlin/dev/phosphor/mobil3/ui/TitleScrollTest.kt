package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Ben, 2027-01-01: "when I have the player on autohide, I want the text to remember it's scroll
// position, so that a long track/artist name I can read w/o it resetting back at the beginning".
class TitleScrollTest {
    private fun TitleScroll.run(seconds: Float) = repeat((seconds * 60).toInt()) { step(1f / 60f) }

    @Test
    fun theLineRestsRunsOneLapAndRestsAgain() {
        assertEquals(0f, TitleWalk.offset(2f, 240f))
        // A quarter faster than it was, and the rests as they were.
        assertEquals(24f * 1.25f, TitleWalk.DP_PER_S)
        assertEquals(30f, TitleWalk.offset(TitleWalk.FIRST_REST_S + 1f, 300f), 0.01f)
        assertEquals(0f, TitleWalk.offset(TitleWalk.FIRST_REST_S + 10.5f, 300f))
        assertEquals(15f, TitleWalk.offset(TitleWalk.FIRST_REST_S + 10f + TitleWalk.REST_S + 0.5f, 300f), 0.01f)
    }

    @Test
    fun aHiddenBarComesBackToTheSameWords() {
        val scroll = TitleScroll()
        scroll.words("a long title  —  someone")
        scroll.back()
        scroll.run(5f)
        val left = scroll.shownS
        assertTrue(TitleWalk.offset(left, 400f) > 60f)

        // The bar was away: nothing stepped. The same line is said again as the bar is built.
        scroll.words("a long title  —  someone")
        scroll.back()
        scroll.run(0.5f)
        assertEquals(left, scroll.shownS, "the eye gets a moment to find its place")
        scroll.run(1f)
        assertTrue(scroll.shownS > left)
    }

    @Test
    fun anotherTitleStartsAtItsHead() {
        val scroll = TitleScroll()
        scroll.words("one")
        scroll.run(8f)
        scroll.words("two")
        assertEquals(0f, scroll.shownS)
    }

    @Test
    fun aStallDoesNotJumpTheWords() {
        val scroll = TitleScroll()
        scroll.words("one")
        scroll.step(3f)
        assertEquals(TitleWalk.MAX_STEP_S, scroll.shownS)
    }
}
