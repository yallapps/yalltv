package com.yallapps.yalltv.core.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.yallapps.yalltv.core.database.entity.CategoryRow
import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.core.database.entity.ChannelRow
import com.yallapps.yalltv.core.database.entity.LiveCategoryEntity
import com.yallapps.yalltv.core.database.entity.ACTIVE_PROFILE
import com.yallapps.yalltv.core.database.entity.C_VISIBLE
import com.yallapps.yalltv.core.database.entity.LC_NOT_HIDDEN
import com.yallapps.yalltv.core.database.entity.LC_ORDER
import com.yallapps.yalltv.core.database.entity.LC_PREF_JOIN
import com.yallapps.yalltv.core.database.entity.LC_RESTRICTED
import com.yallapps.yalltv.core.database.entity.LC_VISIBLE
import kotlinx.coroutines.flow.Flow

/** Every read only sees the active generation of each source. */
@Dao
interface LiveDao {

    // ---- Import -------------------------------------------------------------------------------

    @Insert
    suspend fun insertCategory(category: LiveCategoryEntity): Long

    /** Returns -1 for rows ignored because the stable key already exists (duplicates). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChannels(channels: List<ChannelEntity>): List<Long>

    @Query("DELETE FROM channels WHERE source_id = :sourceId AND generation != :keep")
    suspend fun deleteChannelsExcept(sourceId: Long, keep: Int)

    @Query("DELETE FROM live_categories WHERE source_id = :sourceId AND generation != :keep")
    suspend fun deleteCategoriesExcept(sourceId: Long, keep: Int)

    @Query("DELETE FROM channels WHERE source_id = :sourceId AND generation = :generation")
    suspend fun deleteChannelsOf(sourceId: Long, generation: Int)

    @Query("DELETE FROM live_categories WHERE source_id = :sourceId AND generation = :generation")
    suspend fun deleteCategoriesOf(sourceId: Long, generation: Int)

    // ---- Browsing -----------------------------------------------------------------------------

    @Query(
        """SELECT lc.id, lc.source_id, lc.name, COUNT(c.id) AS channel_count, $LC_RESTRICTED AS is_locked
           FROM live_categories lc
           JOIN sources s ON s.id = lc.source_id AND lc.generation = s.active_generation
           $LC_PREF_JOIN
           JOIN channels c ON c.category_id = lc.id AND c.kind = 'LIVE'
           WHERE lc.content_type = 'LIVE' AND $LC_VISIBLE AND $LC_NOT_HIDDEN
           GROUP BY lc.id
           ORDER BY $LC_ORDER""",
    )
    fun observeCategories(): Flow<List<CategoryRow>>

    @Query(
        """SELECT $ROW_COLUMNS FROM channels c
           JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           WHERE c.kind = 'LIVE' AND $C_VISIBLE AND (:categoryId IS NULL OR c.category_id = :categoryId)
           ORDER BY c.source_id, c.position""",
    )
    fun pagingChannels(categoryId: Long?): PagingSource<Int, ChannelRow>

    @Query(
        """SELECT $ROW_COLUMNS FROM channels c
           JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           JOIN favorites f ON f.profile_id = $ACTIVE_PROFILE AND f.source_id = c.source_id AND f.stable_key = c.stable_key
           WHERE c.kind = 'LIVE' AND $C_VISIBLE
           ORDER BY f.added_at DESC""",
    )
    fun pagingFavorites(): PagingSource<Int, ChannelRow>

    @Query(
        """SELECT $ROW_COLUMNS FROM channels c
           JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           JOIN recent_channels r ON r.profile_id = $ACTIVE_PROFILE AND r.source_id = c.source_id AND r.stable_key = c.stable_key
           WHERE c.kind = 'LIVE' AND $C_VISIBLE
           ORDER BY r.watched_at DESC LIMIT :limit""",
    )
    fun observeRecent(limit: Int): Flow<List<ChannelRow>>

    @Query(
        """SELECT $ROW_COLUMNS FROM channels c
           JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           JOIN recent_channels r ON r.profile_id = $ACTIVE_PROFILE AND r.source_id = c.source_id AND r.stable_key = c.stable_key
           WHERE c.kind = 'LIVE' AND $C_VISIBLE
           ORDER BY r.watched_at DESC LIMIT :limit""",
    )
    fun pagingRecent(limit: Int): PagingSource<Int, ChannelRow>

    @Query(
        """SELECT c.id FROM channels c
           JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           WHERE c.kind = 'LIVE' AND $C_VISIBLE AND (:categoryId IS NULL OR c.category_id = :categoryId)
           ORDER BY c.source_id, c.position""",
    )
    suspend fun channelIds(categoryId: Long?): List<Long>

    @Query(
        """SELECT c.id FROM channels c
           JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           JOIN favorites f ON f.profile_id = $ACTIVE_PROFILE AND f.source_id = c.source_id AND f.stable_key = c.stable_key
           WHERE c.kind = 'LIVE' AND $C_VISIBLE ORDER BY f.added_at DESC""",
    )
    suspend fun favoriteIds(): List<Long>

    @Query(
        """SELECT c.id FROM channels c
           JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           JOIN recent_channels r ON r.profile_id = $ACTIVE_PROFILE AND r.source_id = c.source_id AND r.stable_key = c.stable_key
           WHERE c.kind = 'LIVE' AND $C_VISIBLE ORDER BY r.watched_at DESC LIMIT :limit""",
    )
    suspend fun recentIds(limit: Int): List<Long>

    @Query("SELECT $ROW_COLUMNS FROM channels c WHERE c.id = :id")
    fun observeChannel(id: Long): Flow<ChannelRow?>

    @Query("SELECT $ROW_COLUMNS FROM channels c WHERE c.id = :id")
    suspend fun channelRow(id: Long): ChannelRow?

    @Query("SELECT * FROM channels WHERE id = :id")
    suspend fun channelEntity(id: Long): ChannelEntity?

    /** [pattern] must already be normalized and LIKE-escaped with '\'. */
    @Query(
        """SELECT $ROW_COLUMNS FROM channels c
           JOIN sources s ON s.id = c.source_id AND c.generation = s.active_generation
           WHERE c.kind = 'LIVE' AND $C_VISIBLE AND c.normalized_name LIKE :pattern ESCAPE '\'
           ORDER BY (c.normalized_name LIKE :prefixPattern ESCAPE '\') DESC, c.name
           LIMIT :limit""",
    )
    fun searchChannels(pattern: String, prefixPattern: String, limit: Int): Flow<List<ChannelRow>>

