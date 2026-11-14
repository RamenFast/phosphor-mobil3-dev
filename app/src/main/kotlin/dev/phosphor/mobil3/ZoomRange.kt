package dev.phosphor.mobil3

/**
 * The one manual zoom (deflection gain) range. Gestures, the settings rule, the saved
 * setting and the archive all read it here; the native engine clamps to the same pair
 * (rust/src/engine.rs MANUAL_GAIN_MIN / MANUAL_GAIN_MAX).
 */
object ZoomRange {
    const val MIN = 0.1f
    const val MAX = 25f

    fun clamp(gain: Float): Float = gain.coerceIn(MIN, MAX)
}
