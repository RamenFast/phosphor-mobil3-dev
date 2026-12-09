package dev.phosphor.mobil3

import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertSame

class PhoneDecodeTest {
    private fun le(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

    @Test
    fun headerIsACanonical16BitWav() {
        val header = PhoneDecode.wavHeader(sampleRate = 48_000, channels = 2, dataBytes = 1_000)
        assertEquals(44, header.size)
        val read = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(header, 0, 4, Charsets.US_ASCII))
        assertEquals(1_036, read.getInt(4))
        assertEquals("WAVEfmt ", String(header, 8, 8, Charsets.US_ASCII))
        assertEquals(16, read.getInt(16))
        assertEquals(1, read.getShort(20).toInt())
        assertEquals(2, read.getShort(22).toInt())
        assertEquals(48_000, read.getInt(24))
        assertEquals(192_000, read.getInt(28))
        assertEquals(4, read.getShort(32).toInt())
        assertEquals(16, read.getShort(34).toInt())
        assertEquals("data", String(header, 36, 4, Charsets.US_ASCII))
        assertEquals(1_000, read.getInt(40))
    }

    @Test
    fun headerRefusesShapesTheDeckWasNotPromised() {
        assertFails { PhoneDecode.wavHeader(48_000, 3, 0) }
        assertFails { PhoneDecode.wavHeader(0, 2, 0) }
        assertFails { PhoneDecode.wavHeader(48_000, 2, PhoneDecode.MAX_WAV_BYTES + 1) }
    }

    @Test
    fun budgetKeepsTheReserveAndStaysInsideAWav() {
        assertEquals(0, PhoneDecode.budget(0))
        assertEquals(0, PhoneDecode.budget(PhoneDecode.RESERVE_BYTES))
        assertEquals(1_000, PhoneDecode.budget(PhoneDecode.RESERVE_BYTES + 1_000))
        assertEquals(PhoneDecode.MAX_WAV_BYTES, PhoneDecode.budget(Long.MAX_VALUE))
    }

    @Test
    fun estimateIsAMinuteOfStereoAt48k() {
        assertEquals(44 + 60L * 48_000 * 4, PhoneDecode.estimate(60_000_000, 48_000, 2))
        assertEquals(44, PhoneDecode.estimate(-5, 48_000, 2))
    }

    @Test
    fun sixteenBitStereoAndMonoPassThroughUntouched() {
        val stereo = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        assertSame(stereo, PhoneDecode.pcm16(stereo, PhoneDecode.Shape(44_100, 2, float = false)))
        val mono = byteArrayOf(1, 2, 3, 4)
        assertSame(mono, PhoneDecode.pcm16(mono, PhoneDecode.Shape(8_000, 1, float = false)))
    }

    @Test
    fun aTornLastFrameIsDropped() {
        val torn = byteArrayOf(1, 2, 3, 4, 5, 6, 7)
        assertContentEquals(byteArrayOf(1, 2, 3, 4), PhoneDecode.pcm16(torn, PhoneDecode.Shape(44_100, 2, float = false)))
    }

    @Test
    fun floatBecomesSixteenBitAndClips() {
        val raw = le(20).putFloat(0f).putFloat(1f).putFloat(-1f).putFloat(4f).putFloat(Float.NaN).array()
        val out = ByteBuffer.wrap(PhoneDecode.pcm16(raw, PhoneDecode.Shape(48_000, 1, float = true)))
            .order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(listOf(0, 32_767, -32_767, 32_767, 0), List(5) { out.getShort(it * 2).toInt() })
    }

    @Test
    fun surroundKeepsFrontLeftAndFrontRight() {
        val raw = le(24)
        for (frame in 0 until 2) for (channel in 0 until 6) raw.putShort((frame * 10 + channel).toShort())
        val shape = PhoneDecode.Shape(48_000, 6, float = false)
        assertEquals(2, shape.outChannels)
        val out = ByteBuffer.wrap(PhoneDecode.pcm16(raw.array(), shape)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(listOf(0, 1, 10, 11), List(4) { out.getShort(it * 2).toInt() })
    }
}
