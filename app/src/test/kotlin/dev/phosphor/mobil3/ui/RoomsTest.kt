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

    @Test fun blossomLightIsNamedAndNotOffered() {
        assertEquals(listOf("Blossom Light"), RoomsToCome.map { it.label })
        assertEquals(listOf("blossom"), RoomsToCome.map { it.id })
        for (room in RoomsToCome) assertFalse(room in Rooms)
    }

    @Test fun removedOrUnknownStoredRoomFallsBackToBlossom() {
        for (gone in listOf("amoled", "blossom", "blossom_dark", "light", "dark", "chromacore", "basalt", "afterglow",
            "stonework95", "paper", "amber", "fable", "", "nope")) {
            assertSame(Blossom, paletteById(gone))
        }
        for (room in Rooms) assertSame(room, paletteById(room.id))
    }
}
