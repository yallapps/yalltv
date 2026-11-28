package com.yallapps.yalltv.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.yallapps.yalltv.core.database.entity.ACTIVE_PROFILE
import com.yallapps.yalltv.core.database.entity.ProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {

    @Query("SELECT * FROM profiles ORDER BY position, id")
    fun observeProfiles(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY position, id")
    suspend fun profiles(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun profile(id: Long): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM profiles")
    suspend fun nextPosition(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(profile: ProfileEntity): Long

    @Query("UPDATE profiles SET name = :name, color_index = :colorIndex, is_kid = :isKid WHERE id = :id")
    suspend fun update(id: Long, name: String, colorIndex: Int, isKid: Boolean)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT $ACTIVE_PROFILE")
    fun observeActiveId(): Flow<Long>

    @Query("SELECT $ACTIVE_PROFILE")
    suspend fun activeId(): Long

    @Query("INSERT OR IGNORE INTO app_session (id, active_profile_id) VALUES (0, :profileId)")
    suspend fun insertSession(profileId: Long)

    @Query("UPDATE app_session SET active_profile_id = :profileId WHERE id = 0")
    suspend fun updateActive(profileId: Long)

    /** Keeps the other session settings (no SQLite upsert before API 30). */
    @Transaction
    suspend fun setActive(profileId: Long) {
        insertSession(profileId)
        updateActive(profileId)
    }

    // Personal data is removed with its profile (no foreign key: rows predate profiles).

    @Query("DELETE FROM favorites WHERE profile_id = :profileId")
    suspend fun deleteFavorites(profileId: Long)

    @Query("DELETE FROM recent_channels WHERE profile_id = :profileId")
    suspend fun deleteRecents(profileId: Long)

    @Query("DELETE FROM playback_progress WHERE profile_id = :profileId")
    suspend fun deleteProgress(profileId: Long)
}
