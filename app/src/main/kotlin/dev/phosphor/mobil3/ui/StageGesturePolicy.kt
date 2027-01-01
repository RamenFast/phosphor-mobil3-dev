package dev.phosphor.mobil3.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/** Numeric geometry only. Compose owns coordinate conversion and monotonic timestamps. */
internal class StageChromeBounds {
    enum class Card { Console }

    private class Slot {
        var owner: Any? = null
        var bounds: Rect? = null
        var moving = false
        var changedAt: Long? = null
        /** When the card last went to another edge: the phone was turned, and a finger's own space with it. */
        var turnedAt: Long? = null
    }

    private val slots = Card.entries.map { Slot() }

    /** Read-only timing evidence, formatted only by the enabled debug observer. */
    fun observation(): String = slots.mapIndexed { index, slot ->
        val rect = slot.bounds?.let { "${it.left},${it.top},${it.right},${it.bottom}" } ?: "none"
        "${Card.entries[index]}=${slot.changedAt ?: -1},${slot.moving},${slot.owner != null},$rect"
    }.joinToString(" ")

    fun mount(card: Card, owner: Any, now: Long) {
        slots[card.ordinal].apply {
            this.owner = owner
            bounds = null
            moving = false
            changedAt = now
        }
    }

    fun sample(card: Card, owner: Any, bounds: Rect, now: Long) {
        slots[card.ordinal].takeIf { it.owner === owner }?.apply {
            if (this.bounds != bounds) {
                if (this.bounds?.let { wentElsewhere(it, bounds) } == true) turnedAt = now
                this.bounds = bounds
                changedAt = now
            }
        }
    }

    fun motion(card: Card, owner: Any, moving: Boolean, now: Long) {
        slots[card.ordinal].takeIf { it.owner === owner }?.apply {
            if (this.moving != moving) {
                this.moving = moving
                changedAt = now
            }
        }
    }

    fun dismiss(card: Card, owner: Any, now: Long) {
        slots[card.ordinal].takeIf { it.owner === owner }?.apply {
            this.owner = null
            moving = false
            changedAt = now
        }
    }

    /**
     * A card guards its own glass and the margin around it, a moment longer than it stands there.
     * The rest of the scope stays the finger's while the card comes, goes or creeps: it used to
     * refuse every finger everywhere for [StageGesturePolicy.SETTLE_MS] each time the card moved,
     * and the bar's burn-in walk moves it a pixel every few seconds (Ben, 2027-01-01: "zooming
     * in/out seems to be glitchy/laggy/not responsive"). Only a turned phone stops them all.
     */
    fun blocks(points: List<Offset>, marginPx: Float, now: Long): Boolean = slots.any { slot ->
        fun lately(at: Long?) = at != null && now - at <= StageGesturePolicy.SETTLE_MS
        val bounds = slot.bounds
        when {
            lately(slot.turnedAt) -> true
            slot.owner == null && !lately(slot.changedAt) -> false
            bounds == null -> slot.owner != null
            else -> points.any { StageGesturePolicy.contains(bounds.inflate(marginPx), it) }
        }
    }

    private fun wentElsewhere(from: Rect, to: Rect): Boolean =
        !from.overlaps(to) || (from.width > from.height) != (to.width > to.height)
}

internal object StageGesturePolicy {
    const val SETTLE_MS = 333L
    const val MARGIN_DP = 24f

    fun contains(bounds: Rect, point: Offset): Boolean =
        point.x >= bounds.left && point.x <= bounds.right &&
            point.y >= bounds.top && point.y <= bounds.bottom

    /**
     * Chrome space: the band above the chrome's own bottom edge, wherever that edge sits
     * on the phone. In portrait it is the phone's bottom band. When the chrome is turned
     * for a sideways phone it is the viewer's bottom, and the phone's own bottom edge, now
     * at the viewer's side, is plain scope. This is the only band there is.
     */
    fun bornInChromeBand(local: Offset, stageHeightPx: Float, bandPx: Float): Boolean =
        stageHeightPx > 0f && local.y >= stageHeightPx - bandPx

    fun upwardPull(travel: Offset, slop: Float): Boolean =
        travel.y < -slop && kotlin.math.abs(travel.y) > kotlin.math.abs(travel.x) * 1.35f

    enum class ScopeFrame { Blocked, Rebase, Apply }

    /**
     * A finger on open scope raises the zoom dial, whether or not it ever moves. Chrome
     * under the finger, the chrome's bottom band and unknown geometry raise nothing.
     */
    fun raisesDial(frame: ScopeFrame): Boolean = frame == ScopeFrame.Apply

    /** A touch shorter than this is a tap. A thumb that stays longer is resting. */
    const val DIAL_REST_MS = 150L

    /** How long a resting thumb's dial still has to wait. Zero or less: it is owed now. */
    fun dialWaitMs(downMs: Long, nowMs: Long): Long = downMs + DIAL_REST_MS - nowMs

    /**
     * A touch on open scope that lifted without ever becoming a drag or a pinch. The tap
     * owns the bar, so the dial takes no pause of its own: it stays beside a bar the tap
     * called up and leaves with a bar the tap sent away.
     */
    fun wasTap(openScope: Boolean, finished: Boolean, mode: Int): Boolean =
        openScope && finished && mode == 0

    /** One instance per existing arbiter sequence. Edge rejection ends only at all-up. */
    class Sequence {
        var edgeRejected = false
            private set
        private var wasBlocked = false

        /**
         * A finger born in the chrome's bottom band keeps the whole sequence out of the
         * scope until all-up. Birth is the only test: where a finger travels afterwards
         * never rejects, so a zoom born above the band can run to the edge.
         */
        fun rejectEdge() {
            edgeRejected = true
        }

        fun frame(geometryKnown: Boolean, chromeBlocked: Boolean): ScopeFrame {
            val blocked = !geometryKnown || edgeRejected || chromeBlocked
            val result = when {
                blocked -> ScopeFrame.Blocked
                wasBlocked -> ScopeFrame.Rebase
                else -> ScopeFrame.Apply
            }
            wasBlocked = blocked
            return result
        }
    }
}
