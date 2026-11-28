package com.yallapps.yalltv.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.core.database.entity.ProfileEntity
import com.yallapps.yalltv.core.database.entity.SourceEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Favorites, history and resume points follow the active profile. Synthetic data only. */
@RunWith(RobolectricTestRunner::class)
class ProfileDaoTest {

    private lateinit var db: YallTvDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), YallTvDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun personalDataIsIsolatedPerProfile() = runTest {
        val sourceId = db.sourceDao().insert(SourceEntity(name = "S", type = "M3U_URL", location = "https://example.invalid/a", credentialRef = null, createdAtEpochMillis = 0))
        db.sourceDao().activateGeneration(sourceId, 1, 0, null, null)
        db.liveDao().insertChannels(
            listOf("a", "b").mapIndexed { i, key ->
                ChannelEntity(
                    sourceId = sourceId, generation = 1, categoryId = null, stableKey = key, kind = "LIVE", name = key, normalizedName = key,
                    logoUrl = null, tvgId = null, tvgName = null, number = null, streamUrl = "https://example.invalid/$key", xtreamStreamId = null,
                    containerExtension = null, userAgent = null, referrer = null, position = i,
                )
            },
        )
        val profiles = db.profileDao()
        assertEquals(1L, profiles.activeId()) // default profile without any session row

        db.liveDao().addFavorite(sourceId, "a", 1)
        db.vodDao().upsertProgress(sourceId, "MOVIE", "m", 60_000, 600_000, false, 1)

        profiles.insert(ProfileEntity(id = 1, name = "", colorIndex = 0, isKid = false, position = 0, createdAt = 0)) // as the repository does
        val kid = profiles.insert(ProfileEntity(name = "Kid", colorIndex = 2, isKid = true, position = 1, createdAt = 0))
        profiles.setActive(kid)
        assertEquals(kid, profiles.observeActiveId().first())
        assertEquals(emptyList<Long>(), db.liveDao().favoriteIds())
        assertEquals(null, db.vodDao().progress(sourceId, "MOVIE", "m"))

        db.liveDao().addFavorite(sourceId, "b", 2)
        db.liveDao().upsertRecent(sourceId, "b", 3)
        assertEquals(listOf("b"), db.liveDao().observeRecent(10).first().map { it.name })

        profiles.setActive(1)
        assertEquals(emptyList<String>(), db.liveDao().observeRecent(10).first().map { it.name }) // kid history stays with the kid
        assertEquals(1, db.liveDao().favoriteIds().size)
        assertEquals(60_000L, db.vodDao().progress(sourceId, "MOVIE", "m")?.positionMillis)

        profiles.deleteFavorites(kid)
        profiles.deleteRecents(kid)
        profiles.delete(kid)
        profiles.setActive(kid) // a deleted profile has no data left
        assertEquals(emptyList<Long>(), db.liveDao().favoriteIds())
    }
}
