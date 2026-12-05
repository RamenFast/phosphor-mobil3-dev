package dev.phosphor.mobil3.ui

import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The bar's ear: the level the engine hands it once a frame becomes how lit the glass is
 * and when the stones hop. The series below are synthetic; the constants they hold were
 * set on real songs fed frame by frame outside the project (2026-12-05). No Compose runs.
 */
class BarSignalTest {
    private val dt = 1f / 120f

    private fun near(expected: Float, actual: Float, eps: Float = 1e-4f) =
        assertTrue(abs(expected - actual) <= eps, "expected $expected, got $actual")

    /**
     * 60 ms of kick every half second over a quiet bed, and every other frame arrives
     * empty, as it does when the screen runs faster than the audio buffers land. Every
     * fourth kick is [one] times as loud.
     */
    private fun song(t: Float, scale: Float = 1f, one: Float = 1f): Float {
        if ((t * 120f).roundToInt() % 2 == 1) return 0f
        val n = (t / 0.5f + 1e-4f).toInt()
        val kick = t - n * 0.5f < 0.06f
        return scale * (if (!kick) 0.05f else if (n % 4 == 0) 0.6f * one else 0.6f)
    }

    private class Heard(val at: Float, val acc: Float)

    /** Plays [seconds] of [level] and returns every beat the signal reported. */
    private fun play(
        s: BarSignal, seconds: Float, flowing: Boolean = true, from: Float = 0f,
        each: (Float) -> Unit = {}, level: (Float) -> Float,
    ): List<Heard> {
        val beats = ArrayList<Heard>()
        var t = from
        repeat((seconds * 120f).roundToInt()) {
            val before = s.beatAt
            val read = level(t)
            t += dt
            s.step(dt, t, flowing, read)
            if (s.beatAt != before) beats += Heard(s.beatAt, s.beatAcc)
            each(t)
        }
        return beats
    }

    @Test fun aKickEveryHalfSecondIsAHopEveryHalfSecondOnTheBarsOwnClock() {
        val s = BarSignal()
        val beats = play(s, 8f) { song(it) }
        assertEquals(16, beats.size)
        beats.forEachIndexed { i, b -> near(i * 0.5f + dt, b.at, 2f * dt) }
        // The first hit comes out of silence and is a full one; an even kick after it lands
        // under a full hit, so it hops and does not rock.
        assertEquals(1f, beats[0].acc)
        for (b in beats.drop(1)) near(0.83f, b.acc, 0.02f)
        assertTrue(beats.drop(1).all { it.acc < 0.9f })
    }

    @Test fun theHitThatStandsOutOfItsSongIsTheBigOne() {
        val s = BarSignal()
        val beats = play(s, 8f) { song(it, one = 1.6f) }
        assertEquals(16, beats.size)
        beats.forEachIndexed { i, b ->
            when (i % 4) {
                0 -> assertEquals(1f, b.acc, "the one, beat $i")
                // The kick after a loud one has the loud one to rise over.
                1 -> near(0.57f, b.acc, 0.02f)
                else -> near(0.83f, b.acc, 0.02f)
            }
        }
    }

    @Test fun theGlassFollowsTheSoundAgainstItsOwnLoudest() {
        val loud = BarSignal()
        val soft = BarSignal()
        val a = ArrayList<Float>()
        val b = ArrayList<Float>()
        play(loud, 8f, each = { a += loud.env }) { song(it, one = 1.6f) }
        play(soft, 8f, each = { b += soft.env }) { song(it, scale = 0.1f, one = 1.6f) }
        // Swelling on the kicks and sinking between them, never dark and never pinned.
        val late = a.drop(480)
        near(0.35f, late.min(), 0.02f)
        near(0.61f, late.max(), 0.02f)
        // A tenth as loud is the same light: the glass measures a song against itself.
        for (i in a.indices) near(a[i], b[i], 1e-4f)
        // A held tone is the loudest thing it has heard, so the glass is fully lit.
        val tone = BarSignal()
        val struck = play(tone, 3f) { if ((it * 120f).roundToInt() % 2 == 0) 0.3f else 0f }
        assertTrue(tone.env > 0.95f)
        assertEquals(1, struck.size)
    }

    @Test fun softSoundRestsQuietAndNoSoundRestsDark() {
        // Flowing, and the level has fallen to nothing: the glass keeps its quiet light.
        val s = BarSignal()
        assertTrue(play(s, 3f) { 0f }.isEmpty())
        near(BarSignal.QUIET, s.env, 0.001f)
        // The engine says the beam has come to rest: dark, and whatever level is still read
        // moves no stone.
        val rested = BarSignal()
        assertTrue(play(rested, 3f, flowing = false) { song(it) }.isEmpty())
        near(BarSignal.DARK, rested.env, 0.001f)
        assertEquals(BarMotion.NEVER, rested.beatAt)
        assertEquals(0f, rested.sig)
        // A broken read is silence, not a crash.
        s.step(dt, 4f, true, Float.NaN)
        assertTrue(s.env.isFinite())
    }

