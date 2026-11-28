package com.yallapps.yalltv.data.xtream

import kotlinx.serialization.json.JsonObject

internal fun httpUrlOrNull(value: String?): String? =
    value?.trim()?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }

private fun JsonObject.rating(): Double? =
    this["rating"].asStringOrNull()?.toDoubleOrNull()?.takeIf { it in 0.0..10.0 }
        ?: this["rating_5based"].asStringOrNull()?.toDoubleOrNull()?.takeIf { it in 0.0..5.0 }?.times(2)

private fun JsonObject.year(vararg keys: String): Int? =
    keys.firstNotNullOfOrNull { this[it].asStringOrNull()?.take(4)?.toIntOrNull() }?.takeIf { it in 1900..2100 }

private val extensionPattern = Regex("^[A-Za-z0-9]{1,5}$")

internal fun JsonObject.toVodStream(): XtreamVodStream? {
    val id = this["stream_id"].asLongOrNull() ?: return null
    val name = this["name"].asStringOrNull()?.trim().orEmpty().ifEmpty { return null }
    return XtreamVodStream(
        streamId = id,
        name = name,
        posterUrl = httpUrlOrNull(this["stream_icon"].asStringOrNull()),
        categoryId = this["category_id"].asStringOrNull(),
        containerExtension = this["container_extension"].asStringOrNull()?.takeIf { extensionPattern.matches(it) } ?: "mp4",
        rating = rating(),
        addedAtEpochMillis = this["added"].asLongOrNull()?.takeIf { it > 0 }?.times(1000),
    )
}

internal fun JsonObject.toSeries(): XtreamSeries? {
    val id = this["series_id"].asLongOrNull() ?: return null
    val name = this["name"].asStringOrNull()?.trim().orEmpty().ifEmpty { return null }
    return XtreamSeries(
        seriesId = id,
        name = name,
        posterUrl = httpUrlOrNull(this["cover"].asStringOrNull()),
        categoryId = this["category_id"].asStringOrNull(),
        plot = this["plot"].asStringOrNull()?.trim()?.take(4_000),
        year = year("releaseDate", "release_date", "year"),
        rating = rating(),
    )
}

internal fun JsonObject.toEpisode(defaultSeason: Int? = null): XtreamEpisode? {
    val id = this["id"].asLongOrNull() ?: return null
    val info = this["info"] as? JsonObject
    val season = this["season"].asIntOrNull() ?: info?.get("season").asIntOrNull() ?: defaultSeason ?: return null
    val number = this["episode_num"].asIntOrNull() ?: return null
    return XtreamEpisode(
        id = id,
        season = season,
        episode = number,
        title = this["title"].asStringOrNull()?.trim().orEmpty().ifEmpty { "Episode $number" },
        plot = info?.get("plot").asStringOrNull()?.trim()?.take(4_000),
        durationSeconds = info?.get("duration_secs").asLongOrNull()?.takeIf { it > 0 },
        imageUrl = httpUrlOrNull(info?.get("movie_image").asStringOrNull()),
        containerExtension = this["container_extension"].asStringOrNull()?.takeIf { extensionPattern.matches(it) } ?: "mp4",
    )
}
