package dev.phosphor.mobil3.ui

/** Entry edges in the applied sheet frame, before its outer rotation. */
enum class SheetEntry {
    FROM_BOTTOM,
    FROM_TOP,
    /** Viewer-right in both UI-locked landscape orientations. */
    FROM_EDGE,
}

object SheetEntryPolicy {

    /** A committed gesture continues local +Y. Later requests cannot redirect it. */
    fun exit(entry: SheetEntry, fromDrag: Boolean, committed: SheetEntry?): SheetEntry =
        committed ?: if (fromDrag) SheetEntry.FROM_BOTTOM else entry
}
