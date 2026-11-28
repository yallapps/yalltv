package com.yallapps.yalltv.domain.model

/** Device-local user preferences. */
data class UserPreferences(
    /** Disables decorative motion (focus zoom, transitions) for comfort and low-end devices. */
    val reduceMotion: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: AccentColor = AccentColor.VIOLET,
    val textSize: TextSize = TextSize.DEFAULT,
    /** Profiles that use simple mode (six large tiles on Home). */
    val simpleModeProfiles: Set<Long> = emptySet(),
)

/** DARK is the signature "Midnight" look; BLACK uses true black for OLED screens; SYSTEM follows the device. */
enum class ThemeMode { DARK, BLACK, LIGHT, SYSTEM }

enum class AccentColor { VIOLET, BLUE, TEAL, AMBER, ROSE }

enum class TextSize(val scale: Float) { SMALL(0.9f), DEFAULT(1f), LARGE(1.15f), EXTRA_LARGE(1.3f) }
