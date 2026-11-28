package com.yallapps.yalltv.domain.model

data class LiveCategory(
    val id: Long,
    val sourceId: Long,
    val name: String,
    val channelCount: Int,
    /** Restricted by parental controls (playing needs the PIN). */
    val locked: Boolean = false,
)

data class LiveChannel(
    val id: Long,
    val sourceId: Long,
    val categoryId: Long?,
    val name: String,
    val logoUrl: String?,
    val number: Int?,
    val tvgId: String?,
    val isFavorite: Boolean,
    /** Days of replay (catch-up) the provider keeps for this channel; 0 = no replay. */
    val catchupDays: Int = 0,
)

/**
 * How a channel's past programmes are requested. Xtream panels use their `timeshift` endpoint; M3U
 * playlists announce it with `catchup` / `catchup-source` (Kodi IPTV Simple conventions).
 */
enum class CatchupType {
    /** Xtream panel timeshift endpoint, credentials rebuilt at play time. */
    XTREAM,

    /** `catchup-source` is a complete URL template. */
    DEFAULT,

    /** `catchup-source` is appended to the live URL. */
    APPEND,

    /** `utc` / `lutc` query parameters added to the live URL. */
    SHIFT,

    /** Flussonic archive paths (`index-<start>-<duration>.m3u8`, `timeshift_abs-<start>.ts`). */
    FLUSSONIC,

    /** Xtream-style live URL in an M3U playlist, rewritten to its `timeshift` path. */
    XC,
    ;

    companion object {
        /** Reads an M3U `catchup` / `catchup-type` value; null when unknown or absent. */
        fun fromM3u(value: String?): CatchupType? = when (value?.trim()?.lowercase()) {
            "default" -> DEFAULT
            "append" -> APPEND
            "shift", "timeshift" -> SHIFT
            "flussonic", "flussonic-hls", "flussonic-ts", "fs" -> FLUSSONIC
            "xc" -> XC
            else -> null
        }
    }
}

object Catchup {
    /** Longest replay honoured, matching the past days the guide keeps. */
    const val MAX_DAYS = 7
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    /** A programme can be replayed once started, while still inside the channel's replay window. */
    fun isAvailable(programme: Programme, catchupDays: Int, now: Long): Boolean =
        catchupDays > 0 &&
            programme.stopMillis > programme.startMillis &&
            programme.startMillis < now &&
            programme.startMillis >= now - catchupDays.coerceAtMost(MAX_DAYS) * DAY_MILLIS
}

/** Which list of channels the user is browsing (also defines zapping order in the player). */
sealed interface ChannelFilter {
    data object All : ChannelFilter
    data object Favorites : ChannelFilter
    data object Recent : ChannelFilter
    data class Category(val categoryId: Long) : ChannelFilter
}

data class SearchResults(
    val query: String,
    val channels: List<LiveChannel>,
    val categories: List<LiveCategory>,
) {
    val isEmpty: Boolean get() = channels.isEmpty() && categories.isEmpty()
}

enum class StreamFormat { HLS, OTHER }

/**
 * Everything the player needs. [url] may embed credentials (Xtream): it must never be logged,
 * persisted or shown; [toString] redacts it.
 */
class PlaybackSource(
    val url: String,
    val format: StreamFormat,
    val userAgent: String?,
    val referrer: String?,
) {
    override fun toString() = "PlaybackSource(format=$format, url=<redacted>)"
}

enum class PlaybackResolutionError { CHANNEL_NOT_FOUND, CONTENT_NOT_FOUND, MISSING_CREDENTIALS, PARENTAL_PIN_REQUIRED, PARENTAL_BLOCKED, CATCHUP_UNAVAILABLE }

class PlaybackResolutionException(val error: PlaybackResolutionError) : Exception(error.name)

/** Stable string form of [ChannelFilter] for navigation arguments and saved state. */
object ChannelFilterCodec {
    fun encode(filter: ChannelFilter): String = when (filter) {
        ChannelFilter.All -> "all"
        ChannelFilter.Favorites -> "favorites"
        ChannelFilter.Recent -> "recent"
        is ChannelFilter.Category -> "category:${filter.categoryId}"
    }

    fun decode(value: String?): ChannelFilter = when {
        value == "favorites" -> ChannelFilter.Favorites
        value == "recent" -> ChannelFilter.Recent
        value != null && value.startsWith("category:") ->
            value.removePrefix("category:").toLongOrNull()?.let { ChannelFilter.Category(it) } ?: ChannelFilter.All
        else -> ChannelFilter.All
    }
}
