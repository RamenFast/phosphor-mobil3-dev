package dev.phosphor.mobil3.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The rooms, composed on this machine and written as pictures.
 *
 * Ben, 2026-12-05, on a test dependency that renders the rooms to pictures here: "Yes please <3".
 * Each test composes the real PhosphorScreen over a host that does nothing, walks to one room by
 * the same keys a thumb uses, and writes a PNG under app/build/outputs/rooms/. The glass is the
 * size of Ben's phone as it reported itself that morning: 384 x 832 dp at 450 dpi, text at 0.8.
 *
 * What a picture here is not: the scope (the surface is an empty view), the phone's insets and
 * cut-out, or the feel under a finger. Those stay on the device.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = RoomPicturesTest.GLASS)
class RoomPicturesTest(private val hold: String, private val held: RotationDetent.Presentation) {

    /** The compose rule opens a plain ComponentActivity; only this test's package manager knows it. */
    @get:Rule(order = 0)
    val host = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addOrUpdateActivity(
                ActivityInfo().apply {
                    name = ComponentActivity::class.java.name
                    packageName = app.packageName
                },
            )
            RuntimeEnvironment.setFontScale(0.8f)
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    fun idle() {
        show(benState())
        picture("idle")
    }

    @Test
    fun playing() {
        show(benState().playingFromAnotherApp())
        picture("playing")
    }

    @Test
    fun playingWithTheTimeOpen() {
        show(benState().playingFromAnotherApp())
        key("1:23 of 4:01")
        picture("playing-time-open")
    }

    @Test
    fun aFingerOnTheWire() {
        org.junit.Assume.assumeTrue(hold == "upright")
        show(benState().playingFromAnotherApp())
        compose.onRoot().performTouchInput {
            down(Offset(500f, 2114f))
            moveTo(Offset(620f, 2114f))
            moveTo(Offset(700f, 2114f))
        }
        settle(400)
        picture("finger-on-the-wire")
    }

    @Test
    fun playingWithoutTheTime() {
        show(benState().playingFromAnotherApp().apply { trackTime = false })
        picture("playing-no-time")
    }

    @Test
    fun playingOnTheBeat() {
        // A kick every half second, handed over the way the engine hands it. The picture is
        // taken three tenths of a second after one: the first stone is down and its ring is
        // leaving, the last is still in the air, and the pulse is a thumb back along the wire.
        var frame = 0
        var sinceKick = 1_000
        show(benState().playingFromAnotherApp()) {
            if (frame++ % 31 == 0) sinceKick = 0 else sinceKick++
            if (sinceKick < 4) 0.6f else 0.05f
        }
        var waited = 0
        while (sinceKick != 19) {
            settle(16)
            check(++waited < 400) { "the bar never asked for its level" }
        }
        picture("playing-on-the-beat")
    }

    @Test
    fun theBordersOnEveryFaceThatHasThem() {
        val state = benState().playingFromAnotherApp().apply {
            scopeBorder = 0
            songBorder = 0
            gain = 0.8f
            songReach = SongReach(0.62f, 0.55f, 0.78f, 0.34f)
        }
        show(state)
        for ((engine, face) in listOf(0 to "xy", 1 to "xy45", 6 to "wave", 7 to "ring")) {
            state.modeIndex = engine
            settle()
            picture("border-$face")
        }
    }

    @Test
    fun aBordersColorBoxOpen() {
        show(benState())
        key("Settings")
        key(SettingsDoor.READOUT.title + ", " + SettingsDoor.READOUT.holds)
        key("SONG BORDER, its color")
        picture("page-readout-border-color")
    }

    @Test
    fun marksOverTheScopeInXy() {
        show(benState().apply { channelMarks = true; modeIndex = 0 })
        picture("marks-xy")
    }

    @Test
    fun marksOverTheScopeInXy45() {
        show(benState().apply { channelMarks = true; modeIndex = 1 })
        picture("marks-xy45")
    }

    @Test
    fun faceAndLightRoom() {
        show(benState())
        key("Face and light")
        picture("face-and-light")
    }

