package dev.phosphor.mobil3.ui

import java.io.File
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.coroutines.CoroutineContext

/** Policy behavior and separately labeled source-only Compose wiring checks. */
class SheetEntryPolicyTest {

    @Test
    fun gestureExitContinuesLocalDownForEveryEntryAndNormalExitFollowsChosenEdge() {
        for (entry in SheetEntry.entries) {
            assertEquals(SheetEntry.FROM_BOTTOM, SheetEntryPolicy.exit(entry, fromDrag = true, committed = null))
            assertEquals(entry, SheetEntryPolicy.exit(entry, fromDrag = false, committed = null))
        }
    }

    @Test
    fun firstCommittedExitCannotBeRedirectedByLaterCallbacksOrEntryChanges() {
        for (entry in SheetEntry.entries) {
            for (firstDrag in listOf(false, true)) {
                val committed = SheetEntryPolicy.exit(entry, firstDrag, null)
                for (laterEntry in SheetEntry.entries) {
                    for (laterDrag in listOf(false, true)) {
                        assertEquals(committed, SheetEntryPolicy.exit(laterEntry, laterDrag, committed))
                    }
                }
            }
        }
    }

    @Test
    fun productionDismissalIgnoresEndCancelReversalAndFlingAfterPartialDragClose() {
        val dispatcher = QueuedDispatcher()
        val scope = CoroutineScope(Job() + dispatcher)
        try {
            for (entry in SheetEntry.entries) {
                val state = SheetDismissState(scope)
                state.begin()
                state.dragBy(50f)
                dispatcher.drain()
                assertEquals(50f, state.offsetPx)
                assertTrue(state.commit(entry, fromDrag = false))
                val committed = state.committed
                repeat(2) { state.settle(0f, 72f, 1000f, true, RoomStyle()) { error("late end/cancel") } }
                state.begin()
                state.dragBy(-40f)
                state.dragBy(200f)
                state.settle(2000f, 72f, 1000f, true, RoomStyle()) { error("late fling") }
                assertFalse(state.commit(SheetEntry.FROM_BOTTOM, fromDrag = true))
                dispatcher.drain()
                assertSame(committed, state.committed)
                assertEquals(entry, state.committed?.edge)
                assertEquals(50f, state.rawPx)
                assertEquals(50f, state.animation.value)
                assertEquals(50f, state.offsetPx)
            }
        } finally { scope.cancel() }
    }

    @Test
    fun productionDismissalFencesWritersQueuedBeforeCommitAndCapturesAppliedNotRaw() {
        val dispatcher = QueuedDispatcher()
        val scope = CoroutineScope(Job() + dispatcher)
        try {
            for (pending in listOf("begin", "snap", "restore")) {
                val state = SheetDismissState(scope)
                state.dragBy(50f)
                dispatcher.drain()
                when (pending) {
                    "begin" -> state.begin()
                    "snap" -> state.dragBy(30f)
                    else -> state.settle(0f, 72f, 1000f, true, RoomStyle()) { error("subthreshold") }
                }
                assertEquals(50f, state.animation.value)
                if (pending == "snap") assertEquals(80f, state.rawPx)
                if (pending == "restore") assertEquals(0f, state.rawPx)
                assertTrue(state.commit(SheetEntry.FROM_EDGE, fromDrag = false))
                dispatcher.drain()
                assertEquals(50f, state.animation.value, pending)
                assertEquals(50f, state.offsetPx, pending)
                assertFalse(state.animation.isRunning)
            }
        } finally { scope.cancel() }
    }

    @Test
    fun productionDismissalRestoresBeforeCommitAndGestureCommitWinsOnce() {
        val dispatcher = QueuedDispatcher()
        val scope = CoroutineScope(Job() + dispatcher)
        try {
            val state = SheetDismissState(scope)
            state.dragBy(50f)
            dispatcher.drain()
            state.settle(0f, 72f, 1000f, true, RoomStyle()) { error("subthreshold") }
            dispatcher.drain()
            assertEquals(0f, state.offsetPx)
            assertEquals(null, state.committed)
            state.begin()
            state.dragBy(90f)
            dispatcher.drain()
            var commits = 0
            val commit = { if (state.commit(SheetEntry.FROM_EDGE, true)) commits += 1 }
            state.settle(0f, 72f, 1000f, true, RoomStyle(), commit)
            state.settle(2000f, 72f, 1000f, true, RoomStyle(), commit)
            assertFalse(state.commit(SheetEntry.FROM_TOP, false))
            dispatcher.drain()
            assertEquals(1, commits)
            assertEquals(SheetEntry.FROM_BOTTOM, state.committed?.edge)
            assertEquals(90f, state.offsetPx)
        } finally { scope.cancel() }
    }

