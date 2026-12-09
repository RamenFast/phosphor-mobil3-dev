package dev.phosphor.mobil3

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The deck reads most audio by itself. For a file it refuses (Opus, AMR), the phone's own
 * decoders get one try: the file becomes a 16-bit WAV in the staged folder and the deck plays that.
 */
internal object PhoneDecode {
    const val HEADER_BYTES = 44

    /** Free space that must remain after a conversion. */
    const val RESERVE_BYTES = 256L * 1024 * 1024

    /** A WAV counts its bytes in 32 bits; stay well inside. About three hours of 48 kHz stereo. */
    const val MAX_WAV_BYTES = 2_000_000_000L

    /** A conversion still running after this long says so once. */
    const val SLOW_MS = 2_000L

    enum class Outcome { WAV, NO_AUDIO, NO_SPACE, CANCELLED, FAILED }

    /** What the decoder hands back: [float] means 32-bit float samples, otherwise 16-bit. */
    data class Shape(val sampleRate: Int, val channels: Int, val float: Boolean) {
        val outChannels: Int get() = channels.coerceIn(1, 2)
    }

    /** The largest WAV allowed with [freeBytes] free; 0 means do not start. */
    fun budget(freeBytes: Long): Long = (freeBytes - RESERVE_BYTES).coerceIn(0, MAX_WAV_BYTES)

    /** The WAV's size for a track of [durationUs]. */
    fun estimate(durationUs: Long, sampleRate: Int, outChannels: Int): Long =
        HEADER_BYTES + durationUs.coerceAtLeast(0) / 1000 * sampleRate / 1000 * outChannels * 2

    fun wavHeader(sampleRate: Int, channels: Int, dataBytes: Long): ByteArray {
        require(sampleRate > 0 && channels in 1..2) { "unsupported WAV shape" }
        require(dataBytes in 0..MAX_WAV_BYTES) { "WAV data out of range" }
        val block = channels * 2
        return ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt((dataBytes + HEADER_BYTES - 8).toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(sampleRate * block)
            putShort(block.toShort())
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes.toInt())
        }.array()
    }

    /**
     * Decoder output to 16-bit little-endian with one or two channels. More than two
     * channels keep the first two (front left, front right); a torn last frame is dropped.
     */
    fun pcm16(raw: ByteArray, shape: Shape): ByteArray {
        val sample = if (shape.float) 4 else 2
        val frame = sample * shape.channels
        val frames = raw.size / frame
        if (!shape.float && shape.channels <= 2) {
            return if (raw.size == frames * frame) raw else raw.copyOf(frames * frame)
        }
        val keep = shape.outChannels
        val source = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteBuffer.allocate(frames * keep * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until frames) {
            for (c in 0 until keep) {
                val at = f * frame + c * sample
                out.putShort(
                    if (shape.float) {
                        val value = source.getFloat(at)
                        if (value.isNaN()) 0 else (value.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    } else source.getShort(at),
                )
            }
        }
        return out.array()
    }
}

private fun shapeOf(format: MediaFormat): PhoneDecode.Shape {
    val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
        format.getInteger(MediaFormat.KEY_PCM_ENCODING)
    } else AudioFormat.ENCODING_PCM_16BIT
    check(encoding == AudioFormat.ENCODING_PCM_16BIT || encoding == AudioFormat.ENCODING_PCM_FLOAT) {
        "decoder output encoding $encoding"
    }
    return PhoneDecode.Shape(
        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
        float = encoding == AudioFormat.ENCODING_PCM_FLOAT,
    )
}

/**
 * Decode [source]'s first audio track into a WAV at [destination]. Anything but
 * [PhoneDecode.Outcome.WAV] leaves no file behind. [current] turning false stops it within a
 * few milliseconds; [slow] is called once if it runs longer than [PhoneDecode.SLOW_MS].
 */
