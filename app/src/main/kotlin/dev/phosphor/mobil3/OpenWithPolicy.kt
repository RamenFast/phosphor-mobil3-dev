package dev.phosphor.mobil3

/**
 * The "Open with" door: another app hands over one audio document to play. Only a new
 * VIEW of a content document is taken. A replayed launch (the activity rebuilt from saved
 * state, or reopened from recents) is not a new request, and its read grant may be gone.
 */
internal object OpenWithPolicy {
    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val LAUNCHED_FROM_HISTORY = 0x00100000

    fun accepts(action: String?, scheme: String?, flags: Int, replay: Boolean): Boolean =
        action == ACTION_VIEW && scheme == "content" && !replay && flags and LAUNCHED_FROM_HISTORY == 0
}
