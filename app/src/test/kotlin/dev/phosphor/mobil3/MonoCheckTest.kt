package dev.phosphor.mobil3

import java.io.File
import kotlin.random.Random
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Ben, 2026-12-11: "a small pop up warning (android native, brief) saying "Mic is mono, :( scope"
 * or something." The phone says it once per microphone start, and only when the two channels
 * measure as one voice.
 */
class MonoCheckTest {
    private val root = sequenceOf(File("."), File(".."))
        .first { File(it, "rust/src/render.rs").isFile }

    private fun src(name: String) = File(root, "app/src/main/kotlin/dev/phosphor/mobil3/$name").readText()

    // 10 ms of interleaved stereo at 48 kHz, as the reader hands it over.
    private fun chunk(left: (Int) -> Float, right: (Int) -> Float, start: Int): FloatArray =
        FloatArray(960).also { c -> for (f in 0 until 480) { c[2 * f] = left(start + f); c[2 * f + 1] = right(start + f) } }

    private fun feedUntilDecided(check: MonoCheck, left: (Int) -> Float, right: (Int) -> Float, chunks: Int = 100): Double? {
        for (k in 0 until chunks) check.feed(chunk(left, right, k * 480), 960)?.let { return it }
        return null
    }

    @Test fun oneVoiceCopiedToBothChannelsIsMonoAfterHalfASecond() {
        // Never digital silence, so every frame counts: decided on the 50th 10 ms chunk.
        val voice = { f: Int -> 0.3f + 0.1f * kotlin.math.sin(f * 0.031f) }
        val check = MonoCheck()
        for (k in 0 until 49) assertNull(check.feed(chunk(voice, voice, k * 480), 960), "decided early at chunk $k")
        val gap = assertNotNull(check.feed(chunk(voice, voice, 49 * 480), 960))
        assertTrue(MonoCheck.isMono(gap), "gap $gap")
        assertNull(check.feed(chunk(voice, voice, 50 * 480), 960), "said twice")
    }

    @Test fun twoMicrophonesThatHearTheRoomDifferentlyAreStereo() {
        val a = Random(1)
        val b = Random(2)
        val gap = assertNotNull(feedUntilDecided(MonoCheck(), { a.nextFloat() - 0.5f }, { b.nextFloat() - 0.5f }))
        assertFalse(MonoCheck.isMono(gap), "gap $gap")
        // One voice, one channel a little louder and a little late: still two microphones.
        val voice = { f: Int -> 0.3f * kotlin.math.sin(f * 0.2f) }
        val near = assertNotNull(feedUntilDecided(MonoCheck(), voice, { f -> 0.8f * voice(f - 3) }))
        assertFalse(MonoCheck.isMono(near), "gap $near")
    }

    @Test fun digitalSilenceDecidesNothing() {
        assertNull(feedUntilDecided(MonoCheck(), { 0f }, { 0f }, chunks = 300))
    }

    @Test fun theMicrophoneReaderAsksAndTheActivityShowsBensWordsBriefly() {
        val mic = src("MicController.kt")
        assertEquals("Mic is mono, :( scope", MONO_NOTICE)
        assertTrue("val mono = MonoCheck()" in mic.substringAfter("reader = Thread {"))
        assertTrue(Regex("""if \(MonoCheck\.isMono\(gap\)\) main\.post \{ if \(owner === this && record === rec && running\) onMono\(\) \}""").containsMatchIn(mic))
        val activity = src("MainActivity.kt").substringAfter("private val mic = MicController(")
        assertTrue(activity.substringBefore("{ recording ->").let { "Toast.makeText(this, MONO_NOTICE, Toast.LENGTH_SHORT)" in it })
    }
}
