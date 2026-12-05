package dev.phosphor.mobil3.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Who is told that a finger holds a slider. The settings glass listens, and clears; by default nobody does. */
internal val LocalSliderHold = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
internal fun SliderLane(
    p: Palette,
    fraction: Float,
    modifier: Modifier = Modifier,
    highFraction: Float? = null,
    // A kept range whose die is armed: on the settings glass its band takes the beam's colour.
    armed: Boolean = false,
    // The range a fader's armed die rolls in, marked on the fader's own track.
    band: ClosedFloatingPointRange<Float>? = null,
    onStart: (Float) -> Unit = {},
    onChange: (Float) -> Unit,
) {
    val hold = LocalSliderHold.current
    var held by remember { mutableStateOf(false) }
    // A lane stands only on the settings glass and wears the glass's fader (ui/GlassRows.kt).
    // The gesture is the seek rule's own.
    Box(
        modifier.padding(horizontal = GlassFader.LANE_INSET.dp)
            .height(SliderGeometry.HIT_LANE_DP.dp)
            .consoleSeekGesture(
                durationMs = 1L,
                // The gesture ends every sequence it started with exactly one commit or one cancel.
                onStart = { held = true; hold(true); onStart(it) },
                onScrub = onChange,
                onCommit = { onChange(it); held = false; hold(false) },
                onCancel = { held = false; hold(false) },
            )
            .glassFaderTrack(p, fraction, highFraction, armed, held, band),
    )
}

// ── Haptics map (UX-SPEC §3, low intensities) ─────────────────────────────────
object Haptics {
    fun light(v: View) = v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    fun medium(v: View) = v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    fun doubleTick(v: View) { // the postcard "postmark"
        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        v.postDelayed({ v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }, 90)
    }
}

// ── Flat hairline chrome (everything that is not one of the three stones) ─────
@Composable
fun FlatKey(
    label: String,
    p: Palette,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    designator: String? = null,
    onClick: () -> Unit,
) {
    // Instant press feedback (the responsiveness pass): tint + accent rim on
    // finger-down, zero animation delay — flat keys answer immediately.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val style = LocalRoomStyle.current
    Box(
        modifier
            .height(Dim.flatKey)
            .background(if (pressed) p.accent.copy(alpha = 0.10f) else Color.Transparent)
            .border(Dim.hairline, if (active || pressed) p.accent else p.line)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        // UI-locked mode: the label stays upright toward the viewing edge, through
        // the one correct primitive (re-measures, never clips) — not a naive spin.
        UprightCell {
            Mono(label, if (active || pressed) p.accent else p.ink2, Type.data)
        }
        // Service-bench designator (`V2` for the tube, `J1` for the input jack):
        // a silk-screened part number in the corner, Annotated rooms only.
        if (style.designators && designator != null) {
            Mono(
                designator, p.muted, Type.dataXs,
                Modifier.align(Alignment.TopStart).padding(top = 1.dp),
                letterSpacing = 1.2.sp,
            )
        }
    }
}

@Composable
fun SheetRow(
    label: String,
    p: Palette,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    trailing: String? = null,
    glyph: SettingsGlyph? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .border(Dim.hairline, if (checked) p.accent else p.line)
            .padding(Dim.rowPad),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            glyph?.let {
                SettingsGlyphIcon(it, p, 20.dp)
                Spacer(Modifier.width(Dim.gap))
            }
            Mono(
                (if (checked) "✓ " else "") + label,
                if (checked) p.accent else p.ink,
                Type.dataLg,
            )
        }
        trailing?.let {
            Mono(it, p.muted, Type.data, Modifier.align(Alignment.CenterEnd))
        }
    }
    androidx.compose.foundation.layout.Spacer(Modifier.height(Dim.gap))
}

// A hairline section heading — hierarchy, never a box.
@Composable
fun SectionHeading(text: String, p: Palette, modifier: Modifier = Modifier) {
    val style = LocalRoomStyle.current
    if (style.designators) {
        // Service-manual annotation: the heading extends a dotted leader line to
        // the margin, like a callout in an exploded diagram.
        Row(
            modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono(text, p.muted, Type.dataSm, letterSpacing = 1.2.sp)
            Spacer(Modifier.width(6.dp))
            Canvas(Modifier.weight(1f).height(1.dp)) {
                drawLine(
                    p.line,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                        floatArrayOf(2.dp.toPx(), 4.dp.toPx())
                    ),
                )
            }
        }
    } else {
        Mono(text, p.muted, Type.dataSm, modifier.padding(top = 14.dp, bottom = 6.dp))
    }
}

// Semantic constant for swatch color type (moved from ScopeModel usage sites).
typealias BeamSwatchColor = Color
