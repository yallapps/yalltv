package com.yallapps.yalltv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A movie from a user source. Xtream rows keep only the stream id: URLs are built at play time. */
@Entity(
    tableName = "movies",
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [
        Index(value = ["source_id", "generation", "stable_key"], unique = true),
        Index(value = ["source_id", "generation", "position"]),
        Index(value = ["category_id", "position"]),
        Index(value = ["normalized_name"]),
    ],
)
data class MovieEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    val generation: Int,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    @ColumnInfo(name = "stable_key") val stableKey: String,
    val name: String,
    @ColumnInfo(name = "normalized_name") val normalizedName: String,
    @ColumnInfo(name = "poster_url") val posterUrl: String?,
    val plot: String?,
    val year: Int?,
    val rating: Double?,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Long?,
    @ColumnInfo(name = "stream_url") val streamUrl: String?,
    @ColumnInfo(name = "xtream_stream_id") val xtreamStreamId: Long?,
    @ColumnInfo(name = "container_ext") val containerExtension: String?,
    @ColumnInfo(name = "user_agent") val userAgent: String?,
    val referrer: String?,
    @ColumnInfo(name = "details_loaded") val detailsLoaded: Boolean,
    val position: Int,
)

@Entity(
    tableName = "series",
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [
        Index(value = ["source_id", "generation", "stable_key"], unique = true),
        Index(value = ["source_id", "generation", "position"]),
        Index(value = ["category_id", "position"]),
        Index(value = ["normalized_name"]),
    ],
)
data class SeriesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    val generation: Int,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    @ColumnInfo(name = "stable_key") val stableKey: String,
    val name: String,
    @ColumnInfo(name = "normalized_name") val normalizedName: String,
    @ColumnInfo(name = "poster_url") val posterUrl: String?,
    val plot: String?,
    val year: Int?,
    val rating: Double?,
    @ColumnInfo(name = "xtream_series_id") val xtreamSeriesId: Long?,
    /** Xtream episodes are fetched lazily when the series is opened; M3U episodes at import. */
    @ColumnInfo(name = "episodes_loaded_at") val episodesLoadedAt: Long?,
    val position: Int,
)

@Entity(
    tableName = "episodes",
    foreignKeys = [ForeignKey(SeriesEntity::class, ["id"], ["series_id"], onDelete = ForeignKey.CASCADE)],
    indices = [
        Index(value = ["series_id", "stable_key"], unique = true),
        Index(value = ["series_id", "season", "episode"]),
        Index(value = ["source_id", "stable_key"]),
    ],
)
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "series_id") val seriesId: Long,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "stable_key") val stableKey: String,
    val season: Int,
    val episode: Int,
    val title: String,
    val plot: String?,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Long?,
    @ColumnInfo(name = "image_url") val imageUrl: String?,
    @ColumnInfo(name = "stream_url") val streamUrl: String?,
    @ColumnInfo(name = "xtream_episode_id") val xtreamEpisodeId: Long?,
    @ColumnInfo(name = "container_ext") val containerExtension: String?,
    @ColumnInfo(name = "user_agent") val userAgent: String?,
    val referrer: String?,
)

/** Resume position and watch history, keyed by stable key so it survives re-imports. */
@Entity(
    tableName = "playback_progress",
    primaryKeys = ["profile_id", "source_id", "content_type", "stable_key"],
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["updated_at"]), Index(value = ["source_id", "stable_key"])],
)
data class PlaybackProgressEntity(
    @ColumnInfo(name = "profile_id", defaultValue = "1") val profileId: Long = DEFAULT_PROFILE_ID,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    /** MOVIE or EPISODE. */
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "stable_key") val stableKey: String,
    @ColumnInfo(name = "position_ms") val positionMillis: Long,
    @ColumnInfo(name = "duration_ms") val durationMillis: Long,
    val completed: Boolean,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** XMLTV channel identity: one row per display name, used to match playlist channels. */
@Entity(
    tableName = "epg_channels",
    primaryKeys = ["source_id", "generation", "epg_channel_id", "normalized_name"],
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["source_id", "generation", "normalized_name"]), Index(value = ["source_id", "generation", "match_key"])],
)
data class EpgChannelEntity(
    @ColumnInfo(name = "source_id") val sourceId: Long,
    val generation: Int,
    @ColumnInfo(name = "epg_channel_id") val epgChannelId: String,
    @ColumnInfo(name = "normalized_name") val normalizedName: String,
    @ColumnInfo(name = "match_key") val matchKey: String? = null,
)

@Entity(
    tableName = "programmes",
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [
        Index(value = ["source_id", "generation", "epg_channel_id", "start_at"]),
        Index(value = ["normalized_title"]),
    ],
)
data class ProgrammeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    val generation: Int,
    @ColumnInfo(name = "epg_channel_id") val epgChannelId: String,
    @ColumnInfo(name = "start_at") val startAt: Long,
    @ColumnInfo(name = "stop_at") val stopAt: Long,
    val title: String,
    @ColumnInfo(name = "normalized_title") val normalizedTitle: String,
    val subtitle: String?,
    val description: String?,
    val category: String?,
)

// ---- Projections --------------------------------------------------------------------------------

data class MovieRow(
    val id: Long,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    val name: String,
    @ColumnInfo(name = "poster_url") val posterUrl: String?,
    val plot: String?,
    val year: Int?,
    val rating: Double?,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Long?,
    @ColumnInfo(name = "position_ms") val positionMillis: Long?,
    @ColumnInfo(name = "duration_ms") val progressDurationMillis: Long?,
    val completed: Boolean?,
)

data class EpisodeRow(
    val id: Long,
    @ColumnInfo(name = "series_id") val seriesId: Long,
    val season: Int,
    val episode: Int,
    val title: String,
    val plot: String?,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Long?,
    @ColumnInfo(name = "image_url") val imageUrl: String?,
    @ColumnInfo(name = "position_ms") val positionMillis: Long?,
    @ColumnInfo(name = "duration_ms") val progressDurationMillis: Long?,
    val completed: Boolean?,
)

data class ContinueWatchingRow(
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "content_id") val contentId: Long,
    val title: String,
    val subtitle: String?,
    @ColumnInfo(name = "poster_url") val posterUrl: String?,
    @ColumnInfo(name = "position_ms") val positionMillis: Long,
    @ColumnInfo(name = "duration_ms") val durationMillis: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

data class SeriesRow(
    val id: Long,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    val name: String,
    @ColumnInfo(name = "poster_url") val posterUrl: String?,
    val plot: String?,
    val year: Int?,
    val rating: Double?,
)

data class ProgrammeSearchRow(
    @ColumnInfo(name = "channel_id") val channelId: Long,
    @ColumnInfo(name = "channel_name") val channelName: String,
    val id: Long,
    val title: String,
    val subtitle: String?,
    @ColumnInfo(name = "start_at") val startAt: Long,
    @ColumnInfo(name = "stop_at") val stopAt: Long,
)

/** Guide channel chosen by the user for a playlist channel; survives re-imports and guide refreshes. */
@Entity(
    tableName = "epg_mappings",
    primaryKeys = ["source_id", "stable_key"],
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
)
data class EpgMappingEntity(
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "stable_key") val stableKey: String,
    @ColumnInfo(name = "epg_channel_id") val epgChannelId: String,
)
