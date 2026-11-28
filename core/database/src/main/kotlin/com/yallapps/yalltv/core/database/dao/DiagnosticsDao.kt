package com.yallapps.yalltv.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Content statistics of one source (active generations only). */
data class SourceStatsRow(
    @ColumnInfo(name = "live_channels") val liveChannels: Int,
    @ColumnInfo(name = "without_logo") val withoutLogo: Int,
    @ColumnInfo(name = "without_guide") val withoutGuide: Int,
    @ColumnInfo(name = "without_category") val withoutCategory: Int,
    @ColumnInfo(name = "live_categories") val liveCategories: Int,
    @ColumnInfo(name = "empty_categories") val emptyCategories: Int,
    val movies: Int,
    val series: Int,
    val episodes: Int,
    @ColumnInfo(name = "guide_channels") val guideChannels: Int,
    val programmes: Int,
)

/** A sample channel for the on-demand stream check. */
data class StreamSampleRow(val id: Long, val name: String)

@Dao
interface DiagnosticsDao {

    @Query(
        """SELECT
             (SELECT COUNT(*) FROM channels c WHERE c.source_id = s.id AND c.generation = s.active_generation AND c.kind = 'LIVE') AS live_channels,
             (SELECT COUNT(*) FROM channels c WHERE c.source_id = s.id AND c.generation = s.active_generation AND c.kind = 'LIVE'
                AND (c.logo_url IS NULL OR c.logo_url = '')) AS without_logo,
             (SELECT COUNT(*) FROM channels c WHERE c.source_id = s.id AND c.generation = s.active_generation AND c.kind = 'LIVE'
                AND c.epg_channel_id IS NULL) AS without_guide,
             (SELECT COUNT(*) FROM channels c WHERE c.source_id = s.id AND c.generation = s.active_generation AND c.kind = 'LIVE'
                AND c.category_id IS NULL) AS without_category,
             (SELECT COUNT(*) FROM live_categories lc WHERE lc.source_id = s.id AND lc.generation = s.active_generation
                AND lc.content_type = 'LIVE') AS live_categories,
             (SELECT COUNT(*) FROM live_categories lc WHERE lc.source_id = s.id AND lc.generation = s.active_generation
                AND NOT EXISTS (SELECT 1 FROM channels c WHERE c.category_id = lc.id)
                AND NOT EXISTS (SELECT 1 FROM movies m WHERE m.category_id = lc.id)
                AND NOT EXISTS (SELECT 1 FROM series se WHERE se.category_id = lc.id)) AS empty_categories,
             (SELECT COUNT(*) FROM movies m WHERE m.source_id = s.id AND m.generation = s.active_generation) AS movies,
             (SELECT COUNT(*) FROM series se WHERE se.source_id = s.id AND se.generation = s.active_generation) AS series,
             (SELECT COUNT(*) FROM episodes e JOIN series se ON se.id = e.series_id
                WHERE se.source_id = s.id AND se.generation = s.active_generation) AS episodes,
             (SELECT COUNT(DISTINCT ec.epg_channel_id) FROM epg_channels ec WHERE ec.source_id = s.id AND ec.generation = s.epg_generation) AS guide_channels,
             (SELECT COUNT(*) FROM programmes p WHERE p.source_id = s.id AND p.generation = s.epg_generation) AS programmes
           FROM sources s WHERE s.id = :sourceId""",
    )
    fun observeStats(sourceId: Long): Flow<SourceStatsRow?>

    /** Channels spread over the list (every n-th) so that one broken category does not dominate. */
    @Query(
        """SELECT c.id, c.name FROM channels c JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           WHERE c.source_id = :sourceId AND c.kind = 'LIVE' AND (c.position % :step) = 0
           ORDER BY c.position LIMIT :limit""",
    )
    suspend fun sampleChannels(sourceId: Long, step: Int, limit: Int): List<StreamSampleRow>

    @Query("SELECT COUNT(*) FROM channels c JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation WHERE c.source_id = :sourceId AND c.kind = 'LIVE'")
    suspend fun liveCount(sourceId: Long): Int
}
