package dev.phosphor.mobil3

/**
 * The cover of the mirrored track, made once. A player reports a skip as a burst of metadata and
 * state changes, and each one used to start its own thread to shrink and compress the same cover:
 * up to fifty at once on Ben's S25 (2027-01-01), which starved the bar's own frames while the
 * skip key was still moving. Now a burst leaves one request, taken once it has gone quiet, and a
 * cover already made is handed back as it is.
 */
internal class CaptureArtDesk<Owner : Any, Picture : Any>(
    later: (() -> Unit) -> Unit,
    private val read: (String) -> Picture?,
    private val same: (Picture, Picture) -> Boolean,
    private val press: (Picture) -> ByteArray?,
    private val deliver: (Ask<Owner, Picture>, ByteArray?) -> Unit,
) {
    class Ask<Owner : Any, Picture : Any>(
        val owner: Owner,
        val trackKey: String,
        val generation: Int,
        val picture: Picture?,
        val uri: String?,
    )

    private class Made<Picture : Any>(val trackKey: String, val picture: Picture?, val uri: String?, val bytes: ByteArray?)

    private val slot = LatestRequestSlot<Ask<Owner, Picture>>(later) { ask, isLatest -> if (isLatest()) make(ask) }
    private var made: Made<Picture>? = null // the worker's own

    fun ask(ask: Ask<Owner, Picture>) = slot.enqueue(ask)

    private fun make(ask: Ask<Owner, Picture>) {
        val have = made?.takeIf { it.bytes != null && covers(it, ask) }
        if (have != null) return deliver(ask, have.bytes)
        val bytes = (ask.picture ?: ask.uri?.let(read))?.let(press)
        made = Made(ask.trackKey, ask.picture, ask.uri, bytes)
        deliver(ask, bytes)
    }

    private fun covers(have: Made<Picture>, ask: Ask<Owner, Picture>): Boolean {
        if (have.trackKey != ask.trackKey) return false
        val picture = ask.picture ?: return have.picture == null && have.uri == ask.uri
        return have.picture?.let { same(it, picture) } == true
    }

    companion object {
        /** A skip's reports arrive within about this long; the cover can wait for the last of them. */
        const val QUIET_MS = 350L
    }
}
