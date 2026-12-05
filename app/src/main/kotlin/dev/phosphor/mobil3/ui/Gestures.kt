package dev.phosphor.mobil3.ui

import dev.phosphor.mobil3.AcceptanceTrace
import dev.phosphor.mobil3.ZoomRange

import android.view.View
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

interface PullGestureHost {
    fun begin()
    fun dragBy(upwardDeltaPx: Float)
    fun release(verticalVelocityPxPerSecond: Float)
    fun cancel()
}

// The console's one vertical gesture: a deliberate upward pull opens SETTINGS.
// In ordinary motion it becomes finger-tracked as soon as vertical intent wins; in
// reduced motion it retains the prior threshold door and lets SheetHost fade in.
// It observes without consuming until vertical travel clearly wins, so child taps
// and the seek rule's horizontal scrub keep their existing ownership.
@Composable
fun Modifier.playBarSwipeUp(
    onReducedSwipeUp: () -> Unit,
    pullHost: PullGestureHost,
): Modifier {
  val style = LocalRoomStyle.current
  val reduced = LocalReducedMotion.current
  val currentReducedSwipeUp by rememberUpdatedState(onReducedSwipeUp)
  return pointerInput(pullHost, style.motion, reduced) {
    val threshold = maxOf(48.dp.toPx(), viewConfiguration.touchSlop * 3f)
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false)
        val origin = first.position
        val velocity = VelocityTracker().apply {
            addPosition(first.uptimeMillis, first.position)
        }
        var fired = false
        var pullActive = false
        var multiTouch = false
        var finishedNormally = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                event.changes.firstOrNull()?.let {
                    velocity.addPosition(it.uptimeMillis, it.position)
                }
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                    finishedNormally = true
                    break
                }
                if (pressed.size != 1) {
                    multiTouch = true
                    if (pullActive) {
                        pullHost.cancel()
                        pullActive = false
                    }
                    continue
                }
                if (multiTouch) continue
                if (!fired) {
                    val change = pressed.first()
                    val travel = change.position - origin
                    if (reduced) {
                        if (travel.y < -threshold && abs(travel.y) > abs(travel.x) * 1.35f) {
                            fired = true
                            pressed.forEach { it.consume() }
                            currentReducedSwipeUp()
                        }
                    } else if (!pullActive &&
                        travel.y < -viewConfiguration.touchSlop &&
                        abs(travel.y) > abs(travel.x) * 1.35f
                    ) {
                        pullActive = true
                        pullHost.begin()
                        pullHost.dragBy(
                            (-travel.y - viewConfiguration.touchSlop).coerceAtLeast(0f)
                        )
                        pressed.forEach { it.consume() }
                    } else if (pullActive && change.positionChanged()) {
                        pullHost.dragBy(-(change.position.y - change.previousPosition.y))
                        pressed.forEach { it.consume() }
                    }
                } else {
                    if (fired || pullActive) pressed.forEach { it.consume() }
                }
            }
        } finally {
            if (pullActive) {
                if (finishedNormally) pullHost.release(velocity.calculateVelocity().y)
                else pullHost.cancel()
            }
        }
    }
  }
}

// Watches fingers on the bar and takes nothing from them: it reports the first one down
// and the last one up, so the bar's hide count can wait for a hand that is still on it.
@Composable
fun Modifier.barTouchWatch(onHeld: (Boolean) -> Unit): Modifier {
    val currentHeld by rememberUpdatedState(onHeld)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            currentHeld(true)
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                } while (event.changes.any { it.pressed })
            } finally {
                currentHeld(false)
            }
        }
    }
}

