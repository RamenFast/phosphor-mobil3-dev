package dev.phosphor.mobil3.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Shared screen state for the activity and transient Compose chrome. */
class ScopeUiState {
    var room by mutableStateOf(Blossom)
    var modeIndex by mutableIntStateOf(1)
    var randomModeArmed by mutableStateOf(false)
    var randomBanModes by mutableStateOf(setOf<Int>())
    var beamIndex by mutableIntStateOf(7)
    /** The colour die: armed, it rolls a preset now and again on every new track. */
    var lightRandomArmed by mutableStateOf(false)
    /** RECORD ON STARTUP: as the app opens with nothing playing, start capture, which asks. */
    var captureOnStartup by mutableStateOf(false)
    var fpsValue by mutableIntStateOf(0)
    var oversample by mutableIntStateOf(1)

    var sourceLabel by mutableStateOf("no source")
    var captureStatus by mutableStateOf("")
    var captureFix by mutableStateOf("")
    var live by mutableStateOf(false)
    var captureMetadataAccess by mutableStateOf(false)
    var captureCanPlay by mutableStateOf(false)
    var captureCanNext by mutableStateOf(false)
    var captureCanPrevious by mutableStateOf(false)
    /** Capture mirrors another app's session, so the console offers a key back to that app. */
    var captureCanOpenPlayer by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var trackTitle by mutableStateOf<String?>(null)
    var trackArtist by mutableStateOf<String?>(null)
    var artwork by mutableStateOf<ByteArray?>(null)
    var queueTitles by mutableStateOf<List<String>>(emptyList())
    var queueIndex by mutableIntStateOf(0)

    var seekable by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)

    var gain by mutableFloatStateOf(1.8332275f)
    var beamEnergy by mutableFloatStateOf(8.0f)
    var glow by mutableFloatStateOf(0.7f)
    var grid by mutableStateOf(false)
    var gridData by mutableStateOf(GridData.DEFAULT)
    var gridDataAuto by mutableStateOf(GridData.AUTO_DEFAULT)
    var gridReading by mutableStateOf<GridData.Reading?>(null)
    /** SCOPE BORDER and SONG BORDER: 0 on, 1 auto, 2 off; and how far the song that is on has gone. */
    var scopeBorder by mutableIntStateOf(ScopeBorder.DEFAULT)
    var songBorder by mutableIntStateOf(ScopeBorder.DEFAULT)
    var scopeBorderColor by mutableIntStateOf(ScopeBorder.GRAY)
    var songBorderColor by mutableIntStateOf(ScopeBorder.SONG_GRAY)
    /** Whose color a finger is picking now: 1 the scope's border, 2 the song's, 0 neither. */
    internal var borderPicking by mutableIntStateOf(0)
    internal var songReach by mutableStateOf<SongReach?>(null)
    var channelMarks by mutableStateOf(ChannelMarks.DEFAULT)
    var beamRandomArmed by mutableStateOf(false)
    var beamRandomLo by mutableFloatStateOf(6.0f)
    var beamRandomHi by mutableFloatStateOf(20.0f)
    var glowRandomArmed by mutableStateOf(false)
    var glowRandomLo by mutableFloatStateOf(0.30f)
    var glowRandomHi by mutableFloatStateOf(0.90f)
    var autoGain by mutableStateOf(true)
    var localAutoGain by mutableStateOf(true)
    var noSignal by mutableStateOf(false)
    var hudMode by mutableIntStateOf(1)
    var hudControlStatus by mutableStateOf("")
    var hudLine by mutableStateOf("")
    var bandMode by mutableIntStateOf(1)
    var fullscreen by mutableStateOf(true)
    /** Split screen or a floating window, where Android may keep its bars over the app. */
    var sharedScreen by mutableStateOf(false)
    var fixedBrightness by mutableStateOf(FixedBrightnessPolicy.DEFAULT_ON)
    var fixedBrightnessLevel by mutableFloatStateOf(FixedBrightnessPolicy.DEFAULT_LEVEL)
    var hdrBeam by mutableStateOf(HdrBeamPolicy.DEFAULT_ON)
    var hdrBoost by mutableFloatStateOf(HdrBeamPolicy.DEFAULT_BOOST)
    /** What the renderer reports (HdrBeamPolicy.STATE_*), and the screen's live headroom. */
    var hdrState by mutableIntStateOf(HdrBeamPolicy.STATE_UNKNOWN)
    var hdrHeadroom by mutableFloatStateOf(1f)
    var lingerBackground by mutableStateOf(false)
    var doubleTapPlayback by mutableStateOf(true)
    /** The song's place on the bar, and whether its key stands open to the length too. */
    var trackTime by mutableStateOf(true)
    var trackTimeOpen by mutableStateOf(false)
    var pipAutoEnter by mutableStateOf(dev.phosphor.mobil3.PictureInPicturePolicy.DEFAULT)
    private var keepControls by mutableStateOf(ControlsVisibilityPolicy.DEFAULT)
    var controlsVisibilityRevision by mutableLongStateOf(0L)
        private set
    var controlsAlwaysVisible: Boolean
        get() = keepControls
        set(value) {
            if (value != keepControls) {
                keepControls = value
                controlsVisibilityRevision++
            }
        }
    var systemRotationLocked by mutableStateOf(true)
    var rotationPresentation by mutableStateOf(RotationDetent.Presentation())
    val uprightQuadrant: Int get() = rotationPresentation.uprightQuadrant
    val chromeQuadrant: Int get() = rotationPresentation.chromeQuadrant
    var viewLock by mutableStateOf(false)
    var calDate by mutableStateOf("")
    var amoledCaptionSeen by mutableStateOf(false)
