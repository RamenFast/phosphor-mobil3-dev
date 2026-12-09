package dev.phosphor.mobil3

enum class CaptureBackend { STANDARD, ROOT }

internal object RootCapturePolicy {
    const val ENABLED = "root_capture_enabled"
    const val PROFILE_ACK = "root_capture_profile_ack"
    const val CAPABILITY = "48 kHz stereo"
    /** The launcher's word for a root door closed to this process. `DOOR_BLOCKED` in the launcher's lib.rs. */
    const val DOOR_BLOCKED = "root_door_blocked"
    fun backend(enabled: Boolean, acknowledged: Boolean, explicitStandard: Boolean = false) =
        if (enabled && acknowledged && !explicitStandard) CaptureBackend.ROOT else CaptureBackend.STANDARD
    fun mayAuthorize(explicitEnable: Boolean, acknowledged: Boolean) = explicitEnable && acknowledged
    fun owns(backend: CaptureBackend, running: Boolean, projection: Boolean, record: Boolean, helper: Boolean) =
        running && when (backend) {
            CaptureBackend.STANDARD -> projection && record && !helper
            CaptureBackend.ROOT -> helper && !projection && !record
        }
}

/** Shared by authorization, product and the fixed debug feasibility entry. */
internal object RootHelperLease {
    private var active = false
    private var uncertain = false
    /** The capture helper unregisters a mix an earlier helper left behind, so it alone may start after an unconfirmed cleanup. */
    @Synchronized fun acquire(heals: Boolean = false) {
        check(!active && (heals || !uncertain)) { "Root helper is active or cleanup is unconfirmed. Stop capture before retrying" }
        active = true
    }
    @Synchronized fun release(clean: Boolean, healed: Boolean = false) { active = false; uncertain = if (clean && healed) false else uncertain || !clean }
    @Synchronized fun available() = !active && !uncertain
}

/** A cancelled queued debug start never gains ownership after its caller times out. */
internal class RootStartGate {
    private val active = java.util.concurrent.atomic.AtomicBoolean(true)
    fun accepts() = active.get()
    fun cancel() { active.set(false) }
}
