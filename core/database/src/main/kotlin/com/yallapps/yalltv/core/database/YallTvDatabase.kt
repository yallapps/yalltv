package com.yallapps.yalltv.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yallapps.yalltv.core.database.dao.DiagnosticsDao
import com.yallapps.yalltv.core.database.dao.EpgDao
import com.yallapps.yalltv.core.database.dao.LiveDao
import com.yallapps.yalltv.core.database.dao.ParentalDao
import com.yallapps.yalltv.core.database.dao.PersonalizationDao
import com.yallapps.yalltv.core.database.dao.ProfileDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.dao.VodDao
import com.yallapps.yalltv.core.database.entity.AppSessionEntity
import com.yallapps.yalltv.core.database.entity.CategoryPrefEntity
import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.core.database.entity.EpgChannelEntity
import com.yallapps.yalltv.core.database.entity.EpgMappingEntity
import com.yallapps.yalltv.core.database.entity.EpisodeEntity
import com.yallapps.yalltv.core.database.entity.FavoriteEntity
import com.yallapps.yalltv.core.database.entity.LiveCategoryEntity
import com.yallapps.yalltv.core.database.entity.LockedCategoryEntity
import com.yallapps.yalltv.core.database.entity.MovieEntity
import com.yallapps.yalltv.core.database.entity.PlaybackProgressEntity
import com.yallapps.yalltv.core.database.entity.ProfileEntity
import com.yallapps.yalltv.core.database.entity.ProfileSettingsEntity
import com.yallapps.yalltv.core.database.entity.ProgrammeEntity
import com.yallapps.yalltv.core.database.entity.RecentChannelEntity
import com.yallapps.yalltv.core.database.entity.SeriesEntity
import com.yallapps.yalltv.core.database.entity.SourceEntity

/**
 * Local database. Schemas are exported to `core/database/schemas` and committed:
 * every version bump must ship a tested migration; destructive migration is not allowed.
 */
@Database(
    entities = [
        SourceEntity::class,
        LiveCategoryEntity::class,
        ChannelEntity::class,
        FavoriteEntity::class,
        RecentChannelEntity::class,
        MovieEntity::class,
        SeriesEntity::class,
        EpisodeEntity::class,
        PlaybackProgressEntity::class,
        EpgChannelEntity::class,
        ProgrammeEntity::class,
        ProfileEntity::class,
        AppSessionEntity::class,
        LockedCategoryEntity::class,
        CategoryPrefEntity::class,
        ProfileSettingsEntity::class,
        EpgMappingEntity::class,
    ],
    version = 8,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = YallTvDatabase.ProfilesMigration::class),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
    ],
)
abstract class YallTvDatabase : RoomDatabase() {
    abstract fun sourceDao(): SourceDao
    abstract fun liveDao(): LiveDao
    abstract fun vodDao(): VodDao
    abstract fun epgDao(): EpgDao
    abstract fun profileDao(): ProfileDao
    abstract fun parentalDao(): ParentalDao
    abstract fun personalizationDao(): PersonalizationDao
    abstract fun diagnosticsDao(): DiagnosticsDao

    /** v4: existing favorites, history and resume points move to the default profile (id 1). */
    class ProfilesMigration : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL("INSERT OR IGNORE INTO profiles (id, name, color_index, is_kid, position, created_at) VALUES (1, '', 0, 0, 0, 0)")
            db.execSQL("INSERT OR IGNORE INTO app_session (id, active_profile_id) VALUES (0, 1)")
        }
    }

    companion object {
        const val NAME = "yalltv.db"
    }
}