var bestiaryFound by mutableStateOf(false)
    /** The deck's sound came from OPEN FOLDER, not OPEN FILE. */
    var deckFolder by mutableStateOf(false)
    var rootCaptureEnabled by mutableStateOf(false)
    var rootCaptureBusy by mutableStateOf(false)
    var rootCaptureStatus by mutableStateOf("")
    var captureRoot by mutableStateOf(false)
    var pip by mutableStateOf(false)
    var settingsTransferStatus by mutableStateOf("")

    var customColors by mutableStateOf(
        listOf(
            androidx.compose.ui.graphics.Color(0xFF6BFF8C),
            androidx.compose.ui.graphics.Color(0xFF35BFFF),
            androidx.compose.ui.graphics.Color(0xFFFF4CE1),
        )
    )
    var customCount by mutableIntStateOf(0)
    var cycleSeconds by mutableFloatStateOf(3.0f)
    var cyclePerTrack by mutableStateOf(false)
    var cycleOn by mutableStateOf(true)

    private var randomModeRequest: (() -> Unit)? = null
    fun bindRandomModeRequest(request: () -> Unit) { randomModeRequest = request }
    fun requestRandomMode() { randomModeRequest?.invoke() }

    val modeLabel: String get() = scopeMode(modeIndex)?.label ?: "?"
    val modeTag: String get() = scopeMode(modeIndex)?.tag ?: "?"
}

/** Absolute raw-channel values from scopeStats, independent of display gain and HUD visibility. */
object GridData {
    const val KEY = "grid_data"
    const val DEFAULT = false
    data class Reading(val left: Double, val right: Double, val leftDbfs: Double?, val rightDbfs: Double?)

    const val AUTO_KEY = "grid_data_auto"
    const val AUTO_DEFAULT = false

    fun needsStats(hudMode: Int, enabled: Boolean) = hudMode != 2 || enabled

    /** The three words FPS and BAND print: 0 on · 1 auto · 2 off. */
    fun mode(enabled: Boolean, auto: Boolean) = if (!enabled) 2 else if (auto) 1 else 0

    /** On stays up; auto comes and goes with the bar. Neither asks the band's setting. */
    fun shown(enabled: Boolean, auto: Boolean, consoleShown: Boolean) = enabled && (!auto || consoleShown)

    fun read(stats: org.json.JSONObject?): Reading? {
        val data = stats?.optJSONObject(KEY) ?: return null
        fun rawPeak(key: String) = data.optDouble(key, Double.NaN).takeIf { it.isFinite() && it >= 0.0 }
        val left = rawPeak("left") ?: return null
        val right = rawPeak("right") ?: return null
        fun dbfs(key: String) = data.optDouble(key, Double.NaN).takeIf { it.isFinite() }
        val leftDbfs = dbfs("left_dbfs")
        val rightDbfs = dbfs("right_dbfs")
        if ((left > 0.0 && leftDbfs == null) || (right > 0.0 && rightDbfs == null)) return null
        return Reading(left, right, leftDbfs, rightDbfs)
    }

    fun line(reading: Reading?, left: Boolean): String {
        val channel = if (left) "L" else "R"
        if (reading == null) return "$channel · no data"
        val rawPeak = if (left) reading.left else reading.right
        val dbfs = if (left) reading.leftDbfs else reading.rightDbfs
        val db = if (rawPeak == 0.0) "−∞" else String.format(java.util.Locale.ROOT, "%.1f", dbfs)
        return String.format(java.util.Locale.ROOT, "%s · %.3f · %s dBFS", channel, rawPeak, db)
    }
}

fun nextHudMode(current: Int): Int = ((if (current in 0..2) current else 2) + 1) % 3