    @Test
    fun productionDismissalFreezesIntermediateRestoreAndStopsItsRealAnimation() {
        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined + clock)
        try {
            val state = SheetDismissState(scope)
            state.dragBy(50f)
            state.settle(0f, 72f, 1000f, false, RoomStyle()) { error("subthreshold") }
            clock.sendFrame(0L)
            clock.sendFrame(40_000_000L)
            val applied = state.animation.value
            assertTrue(applied > 0f && applied < 50f, "actual intermediate offset=$applied")
            assertEquals(0f, state.rawPx)
            assertTrue(state.animation.isRunning)
            assertTrue(state.commit(SheetEntry.FROM_EDGE, false))
            assertEquals(applied, state.offsetPx)
            assertFalse(state.animation.isRunning)
            clock.sendFrame(200_000_000L)
            state.settle(0f, 72f, 1000f, true, RoomStyle()) { error("late cancel") }
            assertEquals(applied, state.animation.value)
            assertEquals(applied, state.offsetPx)
        } finally { scope.cancel() }
        // Production Animatable and owner execute with a synthetic host frame clock, not Android pointers.
    }

    @Test
    fun sourceOnlyRoomHostUsesTheGuardedOwnerAndItsRenderedOffset() {
        // The keys' rooms are the one host left for the pull-to-close owner.
        val host = File("src/main/kotlin/dev/phosphor/mobil3/ui/KeyRoomHost.kt").readText()
        for (wiring in listOf(
            "val dismissal = remember { SheetDismissState(scope) }",
            "if (openState.targetState && dismissal.commit(SheetEntry.FROM_BOTTOM, fromDrag)) {",
            "val dismiss = { commitDismiss(false) }",
            "dismissal.settle(velocityY, dismissDistancePx, dismissFlickPx, reduced, style)",
            "commitDismiss(true)",
            "SheetPullConnection(dismissal, flickFromPx = dismissDistancePx / 2f) { velocityY -> settleDismiss(velocityY) }",
            "pull.fingerDown()",
            "if (!openState.targetState && openState.isIdle) onDismiss()",
            "BackHandler { dismiss() }",
            "dismissal.dragBy(delta)",
            "dismissal.offsetPx.roundToInt()",
        )) assertTrue(host.contains(wiring), wiring)
        assertFalse(host.contains("dismissOffset"))
    }

    @Test
    fun onlyTheFingerPullsASheetAndTheReleaseSettlesBeforeTheBodyCanFling() {
        val dispatcher = QueuedDispatcher()
        val scope = CoroutineScope(Job() + dispatcher)
        try {
            val state = SheetDismissState(scope)
            val settled = mutableListOf<Float>()
            val pull = SheetPullConnection(state) { settled += it }
            val finger = NestedScrollSource.UserInput
            val coast = NestedScrollSource.SideEffect

            // A fling's leftover at the top edge is refused, so the body's decay ends there.
            // Taken, it carried the sheet off-screen for 2-3 s with the scrim still up.
            assertEquals(Offset.Zero, pull.onPostScroll(Offset.Zero, Offset(0f, 300f), coast))
            assertEquals(0f, state.rawPx)
            assertEquals(Velocity.Zero, runBlocking { pull.onPreFling(Velocity(0f, 4000f)) })
            assertTrue(settled.isEmpty())

            // The finger's leftover pulls; a reversal pushes the sheet home before the body scrolls.
            assertEquals(Offset(0f, 90f), pull.onPostScroll(Offset.Zero, Offset(0f, 90f), finger))
            assertEquals(Offset(0f, -30f), pull.onPreScroll(Offset(0f, -30f), finger))
            assertEquals(60f, state.rawPx)
            assertEquals(Offset.Zero, pull.onPreScroll(Offset(0f, -30f), coast))
            assertEquals(Offset.Zero, pull.onPostScroll(Offset.Zero, Offset(0f, 300f), coast))
            assertEquals(60f, state.rawPx)

            // Letting go settles at once and takes the whole velocity: nothing coasts.
            val release = Velocity(0f, 2500f)
            assertEquals(release, runBlocking { pull.onPreFling(release) })
            assertEquals(listOf(2500f), settled)

            // After the commit every late event is refused.
            assertTrue(state.commit(SheetEntry.FROM_BOTTOM, fromDrag = true))
            assertEquals(Offset.Zero, pull.onPreScroll(Offset(0f, -10f), finger))
            assertEquals(Offset.Zero, pull.onPostScroll(Offset.Zero, Offset(0f, 10f), finger))
            assertEquals(Velocity.Zero, runBlocking { pull.onPreFling(release) })
            assertEquals(listOf(2500f), settled)
        } finally { scope.cancel() }
    }

    // Ben, 2027-01-01, on the READOUT page: "there doesn't seem to be a separation between scrolling to
    // the top and then pulling down to close".
    @Test
    fun scrollingBackToTheTopNeverPullsTheRoomAwayAndASecondPullDoes() {
        val dispatcher = QueuedDispatcher()
        val scope = CoroutineScope(Job() + dispatcher)
        try {
            var at = 10_000L
            val state = SheetDismissState(scope)
            val settled = mutableListOf<Float>()
            val pull = SheetPullConnection(state, flickFromPx = 36f, now = { at }) { settled += it }
            val finger = NestedScrollSource.UserInput

            // One finger scrolls the body to its top and keeps pulling: the room stands.
            pull.fingerDown()
            assertEquals(Offset.Zero, pull.onPostScroll(Offset(0f, 200f), Offset(0f, 5f), finger))
            assertEquals(Offset.Zero, pull.onPostScroll(Offset.Zero, Offset(0f, 300f), finger))
            assertEquals(Velocity.Zero, runBlocking { pull.onPreFling(Velocity(0f, 9000f)) })
            // Its fling runs on, and the next flick of the same reading lands before the body has rested.
            at += 500
            pull.onPostScroll(Offset(0f, 40f), Offset.Zero, NestedScrollSource.SideEffect)
            at += 399
            pull.fingerDown()
            assertEquals(Offset.Zero, pull.onPostScroll(Offset.Zero, Offset(0f, 300f), finger))
            assertEquals(0f, state.rawPx)
            assertTrue(settled.isEmpty())

            // The body has rested at its top: now the pull is the room's.
            at += 1
            pull.fingerDown()
            assertEquals(Offset(0f, 30f), pull.onPostScroll(Offset.Zero, Offset(0f, 30f), finger))
            runBlocking { pull.onPreFling(Velocity(0f, 9000f)) } // a flick too short to mean it
            assertEquals(listOf(0f), settled)
            assertEquals(Offset(0f, 10f), pull.onPostScroll(Offset.Zero, Offset(0f, 10f), finger))
            runBlocking { pull.onPreFling(Velocity(0f, 9000f)) }
            assertEquals(listOf(0f, 9000f), settled)
        } finally { scope.cancel() }
    }

    private class QueuedDispatcher : CoroutineDispatcher() {
        private val queued = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queued.addLast(block) }
        fun drain() {
            var count = 0
            while (queued.isNotEmpty()) {
                check(count++ < 1000) { "queued coroutine work did not settle" }
                queued.removeFirst().run()
            }
        }
    }

    @Test
    fun productionRevealPreservesImmediateDragPixelsWhenMeasuredTravelReplacesTheEstimate() {
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
        try {
            val reveal = PullRevealState(scope)
            val retained = reveal
            // Current locked-landscape width, before the newly opened sheet can be measured.
            val provisional = 2340 * 0.82f
            val measured = 1800f
            for ((drag, shouldOpen) in listOf(700f to false, 1100f to true)) {
                reveal.setTravelPx(provisional)
                reveal.begin(resetClosed = true)
                reveal.dragBy(drag)
                assertEquals(drag / provisional, reveal.progress, 0.0001f)
                reveal.setTravelPx(measured)
                assertSame(retained, reveal)
                assertEquals(drag / measured, reveal.progress, 0.0001f)
                var settled: Boolean? = null
                reveal.settleFromRelease(0f, 1000f, RoomStyle(motion = MotionFeel.Cut), false) { settled = it }
                assertEquals(shouldOpen, settled)
                assertEquals(if (shouldOpen) 1f else 0f, reveal.progress)
            }
        } finally {
            scope.cancel()
        }
        // Real PullRevealState and snap/cut coroutines, not Compose remember, measurement, or finger input.
    }
}