    // ---- Personalisation ----------------------------------------------------------------------

    // Favorites and history belong to the active profile.

    @Query("INSERT OR IGNORE INTO favorites (profile_id, source_id, stable_key, added_at) VALUES ($ACTIVE_PROFILE, :sourceId, :stableKey, :addedAt)")
    suspend fun addFavorite(sourceId: Long, stableKey: String, addedAt: Long)

    @Query("DELETE FROM favorites WHERE profile_id = $ACTIVE_PROFILE AND source_id = :sourceId AND stable_key = :stableKey")
    suspend fun removeFavorite(sourceId: Long, stableKey: String)

    @Query("INSERT OR REPLACE INTO recent_channels (profile_id, source_id, stable_key, watched_at) VALUES ($ACTIVE_PROFILE, :sourceId, :stableKey, :watchedAt)")
    suspend fun upsertRecent(sourceId: Long, stableKey: String, watchedAt: Long)

    @Query(
        """DELETE FROM recent_channels WHERE profile_id = $ACTIVE_PROFILE AND rowid NOT IN
           (SELECT rowid FROM recent_channels WHERE profile_id = $ACTIVE_PROFILE ORDER BY watched_at DESC LIMIT :keep)""",
    )
    suspend fun trimRecent(keep: Int)

}

private const val ROW_COLUMNS = """c.id, c.source_id, c.category_id, c.name, c.logo_url, c.number, c.tvg_id, c.catchup_days,
            EXISTS(SELECT 1 FROM favorites fav WHERE fav.profile_id = $ACTIVE_PROFILE AND fav.source_id = c.source_id AND fav.stable_key = c.stable_key)
            AS is_favorite"""
