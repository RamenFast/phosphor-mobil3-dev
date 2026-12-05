package dev.phosphor.mobil3.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Each room defines control character, motion, density, and panel treatment.
// Glass is the only built-in room that rounds controls.

enum class ChromeCharacter {
    /** Carved stone — bevels, catch-light, dimensional importance (the reference). */
    Carved,
    /** The void — no fills, engraved hairline outlines, importance via accent weight. */
    Engraved,
    /** The service bench — carved base + part-number designators + leader lines. */
    Annotated,
    /** Liquid glass — translucent slabs, specular rims, room-scoped rounding. */
    Glass,
}

enum class MotionFeel {
    /** Standard decelerate/settle curves. */
    Eased,
    /** Hard, fast cuts (the void: importance without ornament). */
    Cut,
    /** Quantized steps — a rotary switch, not a spring (the bench). */
    Detented,
    /** Gentle spring settle with slight overshoot (glass — the one room that bounces). */
    Springy,
}

@Immutable
data class RoomStyle(
    val character: ChromeCharacter = ChromeCharacter.Carved,
    val motion: MotionFeel = MotionFeel.Eased,
    /** Multiplies animation durations (the void halves them). */
    val durationScale: Float = 1f,
    /** Multiplies paddings/gaps (the bench tightens one notch). */
    val densityScale: Float = 1f,
    /** Corner rounding — 0 everywhere except Glass (room-scoped sanction). */
    val cornerRadius: Dp = 0.dp,
    /** Prose renders in the mono face (service manuals are line-printer set). */
    val monoProse: Boolean = false,
    /** Part-number designators + dotted leaders (`V2 · MODE`). */
    val designators: Boolean = false,
    /** Multiplies sheet/console surface alpha (glass runs far more translucent). */
    val panelAlphaScale: Float = 1f,
)

val CarvedStyle = RoomStyle()
val VoidStyle = RoomStyle(
    character = ChromeCharacter.Engraved,
    motion = MotionFeel.Cut,
    durationScale = 0.5f,
)
val BenchStyle = RoomStyle(
    character = ChromeCharacter.Annotated,
    motion = MotionFeel.Detented,
    densityScale = 0.9f,
    monoProse = true,
    designators = true,
)
val GlassStyle = RoomStyle(
    character = ChromeCharacter.Glass,
    motion = MotionFeel.Springy,
    cornerRadius = 12.dp,
    panelAlphaScale = 0.62f,
)

private val styleById = mapOf(
    "amoled" to VoidStyle,
    "glass" to GlassStyle,
)

/** Every palette carries its personality; the other rooms live in the reference. */
val Palette.style: RoomStyle
    get() = styleById[id] ?: CarvedStyle

/** Provided at the PhosphorScreen root from the DISPLAYED room (crossfade-aware). */
val LocalRoomStyle = compositionLocalOf { CarvedStyle }

// FEEL selects its coupled defaults. Explicit controls win. Null follows that base.
@Immutable
data class StyleOverride(
    val character: ChromeCharacter? = null,
    val motion: MotionFeel? = null,
    val radiusDp: Int? = null,
    val designators: Boolean? = null,
)

fun RoomStyle.overridden(o: StyleOverride): RoomStyle {
    val base = when (o.character) {
        ChromeCharacter.Carved -> CarvedStyle
        ChromeCharacter.Engraved -> VoidStyle
        ChromeCharacter.Annotated -> BenchStyle
        ChromeCharacter.Glass -> GlassStyle
        null -> this
    }
    return base.copy(
        motion = o.motion ?: base.motion,
        durationScale = when (o.motion) {
            MotionFeel.Cut -> VoidStyle.durationScale
            null -> base.durationScale
            else -> CarvedStyle.durationScale
        },
        cornerRadius = o.radiusDp?.dp ?: base.cornerRadius,
        designators = o.designators ?: base.designators,
    )
}

/**
 * What the LOOK door offers for each override, and the word each value goes by. The first
 * of each is null, "match": follow FEEL, or the room where FEEL matches too.
 */
object StyleChoices {
    val feel: List<ChromeCharacter?> = listOf(null) + ChromeCharacter.entries
    val motion: List<MotionFeel?> = listOf(null) + MotionFeel.entries
    val corners: List<Int?> = listOf(null, 0, 8, 12)
    val labels: List<Boolean?> = listOf(null, true, false)

    const val MATCH = "match"

    fun feelWord(value: ChromeCharacter?): String = value?.name?.lowercase() ?: MATCH
    fun motionWord(value: MotionFeel?): String = value?.name?.lowercase() ?: MATCH
    fun cornersWord(value: Int?): String = value?.let { "${it}dp" } ?: MATCH
    fun labelsWord(value: Boolean?): String = when (value) {
        null -> MATCH
        true -> "part-nos"
        false -> "plain"
    }
}