    @Test
    fun towerRoomWithNothingPlaying() {
        show(benState())
        key("Source")
        picture("tower-idle")
    }

    @Test
    fun towerRoomWhileSharing() {
        show(benState().playingFromAnotherApp())
        key("Source")
        picture("tower-sharing")
    }

    @Test
    fun towerRoomWithLocalFilesChosen() {
        // As on Ben's phone, where notification access is granted: the root plate is the last thing in the
        // room, and it must still be whole when the file plates push it down.
        show(benState().apply { captureMetadataAccess = true })
        key("Source")
        key("Local files")
        picture("tower-files-chosen")
    }

    @Test
    fun towerRoomAskingAboutRoot() {
        show(benState())
        key("Source")
        key("Root capture, for rooted phones, off")
        picture("tower-root-ask")
    }

    @Test
    fun towerRoomWithRootOn() {
        show(benState().apply {
            rootCaptureEnabled = true
            rootCaptureStatus = "Enabled · 48 kHz stereo · authorization checked at capture start"
        })
        key("Source")
        picture("tower-root-on")
    }

    @Test
    fun towerRoomWithAQueue() {
        show(benState().playingAFolder())
        key("Source")
        picture("tower-queue")
    }

    @Test
    fun twelveDoors() {
        show(benState())
        key("Settings")
        picture("doors")
    }

    @Test
    fun everyDoorsPageAndTheWayBack() {
        show(benState())
        key("Settings")
        for (door in SettingsDoor.entries) {
            key(door.title + ", " + door.holds)
            picture("page-" + door.title.lowercase())
            key("Back to all settings")
        }
        picture("doors-after-the-walk")
    }

    @Test
    fun aFadersDieArmed() {
        show(benState().apply { beamRandomArmed = true; beamRandomLo = 6f; beamRandomHi = 20f })
        key("Settings")
        key(SettingsDoor.TRACE.title + ", " + SettingsDoor.TRACE.holds)
        picture("page-trace-armed")
    }

