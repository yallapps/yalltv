package com.yallapps.yalltv.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.yallapps.yalltv.core.database.entity.SourceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceDao {

    @Query("SELECT * FROM sources ORDER BY created_at ASC")
    fun observeAll(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources")
    suspend fun allOnce(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE id = :id")
    suspend fun get(id: Long): SourceEntity?

    @Query("SELECT COUNT(*) FROM sources")
    suspend fun count(): Int

    @Insert
    suspend fun insert(source: SourceEntity): Long

    @Query(
        """UPDATE sources SET active_generation = :generation, last_sync_at = :syncedAt, last_sync_error = NULL,
           epg_url = :epgUrl, account_expires_at = :accountExpiresAt WHERE id = :id""",
    )
    suspend fun activateGeneration(id: Long, generation: Int, syncedAt: Long, epgUrl: String?, accountExpiresAt: Long?)

    @Query("UPDATE sources SET last_sync_error = :error WHERE id = :id")
    suspend fun setSyncError(id: Long, error: String?)

    @Query("UPDATE sources SET last_report = :report WHERE id = :id")
    suspend fun setReport(id: Long, report: String?)

    @Query("DELETE FROM sources WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sources")
    suspend fun deleteAll()
}
