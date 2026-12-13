package dev.phosphor.mobil3

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.CompletableFuture
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

// Mic → the beam ("room" mode). Foreground-app scope only for now (no FGS); the watching
// use case keeps the app in front. Stereo because XY needs two channels; a phone that sends
// one voice on both is told once per start (`onMono`, measured by `MonoCheck`).
class MicController(
    private val onMono: () -> Unit = {},
    private val onRecordingChanged: (Boolean) -> Unit = {},
) {
    @Volatile private var running = false
    private var record: AudioRecord? = null
    private var reader: Thread? = null
    private var ownsRing = false
    private var generation = 0L
    private var stopped = CompletableFuture.completedFuture<String?>(null)

    @SuppressLint("MissingPermission") // caller gates on RECORD_AUDIO
    fun start(
        onStarted: (String?) -> Unit,
        isCurrent: () -> Boolean,
        onFailed: (String) -> Unit = {},
    ) {
        if (!isCurrent()) return
        if (running) {
            onStarted(null)
            return
        }
        val request = ++generation
        val previous = owner
        if (previous != null && previous !== this) {
            previous.stop()
            stopped = previous.stopped
        }
        owner = this
        if (!stopped.isDone) {
            stopped.thenAccept { error ->
                main.post {
                    if (generation == request) {
                        if (error == null) start(onStarted, isCurrent, onFailed) else if (isCurrent()) onStarted(error)
                    }
                }
            }
            return
        }
        stopped.getNow(null)?.let { error ->
            Log.e("phosphor-mobil3", "mic remains stopped: $error")
            onStarted(error)
            return
        }
        val rec = try {
            val fmt = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(48_000)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build()
            val min = AudioRecord.getMinBufferSize(
                48_000, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_FLOAT
            ).coerceAtLeast(48_000 * 2 * 4 / 10)
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(fmt)
                .setBufferSizeInBytes(min)
                .build()
        } catch (error: RuntimeException) {
            if (owner === this) owner = null
            onStarted("Microphone could not open: ${error.message}. Check microphone permission and retry")
            return
        }
        record = rec
        val error = startMicRecording(
            initialized = { rec.state == AudioRecord.STATE_INITIALIZED },
            startRecording = { rec.startRecording() },
            recording = { rec.recordingState == AudioRecord.RECORDSTATE_RECORDING },
            armScope = {
                PhosphorNative.deckSetPaused(true)
                ownsRing = true
                PhosphorNative.setRingActive(true)
            },
        )
        if (error != null) {
            stop()
            onStarted(error)
            return
        }
        running = true
        try {
            reader = Thread {
                val chunk = FloatArray(48_000 / 100 * 2) // 10 ms stereo
                val mono = MonoCheck()
                readSourceSamples(
                    running = { running },
                    read = { rec.read(chunk, 0, chunk.size, AudioRecord.READ_BLOCKING) },
                    push = { n ->
                        PhosphorNative.pushCaptureSamples(chunk, n)
                        mono.feed(chunk, n)?.let { gap ->
                            Log.i("phosphor-mobil3", "mic channels differ by ${(gap * 10).roundToInt() / 10.0} dB")
                            if (MonoCheck.isMono(gap)) main.post { if (owner === this && record === rec && running) onMono() }
                        }
                    },
                    failed = { error -> main.post {
                        retireSourceReaderFailure(
                            // Recorder identity fences replacement. cancelStart may advance the
                            // request generation without retiring this still-live recorder.
                            isCurrent = { owner === this && record === rec && running },
                            stop = {
                                Log.e("phosphor-mobil3", "microphone reader failed", error)
                                stop()
                            },
                            publishFailure = {
                                onFailed("Microphone stopped. Check microphone permission and the audio route, then select built-in mic again")
                            },
                        )
                    } },
                )
            }.also { it.start() }
        } catch (error: RuntimeException) {
            stop()
            onStarted("Microphone reader could not start: ${error.message}. Stop the source and retry")
            return
        }
        onRecordingChanged(true)
        Log.i("phosphor-mobil3", "mic capture running")
        onStarted(null)
    }

    fun cancelStart() { ++generation }
    internal fun isRecording(): Boolean = owner === this && running
    internal fun ownsSource(): Boolean = owner === this && (record != null || !stopped.isDone)

    fun stop() {
        ++generation
        running = false
        onRecordingChanged(false)
        val oldRecord = record
        if (oldRecord == null && (!stopped.isDone || stopped.getNow(null) == null)) return
        if (oldRecord == null && stopped.getNow(null) != ReaderStop.TIMEOUT) return
        val oldReader = reader
        val ownedRing = ownsRing
        ownsRing = false
        record = null
        val completion = CompletableFuture<String?>()
        stopped = completion
        Thread({
            val error = ReaderStop.finish(
                reader = oldReader,
                stop = { if (oldRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) oldRecord.stop() },
                release = { oldRecord?.release() },
                cleanup = { cleanupOwnedSource(ownedRing) { PhosphorNative.setRingActive(false) } },
            )
            main.post {
                if (error == null && owner === this && record == null) owner = null
                completion.complete(error)
                if (error != null) Log.e("phosphor-mobil3", "mic stop: $error")
            }
        }, "mic-stop").start()
    }

    companion object {
        private val main = Handler(Looper.getMainLooper())
        // Only a stop rendezvous. The activity's controller still owns AudioRecord and start.
        private var owner: MicController? = null
        internal fun quiescent() = owner == null

        fun stopForLocal(requestId: Long, reply: (Long, String?, Boolean) -> Unit) {
            val stop = {
                val current = owner
                if (current == null) {
                    reply(requestId, null, false)
                } else {
                    current.stop()
                    current.stopped.thenAccept { error ->
                        if (error == null && owner === current && current.record == null) owner = null
                        reply(requestId, error, true)
                    }
                }
            }
            if (Looper.myLooper() == main.looper) stop() else main.post { stop() }
        }
    }
}

