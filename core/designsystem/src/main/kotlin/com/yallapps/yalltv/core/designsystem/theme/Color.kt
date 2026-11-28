package com.yallapps.yalltv.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * YallTV colour tokens ("Midnight" theme). Components read these semantic names, never raw hex values.
 *
 * Flat midnight-navy surfaces in a few clear steps, one signature accent — "Nova", an electric
 * violet — used for focus, selection and primary actions, and red only for live indicators.
 * Text colours keep at least 4.5:1 contrast on [background] and [surface].
 */
@Immutable
data class YallColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighlight: Color,
    val accent: Color,
    /** Lighter accent for small text on dark surfaces and for glows. */
    val accentBright: Color,
    val accentMuted: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val outline: Color,
    val focusRing: Color,
    val error: Color,
    val success: Color,
    val warning: Color,
    /** Live badges and "on air" markers only. */
    val live: Color,
    /** Colour artwork fades into (captions over images). */
    val scrim: Color,
)

internal object YallPalette {
    val Midnight950 = Color(0xFF080E1A)
    val Midnight900 = Color(0xFF0B1220)
    val Midnight850 = Color(0xFF101A2E)
    val Midnight800 = Color(0xFF16223A)
    val Midnight700 = Color(0xFF1E2D4A)
    val Midnight600 = Color(0xFF2A3D62)
    val Nova = Color(0xFF8B6CFF)
    val NovaBright = Color(0xFFB4A2FF)
    val NovaInk = Color(0xFF12082E)
    val Frost100 = Color(0xFFEEF3FF)
    val Frost300 = Color(0xFFB7C4DD)
    val Frost500 = Color(0xFF8494B3)
    val Coral = Color(0xFFFF8A80)
    val Mint = Color(0xFF3DDC97)
    val Amber = Color(0xFFFFC266)
    val LiveRed = Color(0xFFEF3B4A)
}

val YallDarkColors = YallColors(
    background = YallPalette.Midnight900,
    surface = YallPalette.Midnight850,
    surfaceElevated = YallPalette.Midnight800,
    surfaceHighlight = YallPalette.Midnight700,
    accent = YallPalette.Nova,
    accentBright = YallPalette.NovaBright,
    accentMuted = YallPalette.Nova.copy(alpha = 0.18f),
    onAccent = YallPalette.NovaInk,
    textPrimary = YallPalette.Frost100,
    textSecondary = YallPalette.Frost300,
    textTertiary = YallPalette.Frost500,
    outline = YallPalette.Midnight600,
    focusRing = YallPalette.Nova,
    error = YallPalette.Coral,
    success = YallPalette.Mint,
    warning = YallPalette.Amber,
    live = YallPalette.LiveRed,
    scrim = YallPalette.Midnight950,
)

/** Accent fill (flat): kept as a brush so components can switch to a gradient in one place if ever needed. */
fun YallColors.accentGradient(): Brush = Brush.linearGradient(listOf(accent, accent))