    @Test
    fun lookDoorAtItsFoot() {
        show(benState())
        key("Settings")
        key(SettingsDoor.LOOK.title + ", " + SettingsDoor.LOOK.holds)
        // The column is asked to scroll through its own semantics and the clock is then stepped by hand.
        // performScrollTo never came back with the clock held still: the run hung until it was ended (2026-12-05).
        // The room scrolls too, on a glass too short for it: the column is the inner of the two.
        compose.onAllNodes(hasScrollAction() and hasAnyDescendant(hasText("light · beam color"))).onLast()
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 4_000f) }
        settle()
        picture("look-foot")
    }

    @Test
    fun theManualFurtherDown() {
        show(benState())
        key("Settings")
        key(SettingsDoor.HELP.title + ", " + SettingsDoor.HELP.holds)
        val column = hasScrollAction() and hasAnyDescendant(hasText("READING THE SCOPE"))
        compose.onAllNodes(column).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1_300f) }
        settle()
        picture("manual-down")
        // Sideways the page folds ahead of TOUCHING THE SCOPE: the second half is the other column.
        val hand = hasScrollAction() and hasAnyDescendant(hasText("TOUCHING THE SCOPE"))
        compose.onAllNodes(hand).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1_400f) }
        settle()
        picture("manual-hand")
        compose.onAllNodes(hand).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1_000f) }
        settle()
        picture("manual-playing")
        compose.onAllNodes(column).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 9_000f) }
        compose.onAllNodes(hand).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 9_000f) }
        settle()
        picture("manual-foot")
    }

    @Test
    fun theManualWithTheBeastsFound() {
        show(benState().apply { bestiaryFound = true })
        key("Settings")
        key(SettingsDoor.HELP.title + ", " + SettingsDoor.HELP.holds)
        picture("manual-beasts")
    }

    private fun show(state: ScopeUiState, level: (() -> Float)? = null) {
        state.rotationPresentation = held
        compose.mainClock.autoAdvance = false
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.setContent { PhosphorScreen(state, StillActions(context, state, level), reduced = false) }
        settle()
    }

    /** Press what a thumb would press, found by the name a screen reader says. */
    private fun key(name: String) {
        compose.onNodeWithContentDescription(name).performClick()
        settle()
    }

    /** The clock is stepped by hand: the rooms hold animations that never end. */
    private fun settle(ms: Long = 1_200) {
        compose.mainClock.advanceTimeBy(ms)
    }

    private fun picture(name: String) {
        compose.onRoot().captureRoboImage("build/outputs/rooms/$hold-$name.png")
    }

    companion object {
        const val GLASS = "w384dp-h832dp-port-450dpi"

        /**
         * Upright, and held sideways the way Ben's phone is set: the display stays portrait and
         * the chrome takes a quarter turn (scope rotation locked, interface placement free).
         * And the other way to hold it sideways, which his phone does not use: the interface
         * keeps its place, and only words, keys and the settings glass turn to the reader.
         */
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun holds(): List<Array<Any>> = listOf(
            arrayOf("upright", RotationDetent.Presentation()),
            arrayOf("sideways", RotationDetent.Presentation(chromeQuadrant = 1)),
            arrayOf("kept", RotationDetent.Presentation(uiPlacementLocked = true, uprightQuadrant = 1)),
        )

        /** The settings Ben's phone held on 2026-12-05, as far as the chrome shows them. */
        fun benState() = ScopeUiState().apply {
            room = Blossom
            beamIndex = 5
            gain = 0.10746188f
            autoGain = false
            beamEnergy = 3.4373415f
            glow = 0.07322842f
            gridData = true
            fixedBrightness = true
            fixedBrightnessLevel = 0.50204104f
            hdrBeam = true
            hdrBoost = 2.0500062f
            customCount = 3
            cycleSeconds = 7.7049947f
            amoledCaptionSeen = true
            systemRotationLocked = false
        }

        /** Another app's music, shared into the scope. */
        fun ScopeUiState.playingFromAnotherApp() = apply {
            live = true
            playing = true
            sourceLabel = "capture"
            captureMetadataAccess = true
            captureCanPlay = true
            captureCanNext = true
            captureCanPrevious = true
            captureCanOpenPlayer = true
            trackTitle = "A Title Long Enough To Meet The Edge Of Its Row"
            trackArtist = "The Artist"
            seekable = true
            positionMs = 83_000
            durationMs = 241_000
        }

        /** The app's own player on a folder of files. */
        fun ScopeUiState.playingAFolder() = apply {
            playing = true
            sourceLabel = "deck"
            deckFolder = true
            trackTitle = "Third Track"
            trackArtist = "The Artist"
            queueTitles = listOf("First Track", "Second Track", "Third Track", "Fourth Track", "Fifth Track", "Sixth Track")
            queueIndex = 2
            seekable = true
            positionMs = 12_000
            durationMs = 198_000
        }
    }
}