// The seek rule is a console child, never a stage shortcut. It waits for a
// horizontal-dominant classification before publishing any scrub value; crossing
// vertical slop first rejects the whole sequence, so a settings-door pull cannot
// skip toward the end as it passes over the timeline. A tap is first offered to
// [onTap], with where it landed in the lane: a caller that takes it (the title over
// the console's wire is a key) answers true, and nothing is sought.
@Composable
fun Modifier.consoleSeekGesture(
    durationMs: Long,
    onScrub: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    onCancel: () -> Unit,
    onStart: (Float) -> Unit = {},
    onTap: (Offset) -> Boolean = { false },
): Modifier {
    val currentScrub by rememberUpdatedState(onScrub)
    val currentCommit by rememberUpdatedState(onCommit)
    val currentCancel by rememberUpdatedState(onCancel)
    val currentStart by rememberUpdatedState(onStart)
    val currentTap by rememberUpdatedState(onTap)
    return pointerInput(durationMs) {
        if (durationMs <= 0L) return@pointerInput
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            val origin = first.position
            val geometry = SliderGeometry(size.width.toFloat(), density)
            var ownership = if (first.isConsumed) 2 else 0 // 0 undecided · 1 horizontal seek · 2 rejected
            var fraction = geometry.fractionAt(origin.x)
            var started = false
            var finishedNormally = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    val change = event.changes.firstOrNull { it.id == first.id }
                    if (change == null || change.isConsumed || pressed.size > 1) {
                        ownership = 2
                    }
                    if (ownership == 0 && change != null) {
                        val travel = change.position - origin
                        if (abs(travel.x) > slop || abs(travel.y) > slop) {
                            ownership = if (
                                abs(travel.x) > slop &&
                                abs(travel.x) > abs(travel.y) * 1.35f
                            ) 1 else 2
                        }
                    }
                    if (pressed.isEmpty()) {
                        if (ownership == 0 && change != null && currentTap(origin)) {
                            change.consume()
                            break
                        }
                        if (ownership != 2 && change != null) {
                            if (!started) currentStart(geometry.fractionAt(origin.x))
                            fraction = geometry.fractionAt(change.position.x)
                            change.consume()
                            finishedNormally = true
                        }
                        break
                    }
                    if (pressed.size != 1 || change == null || !change.pressed) {
                        ownership = 2
                        continue
                    }
                    if (ownership == 1) {
                        if (!started) {
                            currentStart(geometry.fractionAt(origin.x))
                            started = true
                        }
                        fraction = geometry.fractionAt(change.position.x)
                        currentScrub(fraction)
                        change.consume()
                    }
                }
            } finally {
                if (finishedNormally) currentCommit(fraction)
                else if (started) currentCancel()
            }
        }
    }
}

// The gesture arbiter (UX-SPEC §1.2/§1.3, core map): each pointer sequence is classified
// ONCE and owned by exactly one verb. This layer owns drags and pinches on the stage;
// taps fall through to the tap layer beneath it (which never sees moved sequences).
//   1-finger drag  → GAIN
//   2-finger pinch → GAIN
// Two fingers do nothing else. They once stepped the mode sideways and set glow up and down;
// Ben, 2026-12-01: "I don't want any swipe shortcut other than the one outlined in settings."
// Mode and glow change in SETTINGS only.
// Zoom reads on the dial at the chrome's right edge (ZoomDial.kt); the lock notes keep the
// mono ribbon beside the thumb. A light tick marks crossing ×1.00, a firmer one
// marks either end of the range.

class RibbonState {
    var visible by mutableStateOf(false)
    var text by mutableStateOf("")
    var at by mutableStateOf(Offset.Zero)
    var lastTouchMs by mutableLongStateOf(0L)

    // The zoom dial's feed: the gain as a number, and whether a zoom finger is still down.
    var zoom by mutableFloatStateOf(1f)
    var zoomVisible by mutableStateOf(false)
    var zoomHeld by mutableStateOf(false)
    var zoomTouchMs by mutableLongStateOf(0L)

    fun showZoom(gain: Float) {
        zoom = gain
        zoomVisible = true
        zoomHeld = true
        visible = false
    }

    /** A finger rests on open scope: the dial comes up with the zoom as it stands, and stays. */
    fun holdZoom(gain: Float) {
        zoom = gain
        zoomVisible = true
        zoomHeld = true
    }

