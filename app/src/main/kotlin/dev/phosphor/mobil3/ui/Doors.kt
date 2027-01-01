package dev.phosphor.mobil3.ui

// The settings glass, as numbers (Ben's sketch of 2026-12-04, his calls on the fifth mock):
// twelve doors on a glass over the scope, three rows of four upright and two rows of six
// sideways. A tap opens a door's page full width; the
// tapped icon waits in a half-moon on the left edge and is the way back. Nothing here
// draws. Lengths are dp, measured from the glass's own top left corner.

/** One door. [rows] are the settings inventory's row numbers, in the order they stand on the page. */
internal enum class SettingsDoor(
    val title: String,
    val holds: String,
    val rows: List<Int>,
    /** Keys that came after the inventory was counted, and are real. */
    val added: List<String> = emptyList(),
    /** Keys drawn dashed: a reminder of something the app cannot do yet. */
    val unwired: List<String> = emptyList(),
) {
    TRACE("TRACE", "how the line is drawn", listOf(3, 7, 8, 9, 10)),
    ZOOM("ZOOM", "how big the figure stands", listOf(4, 5, 6)),
    BRIGHT("BRIGHT", "the screen's own light", listOf(12, 13, 14, 15)),
    READOUT("READOUT", "what is written over the scope", listOf(21, 22, 36, 40), added = listOf("SCOPE BORDER", "SONG BORDER", "LEFT · RIGHT MARKS")),
    SCREEN("SCREEN", "how the app sits on the phone", listOf(23, 24, 25)),
    CONTROLS("CONTROLS", "the bar, and the taps", listOf(16, 19), added = listOf("TRACK TIME")),
    AWAY("AWAY", "when you leave the app", listOf(17, 18, 20)),
    RATE("RATE", "how fast it draws", listOf(26, 31)),
    LOOK("LOOK", "the interface's own dress", listOf(54, 59, 65, 71, 76)),
    CAMERA("CAMERA", "record and cast: a reminder", emptyList(), unwired = listOf("RECORD A CLIP", "CAST TO A SCREEN")),
    BACKUP("BACKUP", "your settings, out and in", listOf(48, 49)),
    HELP("HELP", "the manual, and the sticker", listOf(51, 52)),
}

/** The glass of doors laid out for one width: every door's tile. */
internal class DoorGridPlan(
    val wide: Boolean,
    val width: Float,
    val columns: Int,
    val tiles: List<BarBox>,
    val height: Float,
) {
    fun tile(door: SettingsDoor): BarBox = tiles[door.ordinal]

    /** The door under a finger, or null on the glass between them. */
    fun doorAt(x: Float, y: Float): SettingsDoor? =
        SettingsDoor.entries.firstOrNull { tiles[it.ordinal].contains(x, y) }
}

/** An open door's page: the half-moon that leads back, and the columns its rows stand in. */
internal class DoorPagePlan(
    val wide: Boolean,
    val moonX: Float,
    val moonY: Float,
    val moonR: Float,
    /** What a finger can hit to go back: the moon and a margin round it. */
    val back: BarBox,
    val columns: List<BarBox>,
    /** Upright, under the last row: what lets it be drawn up clear of the moon. Sideways none. */
    val footRest: Float = 0f,
    /** From the moon's middle: rows are gone inside the first, and whole again at the second. */
    val moonHides: Float = 0f,
    val moonClears: Float = 0f,
)

internal object Doors {
    const val PAD = 10f
    const val GAP = 6f
    const val UP_COLUMNS = 4
    const val SIDE_COLUMNS = 6
    const val UP_TILE_H = 118f
    const val SIDE_TILE_H = 86f
    const val UP_HEAD = 38f
    const val SIDE_HEAD = 28f

    const val UP_MOON_R = 56f
    const val SIDE_MOON_R = 54f
    /** Upright the moon sits low on the left edge, under the thumb. */
    const val UP_MOON_RISE = 96f
    /** Sideways it sits a little under the middle of the left edge. */
    const val SIDE_MOON_DROP = 8f
    const val MOON_REACH = 12f
    const val MOON_SKIRT = 8f
    /** A row passing the moon is gone this far past its rim, and whole again this far past it. */
    const val MOON_HIDES = 4f
    const val MOON_CLEARS = 30f
    /** Upright the rows run down to this far above the pane's foot. */
    const val UP_PAGE_FOOT = 10f
    /** A page fitted to its rows keeps this much over, so a rounded pixel never makes it scroll. */
    const val PAGE_FIT_SLACK = 1f

    const val UP_PAGE_LEFT = 16f
    /** Sideways the rows start clear of the moon. */
    const val SIDE_PAGE_LEFT = 88f
    const val PAGE_RIGHT = 16f
    const val UP_PAGE_TOP = 54f
    const val SIDE_PAGE_TOP = 42f
    const val PAGE_COLUMN_GAP = 24f

    /** The pane the glass is drawn on, as the mock draws it: 594 tall upright, 282 sideways. */
    const val UP_PANE_H = 594f
    const val SIDE_PANE_H = 282f

    fun paneHeight(wide: Boolean): Float = if (wide) SIDE_PANE_H else UP_PANE_H

