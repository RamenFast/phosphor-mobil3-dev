package dev.phosphor.mobil3

/**
 * What the app starts by itself as it opens. Files stay explicit choices. A source that asks
 * nothing comes back by itself; capture that must ask Android's share-your-screen question
 * comes back only when RECORD ON STARTUP says so, since that question then meets every open.
 */
internal object CaptureStartupPolicy {
    enum class Open { NOTHING, CAPTURE, MIC }

    /**
     * [idle]: nothing is live and no source is chosen. [lastSource] is the runtime file's
     * `last_source`. [consentNeeded]: starting capture will put Android's question up.
     */
    fun atOpen(idle: Boolean, captureOnStartup: Boolean, lastSource: String?, consentNeeded: Boolean): Open = when {
        !idle -> Open.NOTHING
        captureOnStartup -> Open.CAPTURE
        lastSource == "capture" && !consentNeeded -> Open.CAPTURE
        lastSource == "mic" -> Open.MIC
        else -> Open.NOTHING
    }
}
