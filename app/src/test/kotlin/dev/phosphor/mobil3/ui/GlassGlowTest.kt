package dev.phosphor.mobil3.ui

import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A written line's glow: three strokes under the line that step down along the bell a canvas
 * shadowBlur draws in the design mock. Arithmetic only.
 */
class GlassGlowTest {
    private fun near(expected: Float, actual: Float, eps: Float) =
        assertTrue(abs(expected - actual) <= eps, "expected $expected, got $actual")

    @Test fun theGlowStepsDownAlongTheMocksBell() {
        // A lit key's frame: a line 1 wide at 0.9, under a blur of 7 (sigma 3.5).
        val width = 1f
        val blur = 7f
        val sigma = blur / 2f
        val peak = 0.9f * width / (sigma * 2.5066f)
        near(0.1026f, peak, 1e-3f)
        assertEquals(3, GlassMath.GLOW_LAYERS)
        // Widest first, so each narrower stroke lands on top of the last.
        val widths = List(3) { GlassMath.glowWidth(width, blur, it) }
        near(15f, widths[0], 1e-4f)
        near(9.4f, widths[1], 1e-4f)
        near(5.2f, widths[2], 1e-4f)
        // What a point r from the line receives is every stroke that reaches it. Halfway
        // between two edges that sum is the bell's own height there, within a hundredth.
        fun laid(r: Float) = (0 until 3).filter { widths[it] / 2f > r }
            .sumOf { (0.9f * GlassMath.glowAlpha(width, blur, it)).toDouble() }.toFloat()
        fun bell(r: Float) = peak * exp(-r * r / (2f * sigma * sigma))
        for (r in listOf(1f, 3.4f, 6f)) near(bell(r), laid(r), 0.01f)
        assertEquals(0f, laid(8f))
        // The old single stroke was 4.5 wide at a fifth of the line: twice the bell's height
        // and a hard edge. Nothing here is that bright.
        assertTrue(laid(0.6f) < 0.11f)
    }

    @Test fun aGlowIsNeverBrighterThanItsLine() {
        for (blur in listOf(0f, 0.01f, 0.5f, 2f, 12f)) {
            val whole = (0 until GlassMath.GLOW_LAYERS).sumOf { GlassMath.glowAlpha(1.6f, blur, it).toDouble() }
            assertTrue(whole <= 0.957, "blur $blur gives $whole")
            for (g in 0 until GlassMath.GLOW_LAYERS) assertTrue(GlassMath.glowWidth(1.6f, blur, g) >= 1.6f)
        }
        // No blur: the strokes are the line's own width.
        assertEquals(1.6f, GlassMath.glowWidth(1.6f, 0f, 0))
    }
}
