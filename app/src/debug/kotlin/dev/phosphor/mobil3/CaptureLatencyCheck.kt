package dev.phosphor.mobil3

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import java.io.File
import java.time.Instant
import java.util.Random
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/**
 * Debug-only. Times clicks from this app's own AudioTrack to the seam where captured audio
 * enters the scope ring, for whichever capture the app already runs. It starts and stops
 * no capture, so the same code measures standard capture and root capture.
 */
internal object CaptureLatencyCheck {
    external fun nativeClickArm()
    external fun nativeClickElapsed(): Long

    private const val RATE = 48_000
    private const val BLOCK = 480 // 10 ms
    private const val CLICKS = 40

    fun run(context: Context) {
        val report = JSONObject().put("tool", "pm3-capture-latency").put("ts", Instant.now().toString())
            .put("build_commit", BuildConfig.BUILD_COMMIT)
        var track: AudioTrack? = null
        try {
            val owner = CompletableFuture<String?>()
            Handler(Looper.getMainLooper()).post {
                owner.complete(if (!CaptureService.ownsCapture()) null else if (CaptureService.rootOwned()) "root" else "standard")
            }
            val backend = checkNotNull(owner.get(3, TimeUnit.SECONDS)) { "No capture is running. Start one in the app first" }
            report.put("backend", backend)
            val manager = context.getSystemService(AudioManager::class.java)
            check(manager.mode == AudioManager.MODE_NORMAL && !manager.isMusicActive) { "A call or player is active. Retry when idle" }
            val out = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT))
                .build()
            track = out
            report.put("track_buffer_frames", out.bufferSizeInFrames)
            val silence = ShortArray(BLOCK * 2)
            val click = ShortArray(BLOCK * 2)
            val stamp = AudioTimestamp()
            val random = Random(1)
            var written = 0L
            fun put(block: ShortArray) {
                check(out.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING) == block.size) { "Click track refused a write" }
                written += BLOCK
            }
            out.play()
            repeat(50) { put(silence) } // half a second, so the track's timestamps settle
            val speaker = ArrayList<Double>()
            val write = ArrayList<Double>()
            var missed = 0
            repeat(CLICKS) {
                repeat(15 + random.nextInt(10)) { put(silence) }
                val offset = random.nextInt(BLOCK - 48)
                click.fill(0)
                for (i in 0 until 48) { // 1 ms at a fifth of full scale
                    val v: Short = if ((i / 6) % 2 == 0) 6553 else -6553
                    click[(offset + i) * 2] = v
                    click[(offset + i) * 2 + 1] = v
                }
                val frame = written + offset
                val armed = System.nanoTime()
                nativeClickArm()
                put(click)
                var elapsed = -1L
                var waited = 0
                while (elapsed < 0 && waited < 40) { put(silence); waited++; elapsed = nativeClickElapsed() }
                if (elapsed < 0 || !out.getTimestamp(stamp)) { missed++; return@repeat }
                val played = stamp.nanoTime + (frame - stamp.framePosition) * 1_000_000_000L / RATE
                speaker += (armed + elapsed - played) / 1e6
                write += elapsed / 1e6
            }
            report.put("clicks", CLICKS).put("missed", missed)
                .put("after_write_ms", summary(write)).put("vs_speaker_ms", summary(speaker))
            check(missed < CLICKS / 4) { "Too many clicks never reached the capture" }
            report.put("status", "ok")
        } catch (error: Exception) {
            report.put("status", "error").put("error", error.message ?: error.toString())
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
            File(context.filesDir, "capture-latency.json").writeText(report.toString())
        }
    }

    private fun summary(values: List<Double>): JSONObject {
        val sorted = values.sorted()
        fun at(q: Double) = if (sorted.isEmpty()) JSONObject.NULL else sorted[((sorted.size - 1) * q).toInt()]
        return JSONObject().put("median", at(0.5)).put("p10", at(0.1)).put("p90", at(0.9))
            .put("values", JSONArray(values.map { Math.round(it * 100) / 100.0 }))
    }
}
