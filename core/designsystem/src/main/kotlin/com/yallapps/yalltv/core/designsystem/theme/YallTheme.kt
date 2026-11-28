package com.yallapps.yalltv.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.MaterialTheme as MobileMaterialTheme
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme
import androidx.tv.material3.lightColorScheme as tvLightColorScheme

val LocalYallColors = staticCompositionLocalOf { YallDarkColors }
val LocalYallTypography = staticCompositionLocalOf { MobileTypography }

/** When true, components drop decorative motion (focus zoom, pulsing, transitions). */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Entry point for design tokens inside composables: `YallTheme.colors.accent`. */
object YallTheme {
    val colors: YallColors
        @Composable @ReadOnlyComposable
        get() = LocalYallColors.current

    val typography: YallTypography
        @Composable @ReadOnlyComposable
        get() = LocalYallTypography.current

    val reduceMotion: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalReduceMotion.current
}

/** Theme for phones and tablets (Material 3 components). */
@Composable
fun YallMobileTheme(reduceMotion: Boolean = false, appearance: YallAppearance = YallAppearance(), content: @Composable () -> Unit) {
    val dark = appearance.isDark()
    val colors = yallColors(appearance.mode, dark, appearance.accent)
    CompositionLocalProvider(
        LocalYallColors provides colors,
        LocalYallTypography provides MobileTypography.scaled(appearance.textScale),
        LocalReduceMotion provides reduceMotion,
    ) {
        MobileMaterialTheme(colorScheme = materialScheme(colors, dark), content = content)
    }
}

/** Theme for Android TV / Google TV (TV Material components, focus-driven). */
@Composable
fun YallTvTheme(reduceMotion: Boolean = false, appearance: YallAppearance = YallAppearance(), content: @Composable () -> Unit) {
    val dark = appearance.isDark()
    val colors = yallColors(appearance.mode, dark, appearance.accent)
    CompositionLocalProvider(
        LocalYallColors provides colors,
        LocalYallTypography provides TvTypography.scaled(appearance.textScale),
        LocalReduceMotion provides reduceMotion,
    ) {
        TvMaterialTheme(
            colorScheme = if (dark) tvDarkColorScheme(
                primary = colors.accent,
                onPrimary = colors.onAccent,
                secondary = colors.accent,
                onSecondary = colors.onAccent,
                secondaryContainer = colors.accentMuted,
                onSecondaryContainer = colors.accent,
                background = colors.background,
                onBackground = colors.textPrimary,
                surface = colors.surface,
                onSurface = colors.textPrimary,
                surfaceVariant = colors.surfaceElevated,
                onSurfaceVariant = colors.textSecondary,
                inverseSurface = colors.textPrimary,
                inverseOnSurface = colors.background,
                error = colors.error,
                border = colors.focusRing,
                borderVariant = colors.outline,
            ) else tvLightColorScheme(
                primary = colors.accent,
                onPrimary = colors.onAccent,
                secondary = colors.accent,
                onSecondary = colors.onAccent,
                secondaryContainer = colors.accentMuted,
                onSecondaryContainer = colors.accent,
                background = colors.background,
                onBackground = colors.textPrimary,
                surface = colors.surface,
                onSurface = colors.textPrimary,
                surfaceVariant = colors.surfaceElevated,
                onSurfaceVariant = colors.textSecondary,
                inverseSurface = colors.textPrimary,
                inverseOnSurface = colors.background,
                error = colors.error,
                border = colors.focusRing,
                borderVariant = colors.outline,
            ),
            // Material 3 is also provided on TV for components without a TV counterpart (text fields).
        ) { MobileMaterialTheme(colorScheme = materialScheme(colors, dark), content = content) }
    }
}

@Composable
private fun YallAppearance.isDark(): Boolean = when (mode) {
    YallThemeMode.LIGHT -> false
    YallThemeMode.SYSTEM -> isSystemInDarkTheme()
    YallThemeMode.DARK, YallThemeMode.BLACK -> true
}

private fun materialScheme(colors: YallColors, dark: Boolean) = if (!dark) {
    lightColorScheme(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        secondary = colors.accent,
        onSecondary = colors.onAccent,
        secondaryContainer = colors.accentMuted,
        onSecondaryContainer = colors.accent,
        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.surface,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.surfaceElevated,
        onSurfaceVariant = colors.textSecondary,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.surfaceElevated,
        surfaceContainerHighest = colors.surfaceHighlight,
        error = colors.error,
        outline = colors.outline,
        outlineVariant = colors.outline,
    )
} else darkColorScheme(
    primary = colors.accent,
    onPrimary = colors.onAccent,
    secondary = colors.accent,
    onSecondary = colors.onAccent,
    secondaryContainer = colors.accentMuted,
    onSecondaryContainer = colors.accent,
    background = colors.background,
    onBackground = colors.textPrimary,
    surface = colors.surface,
    onSurface = colors.textPrimary,
    surfaceVariant = colors.surfaceElevated,
    onSurfaceVariant = colors.textSecondary,
    surfaceContainer = colors.surface,
    surfaceContainerHigh = colors.surfaceElevated,
    surfaceContainerHighest = colors.surfaceHighlight,
    error = colors.error,
    outline = colors.outline,
    outlineVariant = colors.outline,
)