    /** How long the bar takes to answer a tap: the double-tap wait when that is armed. */
    var tapAnswerMs = 0L
    /** The pause the dial takes once the fingers are up. */
    var zoomPauseMs = ZoomDialMath.HIDE_AFTER_MS
        private set

    /**
     * A tap is over. The dial waits only as long as the bar takes to answer, then stays
     * beside a bar the tap called up or leaves with the bar it sent away.
     */
    fun dropZoom() {
        zoomHeld = false
        if (!zoomVisible) return
        zoomPauseMs = tapAnswerMs
        zoomTouchMs = System.currentTimeMillis()
    }

    /** The fingers are up: the dial may leave after its pause. */
    fun releaseZoom() {
        if (!zoomHeld) return
        zoomHeld = false
        zoomPauseMs = ZoomDialMath.HIDE_AFTER_MS
        zoomTouchMs = System.currentTimeMillis()
    }
}

interface StageGestureHost {
    fun physicalPosition(local: Offset): Offset?
    fun physicalBounds(): Rect?
    fun chromeBlocks(points: List<Offset>, now: Long): Boolean
    fun currentGain(): Float
    fun setGainAbsolute(g: Float)
    /** AUTO-GAIN or VIEW LOCK armed: gain gestures inform, never move. */
    fun gainLocked(): Boolean
    fun gainAutoArmed(): Boolean
    fun bottomPullArmed(): Boolean
    fun beginBottomChromePull()
    fun dragBottomChromePull(upwardDeltaPx: Float)
    fun releaseBottomChromePull(velocityY: Float)
    fun cancelBottomChromePull()
    fun view(): View
}

