package dev.phosphor.mobil3

/**
 * The "open external player" key. Capture mirrors another app's media session (title, art,
 * transport); this key hands the user back to that app. The policy decides when the key is
 * offered and in which order the doors into the other app are tried.
 */
internal object ExternalPlayerPolicy {
    /** Offered only while capture mirrors a session that belongs to another app. */
    fun offered(source: String?, sourcePackage: String?, ownPackage: String): Boolean =
        source == "capture" && !sourcePackage.isNullOrBlank() && sourcePackage != ownPackage

    /**
     * Tries each door in order and stops at the first that opens. A door that throws counts
     * as closed. Returns the index of the door that opened, or -1 when none did.
     */
    fun open(vararg doors: () -> Boolean): Int = doors.indexOfFirst { door ->
        try {
            door()
        } catch (_: Exception) {
            false
        }
    }
}
