package com.yallapps.yalltv.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Every schema version must migrate forward without losing user data. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), YallTvDatabase::class.java)

    @Test
    fun migrate1To2KeepsSourcesAndAddsDefaults() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO sources (id, name, type, location, credential_ref, created_at) " +
                    "VALUES (7, 'Synthetic', 'M3U_URL', 'https://example.invalid/a.m3u', NULL, 1000)",
            )
        }

        helper.runMigrationsAndValidate(DB, 2, true).use { db ->
            db.query("SELECT name, active_generation, last_sync_at FROM sources WHERE id = 7").use { cursor ->
                cursor.moveToFirst()
                assertEquals("Synthetic", cursor.getString(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals(true, cursor.isNull(2))
            }
            db.query("SELECT COUNT(*) FROM channels").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun migrate2To3AddsVodEpgAndKeepsData() {
        helper.createDatabase(DB, 2).use { db ->
            db.execSQL(
                "INSERT INTO sources (id, name, type, location, credential_ref, created_at, active_generation) " +
                    "VALUES (3, 'Synthetic', 'M3U_URL', 'https://example.invalid/a.m3u', NULL, 1000, 1)",
            )
            db.execSQL("INSERT INTO live_categories (id, source_id, generation, remote_key, name, position) VALUES (1, 3, 1, 'News', 'News', 0)")
            db.execSQL(
                "INSERT INTO channels (id, source_id, generation, category_id, stable_key, kind, name, normalized_name, logo_url, tvg_id, tvg_name, " +
                    "number, stream_url, xtream_stream_id, container_ext, user_agent, referrer, position) " +
                    "VALUES (1, 3, 1, 1, 'k', 'LIVE', 'Ch', 'ch', NULL, NULL, NULL, NULL, 'https://example.invalid/1', NULL, NULL, NULL, NULL, 0)",
            )
            db.execSQL("INSERT INTO favorites (source_id, stable_key, added_at) VALUES (3, 'k', 5)")
        }

        helper.runMigrationsAndValidate(DB, 3, true).use { db ->
            db.query("SELECT content_type FROM live_categories WHERE id = 1").use { it.moveToFirst(); assertEquals("LIVE", it.getString(0)) }
            db.query("SELECT epg_generation, epg_url_override FROM sources WHERE id = 3").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
                assertEquals(true, it.isNull(1))
            }
            db.query("SELECT COUNT(*) FROM favorites").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
            db.query("SELECT COUNT(*) FROM movies").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        }
    }

    @Test
    fun migrate3To4MovesPersonalDataToTheDefaultProfile() {
        helper.createDatabase(DB, 3).use { db ->
            db.execSQL(
                "INSERT INTO sources (id, name, type, location, credential_ref, created_at, active_generation) " +
                    "VALUES (3, 'Synthetic', 'M3U_URL', 'https://example.invalid/a.m3u', NULL, 1000, 1)",
            )
            db.execSQL("INSERT INTO favorites (source_id, stable_key, added_at) VALUES (3, 'k', 5)")
            db.execSQL("INSERT INTO recent_channels (source_id, stable_key, watched_at) VALUES (3, 'k', 6)")
            db.execSQL(
                "INSERT INTO playback_progress (source_id, content_type, stable_key, position_ms, duration_ms, completed, updated_at) " +
                    "VALUES (3, 'MOVIE', 'm', 60000, 600000, 0, 7)",
            )
        }

        helper.runMigrationsAndValidate(DB, 4, true).use { db ->
            db.query("SELECT id, name FROM profiles").use {
                it.moveToFirst()
                assertEquals(1, it.getInt(0))
                assertEquals("", it.getString(1))
            }
            db.query("SELECT active_profile_id FROM app_session WHERE id = 0").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
            for (table in listOf("favorites", "recent_channels", "playback_progress")) {
                db.query("SELECT profile_id FROM $table").use { it.moveToFirst(); assertEquals(table, 1, it.getInt(0)) }
            }
        }
    }

    @Test
    fun migrate4To5AddsParentalControlsWithEverythingAllowed() {
        helper.createDatabase(DB, 4).use { db ->
            db.execSQL(
                "INSERT INTO sources (id, name, type, location, credential_ref, created_at, active_generation) " +
                    "VALUES (3, 'Synthetic', 'M3U_URL', 'https://example.invalid/a.m3u', NULL, 1000, 1)",
            )
            db.execSQL("INSERT INTO live_categories (id, source_id, generation, remote_key, name, position, content_type) VALUES (1, 3, 1, 'x', 'XXX', 0, 'LIVE')")
            db.execSQL("INSERT INTO app_session (id, active_profile_id) VALUES (0, 1)")
        }
        helper.runMigrationsAndValidate(DB, 5, true).use { db ->
            db.query("SELECT is_adult FROM live_categories WHERE id = 1").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
            db.query("SELECT hide_adult, active_profile_id FROM app_session").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
                assertEquals(1, it.getInt(1))
            }
            db.query("SELECT COUNT(*) FROM locked_categories").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        }
    }

    @Test
    fun migrate5To6AddsPersonalizationTables() {
        helper.createDatabase(DB, 5).close()
        helper.runMigrationsAndValidate(DB, 6, true).use { db ->
            db.query("SELECT COUNT(*) FROM category_prefs").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
            db.query("SELECT COUNT(*) FROM profile_settings").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        }
    }

    @Test
    fun migrate6To7AddsMatchKeysMappingsAndReports() {
        helper.createDatabase(DB, 6).use { db ->
            db.execSQL(
                "INSERT INTO sources (id, name, type, location, credential_ref, created_at, active_generation) " +
                    "VALUES (3, 'Synthetic', 'M3U_URL', 'https://example.invalid/a.m3u', NULL, 1000, 1)",
            )
        }
        helper.runMigrationsAndValidate(DB, 7, true).use { db ->
            db.query("SELECT last_report FROM sources WHERE id = 3").use { it.moveToFirst(); assertEquals(true, it.isNull(0)) }
            db.query("SELECT COUNT(*) FROM epg_mappings").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        }
    }

    @Test
    fun migrate7To8AddsReplayColumnsWithoutReplay() {
        helper.createDatabase(DB, 7).use { db ->
            db.execSQL(
                "INSERT INTO sources (id, name, type, location, credential_ref, created_at, active_generation) " +
                    "VALUES (3, 'Synthetic', 'M3U_URL', 'https://example.invalid/a.m3u', NULL, 1000, 1)",
            )
            db.execSQL(
                "INSERT INTO channels (id, source_id, generation, category_id, stable_key, kind, name, normalized_name, logo_url, tvg_id, tvg_name, " +
                    "number, stream_url, xtream_stream_id, container_ext, user_agent, referrer, position) " +
                    "VALUES (1, 3, 1, NULL, 'k', 'LIVE', 'Ch', 'ch', NULL, NULL, NULL, NULL, 'https://example.invalid/1', NULL, NULL, NULL, NULL, 0)",
            )
        }
        helper.runMigrationsAndValidate(DB, 8, true).use { db ->
            db.query("SELECT name, catchup_type, catchup_days, catchup_source FROM channels WHERE id = 1").use {
                it.moveToFirst()
                assertEquals("Ch", it.getString(0))
                assertEquals(true, it.isNull(1))
                assertEquals(0, it.getInt(2))
                assertEquals(true, it.isNull(3))
            }
        }
    }

    private companion object {
        const val DB = "migration-test.db"
    }
}
