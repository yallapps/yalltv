package com.yallapps.yalltv.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified

enum class YallThemeMode { DARK, BLACK, LIGHT, SYSTEM }

/** Accent families: [onDark] reads well on the dark themes, [onLight] keeps 4.5:1 contrast on light surfaces. */
enum class YallAccent(val onDark: Color, val onDarkBright: Color, val onLight: Color) {
    VIOLET(Color(0xFF8B6CFF), Color(0xFFB4A2FF), Color(0xFF5B3FE0)),
    BLUE(Color(0xFF4C9AFF), Color(0xFF8FC0FF), Color(0xFF1F63D6)),
    TEAL(Color(0xFF2DD4BF), Color(0xFF7FE8DA), Color(0xFF0F7E72)),
    AMBER(Color(0xFFFFB547), Color(0xFFFFD08A), Color(0xFFB45F00)),
    ROSE(Color(0xFFFF6B9A), Color(0xFFFFA3C0), Color(0xFFC2185B)),
}

/** What the user picked in Settings › Display. */
@Immutable
data class YallAppearance(
    val mode: YallThemeMode = YallThemeMode.DARK,
    val accent: YallAccent = YallAccent.VIOLET,
    val textScale: Float = 1f,
)

/** Builds the colour tokens for one theme. [dark] is resolved beforehand (SYSTEM follows the device). */
fun yallColors(mode: YallThemeMode, dark: Boolean, accent: YallAccent): YallColors = when {
    !dark -> lightColors(accent)
    mode == YallThemeMode.BLACK -> blackColors(accent)
    else -> darkColors(accent)
}

private fun darkColors(accent: YallAccent) = YallDarkColors.copy(
    accent = accent.onDark,
    accentBright = accent.onDarkBright,
    accentMuted = accent.onDark.copy(alpha = 0.18f),
    onAccent = YallPalette.NovaInk,
    focusRing = accent.onDark,
)

/** True black backgrounds (OLED panels switch those pixels off) with slightly lifted surfaces for depth. */
private fun blackColors(accent: YallAccent) = darkColors(accent).copy(
    background = Color.Black,
    surface = Color(0xFF0A0A0D),
    surfaceElevated = Color(0xFF141418),
    surfaceHighlight = Color(0xFF1E1E24),
    outline = Color(0xFF2C2C34),
    scrim = Color.Black,
)

private fun lightColors(accent: YallAccent) = YallColors(
    background = Color(0xFFF4F6FB),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEDF0F7),
    surfaceHighlight = Color(0xFFE0E5F0),
    accent = accent.onLight,
    accentBright = accent.onLight,
    accentMuted = accent.onLight.copy(alpha = 0.14f),
    onAccent = Color.White,
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF4B5563),
    textTertiary = Color(0xFF5F6B7A),
    outline = Color(0xFFC9D1E0),
    focusRing = accent.onLight,
    error = Color(0xFFC62828),
    success = Color(0xFF1B7F4B),
    warning = Color(0xFF9A5B00),
    live = YallPalette.LiveRed,
    scrim = Color(0xFFF4F6FB),
)

/** Every text style multiplied by [scale] (Settings › Display › Text size). */
fun YallTypography.scaled(scale: Float): YallTypography {
    if (scale == 1f) return this
    fun TextUnit.scaledBy(f: Float): TextUnit = if (isSpecified) this * f else this
    fun androidx.compose.ui.text.TextStyle.s() = copy(fontSize = fontSize.scaledBy(scale), lineHeight = lineHeight.scaledBy(scale))
    return YallTypography(
        display = display.s(),
        headline = headline.s(),
        title = title.s(),
        body = body.s(),
        label = label.s(),
        caption = caption.s(),
        overline = overline.s(),
    )
}
