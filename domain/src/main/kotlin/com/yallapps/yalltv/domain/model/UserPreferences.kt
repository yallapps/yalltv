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
    /** Disk space for pausing live channels (recorded to the app cache while paused). */
    val livePause: LivePauseBuffer = LivePauseBuffer.GB_1,
    /** Home rows chosen by each profile; profiles without an entry use the default layout. */
    val homeLayouts: Map<Long, HomeLayout> = emptyMap(),
    /** How host names are resolved; public resolvers use DNS-over-HTTPS and fall back to the device DNS. */
    val dns: DnsProvider = DnsProvider.SYSTEM,
    /** For modest boxes: no channel previews, smaller playback buffers. */
    val memorySaver: Boolean = false,
    /** Additional XMLTV guide per source id, completing channels its main guide leaves empty. */
    val extraGuides: Map<Long, String> = emptyMap(),
    /** Phone remote over the local network; off by default. */
    val phoneRemote: Boolean = false,
) {
    fun homeLayout(profileId: Long): HomeLayout = homeLayouts[profileId] ?: HomeLayout()
}

enum class DnsProvider { SYSTEM, CLOUDFLARE, GOOGLE, QUAD9 }

/** Size of the live pause buffer; OFF disables live pause. */
enum class LivePauseBuffer(val megabytes: Int) { OFF(0), MB_512(512), GB_1(1024), GB_2(2048) }

/** DARK is the signature "Midnight" look; BLACK uses true black for OLED screens; SYSTEM follows the device. */
enum class ThemeMode { DARK, BLACK, LIGHT, SYSTEM }

enum class AccentColor { VIOLET, BLUE, TEAL, AMBER, ROSE }

enum class TextSize(val scale: Float) { SMALL(0.9f), DEFAULT(1f), LARGE(1.15f), EXTRA_LARGE(1.3f) }
