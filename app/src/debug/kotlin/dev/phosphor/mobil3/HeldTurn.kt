package dev.phosphor.mobil3

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/**
 * Debug builds only: the app believes it is held at [deg] for [sec] seconds, then goes back to how
 * it was and follows gravity again. For looking at the sideways chrome on a phone nobody is holding:
 *   am broadcast -a dev.phosphor.mobil3.TURN -n dev.phosphor.mobil3.debug/dev.phosphor.mobil3.TurnReceiver --ei deg 90 --ei sec 8
 */
internal object HeldTurn {
    private const val MAX_S = 60
    private val main = Handler(Looper.getMainLooper())
    private var turn: ((Int) -> Int)? = null
    private var home = 0
    var held = false
        private set
    private val letGo = Runnable {
        held = false
        turn?.invoke(home)
    }

    /** [turn] takes the degrees and answers the cardinal it stood at before. */
    fun listen(turn: (Int) -> Int) { this.turn = turn }

    fun hold(deg: Int, sec: Int) {
        val act = turn ?: return
        main.removeCallbacks(letGo)
        val before = act(Math.floorMod(deg, 360))
        if (!held) home = if (before in setOf(0, 90, 180, 270)) before else 0
        held = true
        main.postDelayed(letGo, sec.coerceIn(1, MAX_S) * 1000L)
    }
}

class TurnReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "dev.phosphor.mobil3.TURN") {
            HeldTurn.hold(intent.getIntExtra("deg", 90), intent.getIntExtra("sec", 8))
        }
    }
}