/** Ben's words for it, 2026-12-11: a small pop up warning (android native, brief). */
internal const val MONO_NOTICE = "Mic is mono, :( scope"

/**
 * Says once whether interleaved stereo is one voice on both channels. It listens to half a second
 * of frames that are not digital silence and compares the energy of L-R with that of L+R. Two
 * real microphones differ by a few dB; a copied channel differs by nothing.
 */
internal class MonoCheck(private val rate: Int = 48_000) {
    private var heard = 0
    private var diff = 0.0
    private var sum = 0.0
    private var decided = false

    /** The gap in dB on the one call that decides, null before and after it. */
    fun feed(chunk: FloatArray, n: Int): Double? {
        if (decided) return null
        var i = 0
        while (i + 1 < n) {
            val l = chunk[i]
            val r = chunk[i + 1]
            if (abs(l) + abs(r) > FLOOR) {
                val d = (l - r).toDouble()
                val s = (l + r).toDouble()
                diff += d * d
                sum += s * s
                heard++
            }
            i += 2
        }
        if (heard < rate / 2) return null
        decided = true
        return 10 * log10((diff + TINY) / (sum + TINY))
    }

    companion object {
        const val FLOOR = 1e-5f
        const val MONO_DB = -30.0
        private const val TINY = 1e-20
        fun isMono(gapDb: Double) = gapDb <= MONO_DB
    }
}

/** The real capture readers share this loop. A terminal read dispatches once, then exits. */
internal fun readSourceSamples(
    running: () -> Boolean,
    read: () -> Int,
    push: (Int) -> Unit,
    failed: (RuntimeException) -> Unit,
) {
    try {
        while (running()) {
            val count = read()
            if (count < 0) throw IllegalStateException("AudioRecord read failed: $count")
            if (running() && count > 0) push(count)
        }
    } catch (error: RuntimeException) {
        failed(error)
    }
}

/** Called on the owner's main thread after a reader reports failure. */
internal fun retireSourceReaderFailure(
    isCurrent: () -> Boolean,
    stop: () -> Unit,
    publishFailure: () -> Unit = {},
) {
    if (isCurrent()) {
        stop()
        publishFailure()
    }
}
