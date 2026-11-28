package com.yallapps.yalltv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A viewer profile on this device. Profile [DEFAULT_PROFILE_ID] always exists (created on demand) and
 * owns every favorite, recent channel and resume point written before profiles existed.
 */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Blank for the default profile until the user renames it (the UI shows a localized name). */
    val name: String,
    @ColumnInfo(name = "color_index") val colorIndex: Int,
    @ColumnInfo(name = "is_kid") val isKid: Boolean,
    val position: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/**
 * Single-row table holding the active profile. Queries read it through [ACTIVE_PROFILE] so that
 * switching profile re-emits every observed list (favorites, history, resume points) by itself.
 */
@Entity(tableName = "app_session")
data class AppSessionEntity(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = "active_profile_id") val activeProfileId: Long,
    /** Parental option: adult categories are restricted. */
    @ColumnInfo(name = "hide_adult", defaultValue = "0") val hideAdult: Boolean = false,
)

const val DEFAULT_PROFILE_ID = 1L

/** SQL expression of the active profile id (default profile when no session row exists yet). */
const val ACTIVE_PROFILE = "COALESCE((SELECT active_profile_id FROM app_session WHERE id = 0), 1)"

/** A category locked by parental controls, keyed so that the lock survives re-imports. */
@Entity(tableName = "locked_categories", primaryKeys = ["source_id", "content_type", "remote_key"])
data class LockedCategoryEntity(
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "remote_key") val remoteKey: String,
)

/** Active profile is a kids profile. */
const val ACTIVE_IS_KID = "COALESCE((SELECT is_kid FROM profiles WHERE id = $ACTIVE_PROFILE), 0) = 1"

private const val HIDE_ADULT = "COALESCE((SELECT hide_adult FROM app_session WHERE id = 0), 0) = 1"

/** Category alias `lc` is restricted (locked, or adult while adult content is hidden). */
const val LC_RESTRICTED = "(EXISTS (SELECT 1 FROM locked_categories lk WHERE lk.source_id = lc.source_id AND lk.content_type = lc.content_type " +
    "AND lk.remote_key = lc.remote_key) OR (lc.is_adult = 1 AND $HIDE_ADULT))"

/** Category alias `rc` is restricted. */
const val RC_RESTRICTED = "(EXISTS (SELECT 1 FROM locked_categories lk WHERE lk.source_id = rc.source_id AND lk.content_type = rc.content_type " +
    "AND lk.remote_key = rc.remote_key) OR (rc.is_adult = 1 AND $HIDE_ADULT))"

/** Kids profiles do not see restricted categories at all. */
const val LC_VISIBLE = "(NOT ($ACTIVE_IS_KID) OR NOT $LC_RESTRICTED)"

/**
 * Use as `$VISIBLE_IN_CATEGORY_START<alias>.category_id$VISIBLE_IN_CATEGORY_END`: an item is hidden
 * from kids profiles when its category is restricted.
 */
const val VISIBLE_IN_CATEGORY_START = "(NOT ($ACTIVE_IS_KID) OR NOT EXISTS (SELECT 1 FROM live_categories rc WHERE rc.id = "
const val VISIBLE_IN_CATEGORY_END = " AND $RC_RESTRICTED))"

/** Visibility of channels (`c`), movies (`m`) and series (`se`) for the active profile. */
const val C_VISIBLE = "${VISIBLE_IN_CATEGORY_START}c.category_id$VISIBLE_IN_CATEGORY_END"
const val M_VISIBLE = "${VISIBLE_IN_CATEGORY_START}m.category_id$VISIBLE_IN_CATEGORY_END"
const val SE_VISIBLE = "${VISIBLE_IN_CATEGORY_START}se.category_id$VISIBLE_IN_CATEGORY_END"

/** Per-profile category layout: hidden from the category list and/or custom position. */
@Entity(tableName = "category_prefs", primaryKeys = ["profile_id", "source_id", "content_type", "remote_key"])
data class CategoryPrefEntity(
    @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "source_id") val sourceId: Long,
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "remote_key") val remoteKey: String,
    val hidden: Boolean,
    /** Null keeps the provider's order. */
    val position: Int?,
)

/** Per-profile player and start-screen preferences. */
@Entity(tableName = "profile_settings")
data class ProfileSettingsEntity(
    @PrimaryKey @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "audio_language") val audioLanguage: String?,
    @ColumnInfo(name = "subtitle_language") val subtitleLanguage: String?,
    @ColumnInfo(name = "subtitles_enabled") val subtitlesEnabled: Boolean,
    val aspect: String?,
    @ColumnInfo(name = "start_screen") val startScreen: String?,
)

/** `lc` category prefs of the active profile (hidden flag / custom position). */
const val LC_PREF_JOIN = "LEFT JOIN category_prefs cp ON cp.profile_id = $ACTIVE_PROFILE AND cp.source_id = lc.source_id " +
    "AND cp.content_type = lc.content_type AND cp.remote_key = lc.remote_key"
const val LC_NOT_HIDDEN = "COALESCE(cp.hidden, 0) = 0"
const val LC_ORDER = "COALESCE(cp.position, 1000000000 + lc.source_id * 1000000 + lc.position)"