internal fun decodeWithPhone(
    source: File,
    destination: File,
    freeBytes: Long,
    current: () -> Boolean,
    slow: () -> Unit,
): PhoneDecode.Outcome {
    val outcome = runCatching { decodeToWav(source, destination, PhoneDecode.budget(freeBytes), current, slow) }
        .getOrDefault(PhoneDecode.Outcome.FAILED)
    if (outcome != PhoneDecode.Outcome.WAV) destination.delete()
    return outcome
}

private fun decodeToWav(
    source: File,
    destination: File,
    budget: Long,
    current: () -> Boolean,
    slow: () -> Unit,
): PhoneDecode.Outcome {
    if (budget <= PhoneDecode.HEADER_BYTES) return PhoneDecode.Outcome.NO_SPACE
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(source.absolutePath)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return PhoneDecode.Outcome.NO_AUDIO
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return PhoneDecode.Outcome.NO_AUDIO
        if (format.containsKey(MediaFormat.KEY_DURATION) && format.containsKey(MediaFormat.KEY_SAMPLE_RATE) &&
            format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
        ) {
            val expected = PhoneDecode.estimate(
                format.getLong(MediaFormat.KEY_DURATION),
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2),
            )
            if (expected > budget) return PhoneDecode.Outcome.NO_SPACE
        }
        extractor.selectTrack(track)
        val decoder = MediaCodec.createDecoderByType(mime).also { codec = it }
        decoder.configure(format, null, null, 0)
        decoder.start()
        destination.parentFile?.mkdirs()
        RandomAccessFile(destination, "rw").use { out ->
            out.setLength(0)
            out.write(ByteArray(PhoneDecode.HEADER_BYTES))
            val info = MediaCodec.BufferInfo()
            val started = SystemClock.elapsedRealtime()
            var shape: PhoneDecode.Shape? = null
            var written = 0L
            var inputDone = false
            var told = false
            var quiet = 0
            while (true) {
                if (!current()) return PhoneDecode.Outcome.CANCELLED
                if (!told && SystemClock.elapsedRealtime() - started > PhoneDecode.SLOW_MS) {
                    told = true
                    slow()
                }
                if (!inputDone) {
                    val slot = decoder.dequeueInputBuffer(DEQUEUE_US)
                    if (slot >= 0) {
                        val size = extractor.readSampleData(decoder.getInputBuffer(slot) ?: return PhoneDecode.Outcome.FAILED, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(slot, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val slot = decoder.dequeueOutputBuffer(info, DEQUEUE_US)
                if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val next = shapeOf(decoder.outputFormat)
                    if (written > 0 && next != shape) return PhoneDecode.Outcome.FAILED
                    shape = next
                } else if (slot >= 0) {
                    quiet = 0
                    if (info.size > 0) {
                        val now = shape ?: shapeOf(decoder.outputFormat).also { shape = it }
                        val buffer = decoder.getOutputBuffer(slot) ?: return PhoneDecode.Outcome.FAILED
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val pcm = PhoneDecode.pcm16(ByteArray(info.size).also { buffer.get(it) }, now)
                        if (PhoneDecode.HEADER_BYTES + written + pcm.size > budget) return PhoneDecode.Outcome.NO_SPACE
                        out.write(pcm)
                        written += pcm.size
                    }
                    decoder.releaseOutputBuffer(slot, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (inputDone && ++quiet > QUIET_PASSES) {
                    return PhoneDecode.Outcome.FAILED
                }
            }
            val done = shape
            if (done == null || written == 0L) return PhoneDecode.Outcome.NO_AUDIO
            out.seek(0)
            out.write(PhoneDecode.wavHeader(done.sampleRate, done.outChannels, written))
        }
        return PhoneDecode.Outcome.WAV
    } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
    }
}

private const val DEQUEUE_US = 10_000L

/** Passes with no output after the last input was queued before the decoder counts as stuck (about 5 s). */
private const val QUIET_PASSES = 500
