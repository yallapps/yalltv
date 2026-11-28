package com.yallapps.yalltv.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.yallapps.yalltv.core.database.entity.ACTIVE_PROFILE
import com.yallapps.yalltv.core.database.entity.LC_ORDER
import com.yallapps.yalltv.core.database.entity.LC_PREF_JOIN
import com.yallapps.yalltv.core.database.entity.LC_VISIBLE
import com.yallapps.yalltv.core.database.entity.ProfileSettingsEntity
import kotlinx.coroutines.flow.Flow

/** A category in the layout editor, in the active profile's order. Hidden ones are included. */
data class ManagedCategoryRow(
    val id: Long,
    @ColumnInfo(name = "source_name") val sourceName: String,
    val name: String,
    val hidden: Boolean,
)

@Dao
interface PersonalizationDao {

    @Query(
        """SELECT lc.id, s.name AS source_name, lc.name, COALESCE(cp.hidden, 0) AS hidden
           FROM live_categories lc
           JOIN sources s ON s.id = lc.source_id AND lc.generation = s.active_generation
           $LC_PREF_JOIN
           WHERE lc.content_type = :contentType AND $LC_VISIBLE
           ORDER BY $LC_ORDER""",
    )
    fun observeCategories(contentType: String): Flow<List<ManagedCategoryRow>>

    @Query(
        """SELECT lc.id FROM live_categories lc
           JOIN sources s ON s.id = lc.source_id AND lc.generation = s.active_generation
           $LC_PREF_JOIN
           WHERE lc.content_type = :contentType AND $LC_VISIBLE
           ORDER BY $LC_ORDER""",
    )
    suspend fun orderedCategoryIds(contentType: String): List<Long>

    /** Creates the pref row of a category for the active profile, keeping existing values. */
    @Query(
        """INSERT OR IGNORE INTO category_prefs (profile_id, source_id, content_type, remote_key, hidden, position)
           SELECT $ACTIVE_PROFILE, source_id, content_type, remote_key, 0, NULL FROM live_categories WHERE id = :categoryId""",
    )
    suspend fun ensurePref(categoryId: Long)

    @Query(
        """UPDATE category_prefs SET hidden = :hidden WHERE profile_id = $ACTIVE_PROFILE AND EXISTS (SELECT 1 FROM live_categories lc
           WHERE lc.id = :categoryId AND lc.source_id = category_prefs.source_id AND lc.content_type = category_prefs.content_type
           AND lc.remote_key = category_prefs.remote_key)""",
    )
    suspend fun updateHidden(categoryId: Long, hidden: Boolean)

    @Query(
        """UPDATE category_prefs SET position = :position WHERE profile_id = $ACTIVE_PROFILE AND EXISTS (SELECT 1 FROM live_categories lc
           WHERE lc.id = :categoryId AND lc.source_id = category_prefs.source_id AND lc.content_type = category_prefs.content_type
           AND lc.remote_key = category_prefs.remote_key)""",
    )
    suspend fun updatePosition(categoryId: Long, position: Int)

    @Transaction
    suspend fun setHidden(categoryId: Long, hidden: Boolean) {
        ensurePref(categoryId)
        updateHidden(categoryId, hidden)
    }

    /** Stores [orderedIds] as the active profile's explicit order. */
    @Transaction
    suspend fun saveOrder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id ->
            ensurePref(id)
            updatePosition(id, index)
        }
    }

    @Query("DELETE FROM category_prefs WHERE profile_id = $ACTIVE_PROFILE AND content_type = :contentType")
    suspend fun resetCategories(contentType: String)

    @Query("SELECT * FROM profile_settings WHERE profile_id = $ACTIVE_PROFILE")
    fun observeSettings(): Flow<ProfileSettingsEntity?>

    @Query("SELECT $ACTIVE_PROFILE")
    suspend fun activeProfileId(): Long

    @Upsert
    suspend fun upsertSettings(settings: ProfileSettingsEntity)

    @Query("DELETE FROM category_prefs WHERE profile_id = :profileId")
    suspend fun deleteCategoryPrefs(profileId: Long)

    @Query("DELETE FROM profile_settings WHERE profile_id = :profileId")
    suspend fun deleteSettings(profileId: Long)
}
