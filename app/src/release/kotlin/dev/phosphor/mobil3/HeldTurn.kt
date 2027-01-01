package dev.phosphor.mobil3

/** Debug builds can be turned without a hand (src/debug). A release build only follows gravity. */
internal object HeldTurn {
    const val held = false
    @Suppress("UNUSED_PARAMETER")
    fun listen(turn: (Int) -> Int) = Unit
}
