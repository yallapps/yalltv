package com.yallapps.yalltv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "live_categories",
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["source_id", "generation", "position"])],
)
data class LiveCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    val generation: Int,
    /** group-title (M3U) or category_id (Xtream). */
    @ColumnInfo(name = "remote_key") val remoteKey: String,
    val name: String,
    val position: Int,
    /** LIVE, MOVIE or SERIES: each content type has its own categories. */
    @ColumnInfo(name = "content_type", defaultValue = "LIVE") val contentType: String = "LIVE",
    /** Name looks like adult content (detected at import); hidden when the "hide adult" option is on. */
    @ColumnInfo(name = "is_adult", defaultValue = "0") val isAdult: Boolean = false,
)

/**
 * A playable entry. Live entries are listed in Phase 1; VOD entries found in M3U playlists are
 * kept (kind MOVIE/SERIES) for the movies & series features.
 *
 * `stream_url` is null for Xtream entries: their URL is rebuilt at play time from the encrypted
 * credentials, so the database never stores Xtream passwords.
 */
@Entity(
    tableName = "channels",
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [
        Index(value = ["source_id", "generation", "stable_key"], unique = true),
        Index(value = ["source_id", "generation", "kind", "position"]),
        Index(value = ["category_id", "kind", "position"]),
        Index(value = ["normalized_name"]),
    ],
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    val generation: Int,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    /** Identity that survives re-imports (stream URL or Xtream stream id): favorites and history key. */
    @ColumnInfo(name = "stable_key") val stableKey: String,
    val kind: String,
    val name: String,
    @ColumnInfo(name = "normalized_name") val normalizedName: String,
    @ColumnInfo(name = "logo_url") val logoUrl: String?,
    @ColumnInfo(name = "tvg_id") val tvgId: String?,
    @ColumnInfo(name = "tvg_name") val tvgName: String?,
    val number: Int?,
    @ColumnInfo(name = "stream_url") val streamUrl: String?,
    @ColumnInfo(name = "xtream_stream_id") val xtreamStreamId: Long?,
    @ColumnInfo(name = "container_ext") val containerExtension: String?,
    @ColumnInfo(name = "user_agent") val userAgent: String?,
    val referrer: String?,
    val position: Int,
    /** XMLTV channel matched to this channel (by tvg-id, then by name), refreshed after imports. */
    @ColumnInfo(name = "epg_channel_id") val epgChannelId: String? = null,
    /** Tolerant name key for guide matching (see ChannelMatchKey). */
    @ColumnInfo(name = "match_key") val matchKey: String? = null,
    /** Replay scheme (CatchupType name); null = no replay. */
    @ColumnInfo(name = "catchup_type") val catchupType: String? = null,
    /** Days of replay kept by the provider; 0 = no replay. */
    @ColumnInfo(name = "catchup_days", defaultValue = "0") val catchupDays: Int = 0,
    /** M3U `catchup-source` template (DEFAULT / APPEND schemes). */
    @ColumnInfo(name = "catchup_source") val catchupSource: String? = null,
)

@Entity(
    tableName = "favorites",
    primaryKeys = ["profile_id", "source_id", "stable_key"],
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["source_id", "stable_key"])],
)
data class FavoriteEntity(
    @ColumnInfo(name = "profile_id", defaultValue = "1") val profileId: Long = DEFAULT_PROFILE_ID,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "stable_key") val stableKey: String,
    @ColumnInfo(name = "added_at") val addedAtEpochMillis: Long,
)

@Entity(
    tableName = "recent_channels",
    primaryKeys = ["profile_id", "source_id", "stable_key"],
    foreignKeys = [ForeignKey(SourceEntity::class, ["id"], ["source_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["watched_at"]), Index(value = ["source_id", "stable_key"])],
)
data class RecentChannelEntity(
    @ColumnInfo(name = "profile_id", defaultValue = "1") val profileId: Long = DEFAULT_PROFILE_ID,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "stable_key") val stableKey: String,
    @ColumnInfo(name = "watched_at") val watchedAtEpochMillis: Long,
)

/** Projection used by lists: channel + favorite flag. */
data class ChannelRow(
    val id: Long,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long?,
    val name: String,
    @ColumnInfo(name = "logo_url") val logoUrl: String?,
    val number: Int?,
    @ColumnInfo(name = "tvg_id") val tvgId: String?,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
    @ColumnInfo(name = "catchup_days") val catchupDays: Int = 0,
)

data class CategoryRow(
    val id: Long,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    val name: String,
    @ColumnInfo(name = "channel_count") val channelCount: Int,
    /** Locked by parental controls (manually or as adult content). */
    @ColumnInfo(name = "is_locked") val isLocked: Boolean = false,
)
