package dev.phosphor.mobil3.ui

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import org.junit.Test

class RoomsTest {
    @Test fun oneRoomShipsUnderTheNameBenGaveItAndItsStoredIdStays() {
        // Ben, 2026-12-05: "I don't think we can call the main theme liquid glass, maybe just Blossom (current
        // look) and Blossom light would be nice."
        assertEquals(listOf("glass"), Rooms.map { it.id })
        assertEquals(listOf("Blossom"), Rooms.map { it.label })
    }

    @Test fun theLightThemeIsGoneAndNothingWaitsBesideBlossom() {
        // Ben, 2026-12-13: "Not really feeling the light theme at all, I think we just remove it and keep the
        // one." A stored "blossom" (its old id) falls back to Blossom, below.
        assertEquals(listOf("Blossom"), Rooms.map { it.label })
        for (path in listOf("ui/Palette.kt", "ui/Sheets.kt", "ui/GlassRows.kt")) {
            val source = phase9Source(path)
            for (gone in listOf("BlossomLight", "RoomsToCome", "ChipToCome", "toCome")) {
                assertFalse(gone in source, "$path: $gone")
            }
        }
    }

    @Test fun removedOrUnknownStoredRoomFallsBackToBlossom() {
        for (gone in listOf("amoled", "blossom", "blossom_dark", "light", "dark", "chromacore", "basalt", "afterglow",
            "stonework95", "paper", "amber", "fable", "", "nope")) {
            assertSame(Blossom, paletteById(gone))
        }
        for (room in Rooms) assertSame(room, paletteById(room.id))
    }
}