    @Test fun aHostThatCannotHearIsLitOrDarkAndTheFirstFrameAfterARestMovesNothing() {
        val s = BarSignal()
        var t = 0f
        repeat(240) {
            t += dt
            s.step(dt, t, flowing = true, level = BarSignal.UNHEARD)
        }
        near(BarSignal.LIT, s.env, 0.01f)
        assertEquals(BarMotion.NEVER, s.beatAt)
        // A frame with no length is the first after a rest: a level that piled up while the
        // bar was away is handed in, and nothing takes it for a beat.
        val fresh = BarSignal()
        fresh.step(0f, 1f, true, 3.5f)
        assertEquals(BarMotion.NEVER, fresh.beatAt)
        assertEquals(BarSignal.DARK, fresh.env)
    }

    @Test fun aFullHitIsMoreThanTwiceItsBar() {
        assertEquals(0.5f, BarSignal.accent(1f))
        assertEquals(0.5f, BarSignal.accent(0.4f))
        near(0.75f, BarSignal.accent(1.6f))
        assertEquals(1f, BarSignal.accent(BarSignal.FULL_HIT))
        assertEquals(1f, BarSignal.accent(60f))
        // An even kick's 1.8 hops; it takes more than that to rock.
        assertTrue(BarSignal.accent(1.8f) < 0.9f)
        assertTrue(BarSignal.accent(2.1f) > 0.9f)
    }

    @Test fun aHeardBeatLiftsTheStonesAndLeavesARingWhereTheyLand() {
        val s = BarSignal()
        play(s, 4f) { song(it) }
        val still = StoneTouch(from = StoneKind.Prev, to = StoneKind.Prev)
        val beat = s.beatAt
        near(3.5f + dt, beat, 2f * dt)
        // The signal was last stepped at t = 4; carry it to the top of a hop with silence.
        val top = beat + BarMotion.HOP_S / 2f
        assertTrue(BarMotion.pose(BarSeat.Prev, true, still, top, s.env, beat, s.beatAcc, false).pose.y > 0.05f)
        assertEquals(0f, BarMotion.pose(BarSeat.Prev, true, still, top, s.env, beat, s.beatAcc, true).pose.y)

        // The ring: nothing while the stone is in the air, brightest as it lands, gone in 0.6 s.
        for (seat in listOf(BarSeat.Prev, BarSeat.Play, BarSeat.Next)) {
            val down = beat + BarMotion.stagger(seat) + BarMotion.HOP_S
            assertEquals(0f, BarMotion.rippleAlpha(BarMotion.landed(seat, down - 0.01f, beat), 0.6f))
            val first = BarMotion.rippleAlpha(BarMotion.landed(seat, down + 0.01f, beat), 0.6f)
            val later = BarMotion.rippleAlpha(BarMotion.landed(seat, down + 0.2f, beat), 0.6f)
            assertTrue(first > 0.4f && later > 0f && later < first / 3f)
            assertEquals(0f, BarMotion.rippleAlpha(BarMotion.landed(seat, down + 0.61f, beat), 0.6f))
        }
        near(9f, BarMotion.rippleRadius(0f))
        near(57f, BarMotion.rippleRadius(0.6f))
        // No sound to speak of, no ring; and a beat that never happened leaves none.
        assertEquals(0f, BarMotion.rippleAlpha(0.05f, 0.08f))
        assertEquals(0f, BarMotion.rippleAlpha(BarMotion.landed(BarSeat.Play, 3f, BarMotion.NEVER), 1f))
    }

    @Test fun thePulseOnTheWireFadesAsItRunsBack() {
        assertEquals(0f, BarMotion.pulse(-0.1f))
        assertEquals(1f, BarMotion.pulse(0f))
        near(0.4029f, BarMotion.pulse(0.5f), 1e-3f)
        assertTrue(BarMotion.pulse(BarMotion.NEVER * -1f) < 1e-6f)
        assertEquals(1f, BarMotion.bell(0f))
        near(0.3679f, BarMotion.bell(1f), 1e-3f)
        near(BarMotion.bell(-1.5f), BarMotion.bell(1.5f))
        assertEquals(170f, BarMotion.PULSE_DP_S)
    }

    @Test fun theBarHearsThroughOneDoorAndNothingListensWithMotionReduced() {
        fun main(path: String) = File("src/main/kotlin/dev/phosphor/mobil3/$path").readText()
        val console = main("ui/Console.kt")
        assertTrue("bar.signal.step(dt, t, flowing, if (reduced) BarSignal.UNHEARD else level())" in console)
        assertTrue("level: () -> Float = { BarSignal.UNHEARD }," in console)
        assertTrue("level = actions::barLevel," in main("ui/PhosphorScreen.kt").substringAfter("Console("))
        assertTrue("fun barLevel(): Float = BarSignal.UNHEARD" in main("ui/PhosphorScreen.kt"))
        val activity = main("MainActivity.kt")
        assertTrue("override fun barLevel(): Float = PhosphorNative.barLevelSinceLastRead()" in activity)
        // One reader: a read empties the hold.
        val readers = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }
            .sumOf { Regex("barLevelSinceLastRead\\(\\)").findAll(it.readText()).count() }
        assertEquals(2, readers) // the declaration and the one call
        assertTrue("external fun barLevelSinceLastRead(): Float" in main("PhosphorNative.kt"))
        // The room's tower pulses on the same beat as the key's.
        assertTrue("beatAt = frame.beatAt()," in main("ui/SourceRoom.kt"))
    }
}
