package com.yallapps.yalltv.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.yallapps.yalltv.core.database.entity.ACTIVE_IS_KID
import com.yallapps.yalltv.core.database.entity.RC_RESTRICTED
import kotlinx.coroutines.flow.Flow

/** Every category of the active generations, for the parental controls screen (never filtered). */
data class ParentalCategoryRow(
    val id: Long,
    @ColumnInfo(name = "source_name") val sourceName: String,
    @ColumnInfo(name = "content_type") val contentType: String,
    val name: String,
    @ColumnInfo(name = "is_adult") val isAdult: Boolean,
    @ColumnInfo(name = "is_locked") val isLocked: Boolean,
)

@Dao
interface ParentalDao {

    @Query(
        """SELECT lc.id, s.name AS source_name, lc.content_type, lc.name, lc.is_adult,
                  EXISTS (SELECT 1 FROM locked_categories lk WHERE lk.source_id = lc.source_id
                          AND lk.content_type = lc.content_type AND lk.remote_key = lc.remote_key) AS is_locked
           FROM live_categories lc
           JOIN sources s ON s.id = lc.source_id AND lc.generation = s.active_generation
           ORDER BY lc.content_type, lc.source_id, lc.position""",
    )
    fun observeCategories(): Flow<List<ParentalCategoryRow>>

    @Query(
        """INSERT OR IGNORE INTO locked_categories (source_id, content_type, remote_key)
           SELECT source_id, content_type, remote_key FROM live_categories WHERE id = :categoryId""",
    )
    suspend fun lock(categoryId: Long)

    @Query(
        """DELETE FROM locked_categories WHERE EXISTS (SELECT 1 FROM live_categories lc WHERE lc.id = :categoryId
           AND lc.source_id = locked_categories.source_id AND lc.content_type = locked_categories.content_type
           AND lc.remote_key = locked_categories.remote_key)""",
    )
    suspend fun unlock(categoryId: Long)

    @Query("SELECT EXISTS (SELECT 1 FROM live_categories rc WHERE rc.id = :categoryId AND $RC_RESTRICTED)")
    suspend fun isRestricted(categoryId: Long): Boolean

    @Query("SELECT $ACTIVE_IS_KID")
    suspend fun isKidActive(): Boolean

    @Query("SELECT COALESCE((SELECT hide_adult FROM app_session WHERE id = 0), 0)")
    fun observeHideAdult(): Flow<Boolean>

    @Query("INSERT OR IGNORE INTO app_session (id, active_profile_id, hide_adult) VALUES (0, 1, 0)")
    suspend fun ensureSession()

    @Query("UPDATE app_session SET hide_adult = :hide WHERE id = 0")
    suspend fun updateHideAdult(hide: Boolean)

    @Transaction
    suspend fun setHideAdult(hide: Boolean) {
        ensureSession()
        updateHideAdult(hide)
    }
}
