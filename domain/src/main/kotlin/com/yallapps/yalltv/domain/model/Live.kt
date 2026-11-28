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
)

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

enum class PlaybackResolutionError { CHANNEL_NOT_FOUND, CONTENT_NOT_FOUND, MISSING_CREDENTIALS, PARENTAL_PIN_REQUIRED, PARENTAL_BLOCKED }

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
