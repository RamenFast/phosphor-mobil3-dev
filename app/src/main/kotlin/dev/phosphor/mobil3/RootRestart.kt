package dev.phosphor.mobil3

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Toast

/**
 * An app process born before the root provider this boot keeps a closed root door, and nothing
 * inside it can open it. A process born later has it open, so one restart heals a phone reboot.
 * The same answer also comes from a boot with no root at all, so a boot gets one restart by itself;
 * after that only a press restarts.
 */
internal object RootRestart {
    const val TRIED_BOOT = "root_restart_boot"
    const val AFTER = "root_restart_after"
    const val CAPTURE = "capture"
    const val ENABLE = "enable"

    fun heals(cause: String?, boot: Int, tried: Int, byHand: Boolean) =
        cause?.contains(RootCapturePolicy.DOOR_BLOCKED) == true && (byHand || boot != tried)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PhosphorApplication.RUNTIME_PREFERENCES_NAME, Context.MODE_PRIVATE)

    /** True when the restart is on its way: this process is about to be killed. */
    fun attempt(activity: Activity, cause: String?, byHand: Boolean, after: String): Boolean {
        val boot = Settings.Global.getInt(activity.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val prefs = prefs(activity)
        if (!heals(cause, boot, prefs.getInt(TRIED_BOOT, -1), byHand)) return false
        prefs.edit().putInt(TRIED_BOOT, boot).putString(AFTER, after).commit()
        Toast.makeText(activity, "Restarting once for root capture", Toast.LENGTH_SHORT).show()
        activity.startActivity(Intent(activity, RestartActivity::class.java).putExtra(RestartActivity.PID, Process.myPid()))
        return true
    }

    /** What the restarted app owes the press or the startup that met the closed door. Read once. */
    fun takeAfter(context: Context): String? = prefs(context).let { prefs ->
        prefs.getString(AFTER, null)?.also { prefs.edit().remove(AFTER).commit() }
    }
}

/** Lives in its own process so it can end the main one and open the app again. */
class RestartActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        intent.getIntExtra(PID, -1).takeIf { it > 0 && it != Process.myPid() }?.let(Process::killProcess)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
        Runtime.getRuntime().exit(0)
    }

    companion object { const val PID = "pid" }
}
