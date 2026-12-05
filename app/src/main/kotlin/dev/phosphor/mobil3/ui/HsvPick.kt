package dev.phosphor.mobil3.ui

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The colour picker's memory of the slot in hand: hue in degrees, saturation and value 0..1.
 *
 * A colour cannot carry the three alone. Grey has no hue and black has neither, so a picker
 * that read them back from the colour would lose its place there. And a picker that kept only
 * its own numbers would go on showing one slot's after another was taken in hand.
 */
internal class HsvPick {
    var hue = 0f
        private set
    var sat = 0f
        private set
    var value = 0f
        private set
    private var slot = NO_SLOT

    /**
     * Takes [slot]'s colour in hand. The same slot still wearing the colour this pick made keeps
     * its numbers as the finger left them; anything else is read from the colour.
     */
    fun hold(slot: Int, r: Float, g: Float, b: Float) {
        val sameSlot = slot == this.slot
        if (sameSlot && wears(r, g, b)) return
        this.slot = slot
        val most = max(r, max(g, b))
        val least = min(r, min(g, b))
        val span = most - least
        value = most.coerceIn(0f, 1f)
        if (most > 0f) sat = (span / most).coerceIn(0f, 1f) else if (!sameSlot) sat = 0f
        if (span > 0f) {
            val sixth = when (most) {
                r -> ((g - b) / span).mod(6f)
                g -> (b - r) / span + 2f
                else -> (r - g) / span + 4f
            }
            hue = (sixth * 60f).coerceIn(0f, HUE_MAX)
        } else if (!sameSlot) hue = 0f
    }

    fun setHue(degrees: Float) {
        hue = degrees.coerceIn(0f, HUE_MAX)
    }

    fun setSatValue(sat: Float, value: Float) {
        this.sat = sat.coerceIn(0f, 1f)
        this.value = value.coerceIn(0f, 1f)
    }

    fun red(): Float = channel(5f)
    fun green(): Float = channel(3f)
    fun blue(): Float = channel(1f)

    private fun channel(n: Float): Float {
        val k = (n + hue / 60f).mod(6f)
        return value - value * sat * max(0f, min(k, min(4f - k, 1f)))
    }

    private fun wears(r: Float, g: Float, b: Float): Boolean =
        abs(red() - r) < STEP && abs(green() - g) < STEP && abs(blue() - b) < STEP

    companion object {
        /** The rule's far end: a hair short of the full turn, which is red again. */
        const val HUE_MAX = 359.9f

        /** A stored colour keeps eight bits a channel: nearer than this is the same colour. */
        private const val STEP = 0.75f / 255f
        private const val NO_SLOT = -1
    }
}
