package dev.phosphor.mobil3

import android.content.Context
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.json.JSONObject

/** One owner thread, fixed pipes, no privileged Process.destroy or asynchronous PCM queue. */
internal class RootCaptureSession(private val context: Context, val mode: Int = 2) {
    val generation = generations.incrementAndGet()
    val completion = CompletableFuture<Result>()
    @Volatile private var stopRequested = false
    @Volatile var live = false
        private set
    @Volatile var frames = 0L
        private set
    @Volatile var lastPcmAt = 0L
        private set
    data class Result(val error: String?, val cleanup: Boolean, val authorized: Boolean = false, val progress: Long = 0)

    fun requestStop() { stopRequested = true }
    /** A retired helper never blocks the next start: the next helper unregisters a mix it left behind. */
    fun awaitStop(): String? = try {
        completion.get(8, TimeUnit.SECONDS)
        null
    } catch (_: Exception) { "Root helper did not retire within eight seconds. Source replacement is blocked" }

    fun run(ready: () -> Unit = {}, samples: (ShortArray, FloatArray) -> Unit = { _, _ -> }, idle: () -> Unit = {}) {
        var child: java.lang.Process? = null
        var lease = false
        var gotReady = false
        var helper: JSONObject? = null
        var final: JSONObject? = null
        var evidence = false
        var exit: Int? = null
        var failure: String? = null
        var protocolFailed = false
        var stopAt: Long? = null
        val decoder = RootAudioProtocol.Decoder()
        val stream = RootAudioProtocol.Stream(Process.myUid(), BuildConfig.ROOT_AUDIO_BUILD, generation, mode)
        val normalizer = RootPcmNormalizer()
        val started = SystemClock.elapsedRealtime()
        var nextHeartbeat = started + 250
        var lastProgress = started
        var idleShown = false
        fun control(kind: Int) {
            child?.outputStream?.apply { write(RootAudioProtocol.control(kind, generation)); flush() }
        }
        val chunk = ByteArray(16384)
        fun consume() {
            val p = child ?: return
            var bytes = 0
            // Whole blocks per call: one byte per call fell behind the music and filled the pipe.
            while (bytes < 262144) {
                val ready = p.inputStream.available()
                if (ready <= 0) break
                val got = p.inputStream.read(chunk, 0, minOf(ready, chunk.size))
                if (got <= 0) break
                bytes += got
                for (at in 0 until got) {
                    val frame = decoder.byte(chunk[at].toInt() and 0xff) ?: continue
                    when (frame.first) {
                        11 -> {
                            check(mode != 1 && !gotReady && helper == null && final == null) { "Duplicate or stale root READY" }
                            val data = RootAudioProtocol.helper(frame.second, Process.myUid(), BuildConfig.ROOT_AUDIO_BUILD, generation, mode)
                            check(data.getString("stage") == "ready" && data.getInt("sample_rate") == 48000 && data.getInt("channels") == 2 && data.getInt("encoding") == 2 && data.getInt("route_flags") == 3) { "Root actual format or render route mismatch" }
                            gotReady = true
                            lastProgress = SystemClock.elapsedRealtime()
                            if (!stopRequested) { live = true; ready(); control(if (stopRequested) 3 else 2) } else control(3)
                        }
                        12 -> {
                            check(helper == null && final == null && mode != 1) { "Duplicate root RESULT" }
                            helper = RootAudioProtocol.helper(frame.second, Process.myUid(), BuildConfig.ROOT_AUDIO_BUILD, generation, mode)
                            live = false
                        }
                        13 -> {
                            check(!evidence && final == null) { "Duplicate root evidence" }
                            val data = JSONObject(frame.second.toString(Charsets.UTF_8))
                            check(data.getLong("generation") == generation) { "Native generation mismatch" }
                            evidence = true
                        }
                        14 -> {
                            check(final == null) { "Duplicate root FINAL" }
                            val data = JSONObject(frame.second.toString(Charsets.UTF_8))
                            // Before SELECT/setup succeeds, native can only report an error, never authorization.
                            check(data.optLong("generation", generation) == generation &&
                                (data.has("generation") || data.optString("status") == "error")) { "Native final generation mismatch" }
                            final = data
                            live = false
                        }
                        15 -> {
                            check(gotReady && helper == null && final == null && mode in 2..3) { "PCM outside root session" }
                            val pcm = stream.pcm(frame.second)
                            lastProgress = SystemClock.elapsedRealtime()
                            if (!stopRequested) {
                                val normalized = normalizer.convert(pcm)
                                samples(pcm, normalized)
                                frames += pcm.size / 2
                                lastPcmAt = lastProgress
                                idleShown = false
                            }
                        }
                        16 -> {
                            check(gotReady && helper == null && final == null && mode in 2..3) { "Progress outside root session" }
                            stream.progress(frame.second)
                            lastProgress = SystemClock.elapsedRealtime()
                            if (!stopRequested && lastProgress - lastPcmAt > 1000 && !idleShown) { idleShown = true; idle() }
                        }
                        else -> error("Unknown root pipe frame")
                    }
                }
            }
            var errors = 0
            while (p.errorStream.available() > 0 && errors++ < 8192) p.errorStream.read()
        }
        try {
            check(mode == 1 || mode == 2 || (BuildConfig.DEBUG && mode == 3)) { "Unsupported fixed product mode" }
            RootHelperLease.acquire(heals = true); lease = true
            check(!stopRequested) { "Root request retired before launch" }
            RootHelperCode.stage(context)
            val executable = File(context.applicationInfo.nativeLibraryDir, "libphosphor_root_launcher.so")
            check(executable.isFile && executable.canExecute()) { "Installed root launcher is unavailable. Reinstall the exact packaged app" }
            val process = ProcessBuilder(executable.absolutePath).apply { environment().clear() }.start()
            child = process
            process.outputStream.apply { write(RootAudioProtocol.select(generation, mode)); flush() }
            nextHeartbeat = SystemClock.elapsedRealtime() + 250
            while (exit == null) {
                try { consume() } catch (error: Exception) { protocolFailed = true; throw error }
                if (process.waitFor(1, TimeUnit.MILLISECONDS)) { consume(); decoder.eof(); exit = process.exitValue(); break }
                val now = SystemClock.elapsedRealtime()
                if (stopRequested && stopAt == null) { stopAt = now; live = false; control(3) }
                if (now >= nextHeartbeat && final == null) { control(1); nextHeartbeat = now + 250 }
                check(stopAt?.let { now - it <= 7500 } ?: true) { "Root stop deadline exceeded" }
                check(gotReady || now - started < 12000) { "Root authorization or startup timed out" }
                check(!gotReady || helper != null || now - lastProgress < 4500) { "Root helper read loop stopped progressing" }
                if (mode == 3) check(now - started < 18000) { "Controlled product deadline exceeded" }
                SystemClock.sleep(5)
            }
        } catch (error: Exception) {
            stopRequested = true
            val cause = error.message ?: error.javaClass.simpleName
            failure = cause
            protocolFailed = protocolFailed || cause.contains("frame", true) || cause.contains("generation", true) || cause.contains("sequence", true)
            live = false
            runCatching { control(3) }
        } finally {
            live = false
            // EOF retires the privileged supervisor even if STOP could not be written.
            runCatching { child?.outputStream?.close() }
            val deadline = minOf(SystemClock.elapsedRealtime() + 7500, stopAt?.plus(7500) ?: Long.MAX_VALUE)
            val process = child
            while (process != null && exit == null && SystemClock.elapsedRealtime() < deadline) {
                runCatching { consume() }.onFailure { protocolFailed = true; failure = failure ?: it.message }
                if (process.waitFor(5, TimeUnit.MILLISECONDS)) {
                    runCatching { consume(); decoder.eof() }.onFailure { protocolFailed = true }
                    exit = process.exitValue()
                }
            }
            runCatching { child?.inputStream?.close() }
            runCatching { child?.errorStream?.close() }
            val reaped = final?.optBoolean("cleanup_confirmed") == true && final?.optBoolean("killed", true) == false && exit != null
            val cleanup = child == null || (!protocolFailed && reaped &&
                (final?.optBoolean("child_started", true) == false || helper?.optBoolean("cleanup_confirmed") == true))
            val authorized = mode == 1 && cleanup && evidence && exit == 0 && final?.optBoolean("authorized") == true && final?.optString("status") == "ok"
            // The root side's own reason leads. A broken pipe on this side is only how its hang-up arrives.
            if (final?.optString("status") != "ok") failure = listOfNotNull(final?.optString("error")?.takeIf { it.isNotBlank() }, failure)
                .joinToString(" · ").ifEmpty { "Root helper ended without a confirmed result" }
            if (failure == null && helper?.optString("status") == "error") failure = helper?.optString("error")
            if (lease) RootHelperLease.release(cleanup, healed = gotReady)
            completion.complete(Result(failure, cleanup, authorized, stream.progressSequence))
        }
    }

    companion object { private val generations = AtomicLong(SystemClock.elapsedRealtime().coerceAtLeast(1)) }
}
