package dev.phosphor.mobil3

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class CaptureArtDeskTest {
    private val waiting = ArrayDeque<() -> Unit>()
    private var pressed = 0
    private val handed = mutableListOf<Pair<Int, ByteArray?>>()
    private val desk = CaptureArtDesk<String, String>(
        later = { waiting.add(it) },
        read = { "read $it" },
        same = { a, b -> a == b },
        press = { pressed++; it.encodeToByteArray() },
        deliver = { ask, bytes -> handed += ask.generation to bytes },
    )

    private fun ask(track: String, generation: Int, picture: String? = "cover of $track", uri: String? = null) =
        desk.ask(CaptureArtDesk.Ask("player", track, generation, picture, uri))

    private fun quiet() { while (true) (waiting.removeFirstOrNull() ?: return)() }

    @Test
    fun aBurstOfReportsPressesOneCover() {
        repeat(50) { ask("a", it) }
        assertEquals(1, waiting.size, "one piece of work waits, not fifty")
        quiet()
        assertEquals(1, pressed)
        assertEquals(listOf(49), handed.map { it.first })
    }

    @Test
    fun theSameCoverIsHandedBackUnpressed() {
        ask("a", 1); quiet()
        ask("a", 2); quiet()
        assertEquals(1, pressed)
        assertSame(handed[0].second, handed[1].second)
    }

    @Test
    fun aLateCoverForTheSameTrackReplacesTheOldOne() {
        ask("a", 1, picture = "the last track's cover"); quiet()
        ask("a", 2); quiet()
        assertEquals(2, pressed)
        assertEquals("cover of a", handed.last().second?.decodeToString())
    }

    @Test
    fun anotherTrackAndAPictureByAddressAreReadAgain() {
        ask("a", 1); quiet()
        ask("b", 2); quiet()
        ask("b", 3, picture = null, uri = "content://x"); quiet()
        ask("b", 4, picture = null, uri = "content://x"); quiet()
        assertEquals(3, pressed)
        assertEquals("read content://x", handed.last().second?.decodeToString())
    }
}
