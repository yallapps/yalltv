package com.yallapps.yalltv.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A user-provided source. Never contains secrets: see `credential_ref`. */
@Entity(
    tableName = "sources",
    indices = [Index(value = ["created_at"])],
)
data class SourceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    /** Stable string of `SourceType` (stored by name so enum reordering never corrupts data). */
    val type: String,
    val location: String,
    @ColumnInfo(name = "credential_ref")
    val credentialRef: String?,
    @ColumnInfo(name = "created_at")
    val createdAtEpochMillis: Long,
    /** Content generation currently shown; imports write generation + 1 then switch atomically. */
    @ColumnInfo(name = "active_generation", defaultValue = "0")
    val activeGeneration: Int = 0,
    @ColumnInfo(name = "last_sync_at")
    val lastSyncAtEpochMillis: Long? = null,
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: String? = null,
    @ColumnInfo(name = "epg_url")
    val epgUrl: String? = null,
    @ColumnInfo(name = "account_expires_at")
    val accountExpiresAtEpochMillis: Long? = null,
    /** User-provided XMLTV URL or content URI overriding the automatic one (playlist header / Xtream). */
    @ColumnInfo(name = "epg_url_override")
    val epgUrlOverride: String? = null,
    @ColumnInfo(name = "epg_generation", defaultValue = "0")
    val epgGeneration: Int = 0,
    @ColumnInfo(name = "epg_synced_at")
    val epgSyncedAtEpochMillis: Long? = null,
    @ColumnInfo(name = "epg_error")
    val epgError: String? = null,
    /** Last successful import report: "live|vod|categories|duplicates|invalid|warnings|durationMs". */
    @ColumnInfo(name = "last_report")
    val lastReport: String? = null,
)