/** A host that does nothing but keep the state the keys set, so a pressed key shows as pressed. */
internal class StillActions(
    private val context: Context,
    private val state: ScopeUiState,
    /** What the bar hears, asked once a frame; with none, this host cannot hear. */
    private val level: (() -> Float)? = null,
) : ScopeActions {
    override fun barLevel(): Float = level?.invoke() ?: BarSignal.UNHEARD
    private var scopeLocked = true
    private var uiLocked = false
    override fun togglePlay() { state.playing = !state.playing }
    override fun openFile() {}
    override fun exportSettings() {}
    override fun importSettings() {}
    override fun startMic() {}
    override fun startCapture() {}
    override fun setRootCapture(enabled: Boolean) { state.rootCaptureEnabled = enabled }
    override fun stopLive() { state.live = false }
    override fun captureConsentNeeded() = false
    override fun next() {}
    override fun prev() {}
    override fun seekTo(ms: Long) { state.positionMs = ms }
    override fun setMode(index: Int) { state.modeIndex = index }
    override fun setBeam(index: Int) { state.beamIndex = index }
    override fun tapLightRandom() { state.lightRandomArmed = !state.lightRandomArmed }
    override fun setCaptureOnStartup(on: Boolean) { state.captureOnStartup = on }
    override fun setFps(value: Int) { state.fpsValue = value }
    override fun setOversample(n: Int) { state.oversample = n }
    override fun setRoom(room: Palette) { state.room = room }
    override fun setFocus(focus: Float) {}
    override fun setCustomBeam(colors: List<Color>, count: Int) { state.customColors = colors; state.customCount = count }
    override fun setBeamCycle(seconds: Float, perTrack: Boolean) { state.cycleSeconds = seconds; state.cyclePerTrack = perTrack }
    override fun setCycleOn(on: Boolean) { state.cycleOn = on }
    override fun setBeamEnergy(e: Float) { state.beamEnergy = e }
    override fun setGlow(g: Float) { state.glow = g }
    override fun tapBeamRandom() { state.beamRandomArmed = !state.beamRandomArmed }
    override fun setBeamRandomRange(lo: Float, hi: Float) { state.beamRandomLo = lo; state.beamRandomHi = hi }
    override fun tapGlowRandom() { state.glowRandomArmed = !state.glowRandomArmed }
    override fun setGlowRandomRange(lo: Float, hi: Float) { state.glowRandomLo = lo; state.glowRandomHi = hi }
    override fun setGrid(on: Boolean) { state.grid = on }
    override fun setGridData(on: Boolean) { state.gridData = on }
    override fun setGridDataMode(mode: Int) { state.gridData = mode != 2; state.gridDataAuto = mode == 1 }
    override fun setScopeBorder(mode: Int) { state.scopeBorder = mode }
    override fun setSongBorder(mode: Int) { state.songBorder = mode }
    override fun setScopeBorderColor(rgb: Int, done: Boolean) { state.scopeBorderColor = rgb }
    override fun setSongBorderColor(rgb: Int, done: Boolean) { state.songBorderColor = rgb }
    override fun gainNow(): Float = state.gain
    override fun setChannelMarks(on: Boolean) { state.channelMarks = on }
    override fun setGainAuto(on: Boolean) { state.autoGain = on }
    override fun setViewLock(on: Boolean) { state.viewLock = on }
    override fun setHudMode(mode: Int) { state.hudMode = mode }
    override fun setFullscreen(on: Boolean) { state.fullscreen = on }
    override fun setFixedBrightness(on: Boolean) { state.fixedBrightness = on }
    override fun setFixedBrightnessLevel(level: Float) { state.fixedBrightnessLevel = level }
    override fun setHdrBeam(on: Boolean) { state.hdrBeam = on }
    override fun setHdrBoost(boost: Float) { state.hdrBoost = boost }
    override fun setLingerBackground(on: Boolean) { state.lingerBackground = on }
    override fun setControlsAlwaysVisible(on: Boolean) { state.controlsAlwaysVisible = on }
    override fun setPipAutoEnter(on: Boolean) { state.pipAutoEnter = on }
    override fun enterPictureInPicture() {}
    override fun setDoubleTapPlayback(on: Boolean) { state.doubleTapPlayback = on }
    override fun setTrackTime(on: Boolean) { state.trackTime = on }
    override fun setTrackTimeOpen(on: Boolean) { state.trackTimeOpen = on }
    override fun openCaptureMetadataSettings() {}
    override fun openLink(url: String) {}
    override fun markBestiaryFound() { state.bestiaryFound = true }
    override fun isScopeRotationLocked() = scopeLocked
    override fun setScopeRotationLocked(locked: Boolean) { scopeLocked = locked }
    override fun isUiPlacementLocked() = uiLocked
    override fun lockedUiLandscape() = false
    override fun setUiPlacementLocked(locked: Boolean) { uiLocked = locked }
    override fun epilepsyAcknowledged() = true
    override fun ackEpilepsy() {}
    override fun setGainAbsolute(g: Float) { state.gain = g }
    override fun openFolder() {}
    override fun jumpToQueue(index: Int) { state.queueIndex = index }
    override fun makeSurface() = SurfaceView(context)
}