fun Modifier.stageGestures(host: StageGestureHost, ribbon: RibbonState): Modifier =
    this.pointerInput(host, ribbon) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            // Reserve the top band for Android's transient system-bar gesture.
            val physicalOrigin = host.physicalPosition(first.position)
            val physicalRoot = host.physicalBounds()
            if (physicalOrigin != null && physicalRoot != null &&
                physicalOrigin.y <= physicalRoot.top + Dim.topGestureBand.toPx()
            ) {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.changes.none { it.pressed }) break
                }
                return@awaitEachGesture
            }
            // 0 undecided · 1 drag · 2 pinch · 6 bottom chrome door · 7 retired.
            // The band and the door live in chrome space: the chrome's own bottom edge,
            // wherever the phone's bottom is. A sideways phone's long edge is plain scope.
            var mode = 0
            var gain = host.currentGain()
            val pinchScale = StagePinchScale()
            var origin = first.position
            val bandPx = Dim.bottomGestureBand.toPx()
            fun bornInBand(at: Offset) =
                StageGesturePolicy.bornInChromeBand(at, size.height.toFloat(), bandPx)
            // The chrome's own bottom band belongs to the settings swipe in every rotation:
            // a touch born there never zooms, and while the console is away it is the door.
            val firstInBand = bornInBand(first.position)
            val bottomCandidate = host.bottomPullArmed() && firstInBand
            val policy = StageGesturePolicy.Sequence()
            if (firstInBand) policy.rejectEdge()
            val firstPoints = listOfNotNull(physicalOrigin)
            val firstFrame = policy.frame(
                physicalOrigin != null && physicalRoot != null,
                host.chromeBlocks(firstPoints, SystemClock.uptimeMillis()),
            )
            // A thumb resting on open scope raises the dial and keeps it up for as long as it
            // stays, still or moving (Ben, 2026-12-05: "even if it's in the same spot"). A tap
            // is over before the rest is owed, so its dial comes and goes with the bar it
            // calls (Ben, 2026-12-05: "the gain controls pop up before the player bar").
            val openScope = StageGesturePolicy.raisesDial(firstFrame)
            var dialOwed = openScope
            var bottomChromeActive = false
            var finishedNormally = false
            val velocity = VelocityTracker().apply {
                addPosition(first.uptimeMillis, first.position)
            }
            try {
              while (true) {
                val event = if (dialOwed) {
                    val wait = StageGesturePolicy.dialWaitMs(first.uptimeMillis, SystemClock.uptimeMillis())
                    val early = if (wait > 0L) withTimeoutOrNull(wait) { awaitPointerEvent() } else null
                    if (early == null) {
                        // The thumb outstayed a tap: the dial is owed now.
                        dialOwed = false
                        if (!ribbon.zoomHeld) ribbon.holdZoom(host.currentGain())
                        continue
                    }
                    early
                } else awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                event.changes.firstOrNull()?.let { velocity.addPosition(it.uptimeMillis, it.position) }
                // Judged at birth only: a later finger born in the band ends the zoom it
                // joins, but a zoom born above the band keeps it wherever it travels.
                if (event.changes.any { it.changedToDown() && bornInBand(it.position) }) {
                    policy.rejectEdge()
                }
                if (pressed.isEmpty()) {
                    finishedNormally = true
                    break
                }
                if (pressed.size >= 2 && (bottomCandidate || mode == 6)) {
                    if (bottomChromeActive) {
                        bottomChromeActive = false
                        host.cancelBottomChromePull()
                    }
                    mode = 7
                }
                if (pressed.size == 1 && mode == 2) mode = 7
                if (mode == 7) {
                    pressed.filter { it.positionChanged() }.forEach { it.consume() }
                    continue
                }

                val physicalPoints = pressed.mapNotNull { host.physicalPosition(it.position) }
                val root = host.physicalBounds().takeIf { physicalPoints.size == pressed.size }
                val evaluatedAt = SystemClock.uptimeMillis()
                val scopeFrame = policy.frame(
                    root != null,
                    host.chromeBlocks(physicalPoints, evaluatedAt),
                )
                AcceptanceTrace.record("gesture") {
                    "evaluated_ms=$evaluatedAt input_ms=${pressed.first().uptimeMillis} pointers=${pressed.size} " +
                        "decision=$scopeFrame gain=${host.currentGain()} locked=${host.gainLocked()} mode=$mode"
                }

                // This existing door is an exception to scope rejection, not a second owner.
                if (pressed.size == 1 && bottomCandidate) {
                    val ch = pressed[0]
                    val travel = ch.position - first.position
                    if (mode == 0 && StageGesturePolicy.upwardPull(travel, slop)) {
                        mode = 6
                        bottomChromeActive = true
                        host.beginBottomChromePull()
                        host.dragBottomChromePull((-travel.y - slop).coerceAtLeast(0f))
                        ch.consume()
                    } else if (mode == 6 && ch.positionChanged()) {
                        host.dragBottomChromePull(-(ch.position.y - ch.previousPosition.y))
                        ch.consume()
                    } else if (mode == 0 && (
                            (abs(travel.x) > slop * 2f && abs(travel.x) > abs(travel.y) * 1.6f) ||
                                (travel.y > slop * 2f && abs(travel.y) > abs(travel.x) * 1.6f)
                            )) {
                        mode = 7
                    }
                    if (travel.getDistance() > slop) ch.consume()
                    continue
                }

                if (pressed.size >= 2 && (mode == 0 || mode == 1)) {
                    // A pinch starts from the view as it stands now: auto-gain may have moved
                    // it under a finger that was resting.
                    if (mode == 0) gain = host.currentGain()
                    mode = 2
                    pinchScale.reset()
                }
                if (scopeFrame != StageGesturePolicy.ScopeFrame.Apply) {
                    // Blocked travel never becomes a deferred pinch or drag.
                    gain = host.currentGain()
                    origin = pressed[0].position
                    if (pressed.size >= 2) {
                        pinchScale.reset((pressed[0].position - pressed[1].position).getDistance())
                    } else pinchScale.reset()
                    if (pressed.size >= 2 || (pressed[0].position - first.position).getDistance() > slop) {
                        pressed.forEach { it.consume() }
                    }
                    continue
                }
                // The scope came clear under a finger already down: the dial is owed now.
                if (!dialOwed && !ribbon.zoomHeld) ribbon.holdZoom(host.currentGain())
                if (pressed.size >= 2) {
                    val a = pressed[0].position
                    val b = pressed[1].position
                    val dist = (a - b).getDistance()
                    // Two fingers only pinch: travel together, with no spread, moves nothing.
                    pinchScale.sample(dist)?.let { zoom ->
                            if (host.gainLocked()) {
                                // Auto-gain owns the viewport, so explain the lock instead of changing gain.
                                ribbon.text = if (host.gainAutoArmed()) "auto · view locked" else "view locked"
                                ribbon.at = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                                ribbon.visible = true
                                ribbon.lastTouchMs = System.currentTimeMillis()
                            } else {
                                val old = gain
                                gain = ZoomRange.clamp(gain * zoom)
                                host.setGainAbsolute(gain)
                                zoomTick(host, old, gain)
                                ribbon.showZoom(gain)
                            }
                    }
                    pressed.forEach { it.consume() }
                } else if (pressed.size == 1) {
                    val ch = pressed[0]
                    val delta = ch.position - origin
                    if (mode == 0 && (abs(delta.x) > slop || abs(delta.y) > slop)) {
                        mode = 1
                        origin = ch.position
                        // The same for a drag: it takes over from the zoom the dial is showing.
                        gain = host.currentGain()
                        continue
                    }
                    if (mode == 1 && ch.positionChanged()) {
                        val d = ch.position - ch.previousPosition
                        if (host.gainLocked()) {
                            ribbon.text = if (host.gainAutoArmed()) "auto · view locked" else "view locked"
                            ribbon.at = ch.position
                            ribbon.visible = true
                            ribbon.lastTouchMs = System.currentTimeMillis()
                        } else {
                            val old = gain
                            gain = ZoomRange.clamp(gain * exp(-d.y * 0.0042f))
                            host.setGainAbsolute(gain)
                            zoomTick(host, old, gain)
                            ribbon.showZoom(gain)
                        }
                        ch.consume()
                    }
                }
              }
            } finally {
                // A still touch on open scope was a tap: the bar it called decides the dial.
                if (StageGesturePolicy.wasTap(openScope, finishedNormally, mode)) ribbon.dropZoom()
                else ribbon.releaseZoom()
                if (bottomChromeActive) {
                    if (finishedNormally) {
                        host.releaseBottomChromePull(velocity.calculateVelocity().y)
                    } else {
                        host.cancelBottomChromePull()
                    }
                }
            }
        }
    }

// A light tick crossing ×1.00, a firmer one arriving at either end of the range.
private fun zoomTick(host: StageGestureHost, old: Float, gain: Float) {
    if (old == gain) return
    if (gain == ZoomRange.MAX || gain == ZoomRange.MIN) Haptics.medium(host.view())
    else if ((old - 1f) * (gain - 1f) <= 0f) Haptics.light(host.view())
}

// The readout ribbon — a quiet mono etching beside the thumb; fades 600 ms after release.
@Composable
fun GestureRibbon(ribbon: RibbonState, p: Palette) {
    LaunchedEffect(ribbon.lastTouchMs) {
        if (ribbon.visible) {
            delay(600)
            ribbon.visible = false
        }
    }
    AnimatedVisibility(visible = ribbon.visible, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier.offset {
                IntOffset(
                    (ribbon.at.x + 44f).roundToInt(),
                    (ribbon.at.y - 64f).roundToInt(),
                )
            },
        ) {
            Box(
                Modifier
                    .background(p.surface.copy(alpha = 0.80f))
                    .border(Dim.hairline, p.line)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) { Mono(ribbon.text, p.ink, Type.dataLg) }
        }
    }
}
