package com.yallapps.yalltv.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.ColumnInfo
import com.yallapps.yalltv.core.database.entity.C_VISIBLE
import com.yallapps.yalltv.core.database.entity.EpgChannelEntity
import com.yallapps.yalltv.core.database.entity.EpgMappingEntity
import com.yallapps.yalltv.core.database.entity.ProgrammeEntity
import com.yallapps.yalltv.core.database.entity.ProgrammeSearchRow
import kotlinx.coroutines.flow.Flow

/** Electronic programme guide. Like playlists, each refresh writes a new generation then switches. */
@Dao
interface EpgDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChannels(channels: List<EpgChannelEntity>)

    @Insert
    suspend fun insertProgrammes(programmes: List<ProgrammeEntity>)

    @Query("DELETE FROM programmes WHERE source_id = :sourceId AND generation != :keep")
    suspend fun deleteProgrammesExcept(sourceId: Long, keep: Int)

    @Query("DELETE FROM epg_channels WHERE source_id = :sourceId AND generation != :keep")
    suspend fun deleteChannelsExcept(sourceId: Long, keep: Int)

    @Query("DELETE FROM programmes WHERE source_id = :sourceId AND generation = :generation")
    suspend fun deleteProgrammesOf(sourceId: Long, generation: Int)

    @Query("DELETE FROM epg_channels WHERE source_id = :sourceId AND generation = :generation")
    suspend fun deleteChannelsOf(sourceId: Long, generation: Int)

    @Query("UPDATE sources SET epg_generation = :generation, epg_synced_at = :syncedAt, epg_error = NULL WHERE id = :sourceId")
    suspend fun activate(sourceId: Long, generation: Int, syncedAt: Long)

    @Query("UPDATE sources SET epg_error = :error WHERE id = :sourceId")
    suspend fun setError(sourceId: Long, error: String?)

    @Query("DELETE FROM epg_channels WHERE source_id = :sourceId AND generation = :generation AND epg_channel_id IN (:ids)")
    suspend fun deleteChannelIds(sourceId: Long, generation: Int, ids: List<String>)

    @Query("UPDATE sources SET epg_url_override = :url, epg_error = NULL WHERE id = :sourceId")
    suspend fun setOverride(sourceId: Long, url: String?)

    @Query(
        """UPDATE channels SET epg_channel_id = (
               SELECT ec.epg_channel_id FROM epg_channels ec
               WHERE ec.source_id = :sourceId AND ec.generation = :epgGeneration
                 AND lower(ec.epg_channel_id) = lower(channels.tvg_id)
               LIMIT 1)
           WHERE source_id = :sourceId AND generation = :liveGeneration AND kind = 'LIVE'""",
    )
    suspend fun matchChannelsById(sourceId: Long, epgGeneration: Int, liveGeneration: Int)

    @Query(
        """UPDATE channels SET epg_channel_id = (
               SELECT ec.epg_channel_id FROM epg_channels ec
               WHERE ec.source_id = :sourceId AND ec.generation = :epgGeneration
                 AND ec.normalized_name = channels.normalized_name
               LIMIT 1)
           WHERE source_id = :sourceId AND generation = :liveGeneration AND kind = 'LIVE' AND epg_channel_id IS NULL""",
    )
    suspend fun matchChannelsByName(sourceId: Long, epgGeneration: Int, liveGeneration: Int)

    @Query(
        """UPDATE channels SET epg_channel_id = (
               SELECT ec.epg_channel_id FROM epg_channels ec
               WHERE ec.source_id = :sourceId AND ec.generation = :epgGeneration AND ec.match_key = channels.match_key
               LIMIT 1)
           WHERE source_id = :sourceId AND generation = :liveGeneration AND kind = 'LIVE' AND epg_channel_id IS NULL AND match_key IS NOT NULL""",
    )
    suspend fun matchChannelsByKey(sourceId: Long, epgGeneration: Int, liveGeneration: Int)

    /** Manual choices win over automatic matching. */
    @Query(
        """UPDATE channels SET epg_channel_id = (
               SELECT m.epg_channel_id FROM epg_mappings m WHERE m.source_id = channels.source_id AND m.stable_key = channels.stable_key)
           WHERE source_id = :sourceId AND generation = :liveGeneration AND kind = 'LIVE'
             AND EXISTS (SELECT 1 FROM epg_mappings m WHERE m.source_id = channels.source_id AND m.stable_key = channels.stable_key)""",
    )
    suspend fun applyManualMappings(sourceId: Long, liveGeneration: Int)

    /**
     * Links live channels to XMLTV channels: exact tvg-id, then normalized display name, then the
     * tolerant match key ("FR | TF1 HD" = "TF1"); manual choices are applied last and always win.
     */
    suspend fun matchChannels(sourceId: Long, epgGeneration: Int, liveGeneration: Int) {
        matchChannelsById(sourceId, epgGeneration, liveGeneration)
        matchChannelsByName(sourceId, epgGeneration, liveGeneration)
        matchChannelsByKey(sourceId, epgGeneration, liveGeneration)
        applyManualMappings(sourceId, liveGeneration)
    }

    @Upsert
    suspend fun upsertMapping(mapping: EpgMappingEntity)

    @Query("DELETE FROM epg_mappings WHERE source_id = :sourceId AND stable_key = :stableKey")
    suspend fun deleteMapping(sourceId: Long, stableKey: String)

    @Query("SELECT epg_channel_id FROM epg_mappings WHERE source_id = :sourceId AND stable_key = :stableKey")
    fun observeMapping(sourceId: Long, stableKey: String): Flow<String?>

    /** Guide channels of a source (one row per XMLTV id), filtered by a normalized LIKE pattern. */
    @Query(
        """SELECT ec.epg_channel_id AS id, MIN(ec.normalized_name) AS name FROM epg_channels ec
           JOIN sources s ON s.id = ec.source_id AND ec.generation = s.epg_generation
           WHERE ec.source_id = :sourceId AND (ec.normalized_name LIKE :pattern ESCAPE '\' OR lower(ec.epg_channel_id) LIKE :pattern ESCAPE '\')
           GROUP BY ec.epg_channel_id ORDER BY name LIMIT :limit""",
    )
    fun observeGuideChannels(sourceId: Long, pattern: String, limit: Int): Flow<List<GuideChannelRow>>

    @Query("SELECT COUNT(*) FROM channels WHERE source_id = :sourceId AND generation = :liveGeneration AND kind = 'LIVE' AND epg_channel_id IS NOT NULL")
    suspend fun matchedChannelCount(sourceId: Long, liveGeneration: Int): Int

    /** Programmes of a channel overlapping [from, to), oldest first. */
    @Query(
        """SELECT p.* FROM channels c
           JOIN sources s ON s.id = c.source_id
           JOIN programmes p ON p.source_id = c.source_id AND p.generation = s.epg_generation AND p.epg_channel_id = c.epg_channel_id
           WHERE c.id = :channelId AND p.stop_at > :from AND p.start_at < :to
           ORDER BY p.start_at""",
    )
    fun observeSchedule(channelId: Long, from: Long, to: Long): Flow<List<ProgrammeEntity>>

    @Query(
        """SELECT c.id AS channel_id, c.name AS channel_name, p.id, p.title, p.subtitle, p.start_at, p.stop_at
           FROM programmes p
           JOIN sources s ON s.id = p.source_id AND p.generation = s.epg_generation
           JOIN channels c ON c.source_id = p.source_id AND c.generation = s.active_generation
                AND c.kind = 'LIVE' AND c.epg_channel_id = p.epg_channel_id
           WHERE p.normalized_title LIKE :pattern ESCAPE '\' AND p.stop_at > :now AND $C_VISIBLE
           ORDER BY p.start_at LIMIT :limit""",
    )
    fun searchProgrammes(pattern: String, now: Long, limit: Int): Flow<List<ProgrammeSearchRow>>
}

/** A guide channel offered for manual mapping. */
data class GuideChannelRow(@ColumnInfo(name = "id") val id: String, val name: String)
