package dev.phosphor.mobil3.ui

/**
 * HDR beam: on a screen whose driver offers a 16-bit float surface, the scope draws in
 * linear extended sRGB and lifts the beam above SDR white. The graticule and the chrome
 * stay at SDR level. Off is the 8-bit sRGB surface, unchanged.
 */
internal object HdrBeamPolicy {
    const val KEY_ON = "hdr_beam"
    const val KEY_BOOST = "hdr_boost"
    const val DEFAULT_ON = false

    /** How many times SDR white the beam's peak is. 1 is the float surface with no lift. */
    const val DEFAULT_BOOST = 3f
    const val MIN_BOOST = 1f
    const val MAX_BOOST = 8f

    /** SurfaceControl.Transaction.setExtendedRangeBrightness arrived in Android 14. */
    const val EXTENDED_RANGE_SDK = 34

    /** The renderer's report, the same numbers as `hdr::STATE_*` in the Rust crate. */
    const val STATE_UNKNOWN = 0
    const val STATE_NOT_OFFERED = 1
    const val STATE_OFFERED = 2
    const val STATE_ACTIVE = 3

    fun boost(saved: Float): Float =
        if (saved.isFinite()) saved.coerceIn(MIN_BOOST, MAX_BOOST) else DEFAULT_BOOST

    /**
     * The ratio to ask the system for on the scope's surface: the boost when on, 1 (no
     * extended range) when off. Null when this Android has no such request.
     */
    fun surfaceRatio(on: Boolean, boost: Float, sdk: Int): Float? = when {
        sdk < EXTENDED_RANGE_SDK -> null
        on -> boost(boost)
        else -> 1f
    }

    /** The word after "HDR BEAM · " on the button. */
    fun chip(on: Boolean, state: Int): String = when {
        !on -> "off"
        state == STATE_NOT_OFFERED -> "on · not offered by this screen"
        state == STATE_ACTIVE -> "on"
        else -> "on · starting"
    }

    /** The line under the rule. `headroom` is what the screen gives right now, 1 = none. */
    fun note(state: Int, headroom: Float, sdk: Int): String = when {
        state == STATE_NOT_OFFERED ->
            "This screen's driver does not offer an HDR surface. The switch changes nothing here."
        sdk < EXTENDED_RANGE_SDK ->
            "Lifts the beam above white on an HDR screen. This Android version cannot ask " +
                "for the extra range, so the result depends on the phone."
        else ->
            "Lifts the beam above white. The grid and controls stay as they are. The screen " +
                "gives %.1f × headroom right now. It gives less as screen brightness goes up."
                    .format(if (headroom.isFinite()) headroom.coerceAtLeast(1f) else 1f)
    }
}