    /** The twelve alone, top to foot: what grid() says for any width. */
    fun gridHeight(wide: Boolean): Float {
        val columns = if (wide) SIDE_COLUMNS else UP_COLUMNS
        val rows = (SettingsDoor.entries.size + columns - 1) / columns
        return head(wide) + rows * (if (wide) SIDE_TILE_H else UP_TILE_H) + (rows - 1) * GAP + PAD
    }

    /**
     * The glass is as tall as what it holds: the twelve at page 0, a page's own height at 1.
     * The pane's full height stood under the twelve too, empty where the slots had been
     * (Ben, 2026-12-08: "a bunch of deadspace in the settings where the quick settings used to be").
     */
    fun glassHeight(wide: Boolean, page: Float, rowsDp: Float): Float =
        gridHeight(wide) + (pageHeight(wide, rowsDp) - gridHeight(wide)) * page.coerceIn(0f, 1f)

    /**
     * A page stands as tall as its rows: the door's name, the rows, and the moon right under the
     * last of them, up to the whole pane, where the rows scroll. A short page stood in the whole
     * pane, with nothing between its last row and the moon (Ben, 2026-12-08: "the rooms inside
     * settings often have deadspace there"). Sideways the pane is short already and stays whole.
     */
    fun pageHeight(wide: Boolean, rowsDp: Float): Float =
        if (wide) {
            SIDE_PANE_H
        } else {
            (UP_PAGE_TOP + rowsDp.coerceAtLeast(0f) + PAGE_FIT_SLACK + MOON_SKIRT + UP_MOON_R + UP_MOON_RISE).coerceAtMost(UP_PANE_H)
        }

    /** Where a page writes its door's name, from the pane's top to the word's baseline. */
    const val UP_PAGE_TITLE = 34f
    const val SIDE_PAGE_TITLE = 27f

    fun pageTitleBaseline(wide: Boolean): Float = if (wide) SIDE_PAGE_TITLE else UP_PAGE_TITLE

    /** The strip over the first row of doors: the glass's title stands in it. */
    fun head(wide: Boolean): Float = if (wide) SIDE_HEAD else UP_HEAD

    fun grid(wide: Boolean, widthDp: Float): DoorGridPlan {
        val columns = if (wide) SIDE_COLUMNS else UP_COLUMNS
        val tileW = (widthDp - 2f * PAD - (columns - 1) * GAP) / columns
        val tileH = if (wide) SIDE_TILE_H else UP_TILE_H
        val top = if (wide) SIDE_HEAD else UP_HEAD
        val tiles = SettingsDoor.entries.map {
            val i = it.ordinal
            BarBox(PAD + (i % columns) * (tileW + GAP), top + (i / columns) * (tileH + GAP), tileW, tileH)
        }
        // The doors are the whole glass. Six empty slots stood under them until 2026-12-08
        // (Ben: "everything is pretty intuitive/easy to get to on it's own").
        return DoorGridPlan(wide, widthDp, columns, tiles, tiles.last().bottom + PAD)
    }

    fun page(wide: Boolean, widthDp: Float, heightDp: Float): DoorPagePlan {
        val r = if (wide) SIDE_MOON_R else UP_MOON_R
        val my = if (wide) heightDp / 2f + SIDE_MOON_DROP else heightDp - UP_MOON_RISE
        val x0 = if (wide) SIDE_PAGE_LEFT else UP_PAGE_LEFT
        val x1 = widthDp - PAGE_RIGHT
        val top = if (wide) SIDE_PAGE_TOP else UP_PAGE_TOP
        val n = if (wide) 2 else 1
        val columnW = (x1 - x0 - (n - 1) * PAGE_COLUMN_GAP) / n
        return DoorPagePlan(
            wide = wide,
            moonX = 0f,
            moonY = my,
            moonR = r,
            back = BarBox(0f, my - r - MOON_SKIRT, r + MOON_REACH, 2f * r + 2f * MOON_SKIRT),
            // Upright the rows run to the pane's foot and pass beside the moon, fading only where
            // they come close to it (Ben, 2026-12-08: "it can just fade that stuff that's really
            // close to it, and still let the person interact / see what's to the right of it").
            // Nothing rests half under it (TRACE's note did, on Ben's phone, 2026-12-05): the foot
            // rest lets the last row be drawn up clear of it. Sideways the columns start clear of
            // the moon and run the pane's whole height.
            columns = List(n) {
                BarBox(x0 + it * (columnW + PAGE_COLUMN_GAP), top, columnW, (if (wide) heightDp else heightDp - UP_PAGE_FOOT) - top)
            },
            footRest = if (wide) 0f else (heightDp - UP_PAGE_FOOT) - (my - r - MOON_SKIRT),
            moonHides = if (wide) 0f else r + MOON_HIDES,
            moonClears = if (wide) 0f else r + MOON_CLEARS,
        )
    }

    /**
     * What the faders key opens. Closing the glass keeps the door that was open, so the key
     * brings back the page he left (Ben, 2026-12-04: "open the actual open door room thing
     * again"). Only the half-moon leads back to the twelve.
     */
    fun reopens(left: SettingsDoor?): SettingsDoor? = left

    /** The half-moon: back to the doors, and nothing is kept. */
    fun afterMoon(): SettingsDoor? = null
}
