package com.yallapps.yalltv.core.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.YallTvDatabase
import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.core.database.entity.LiveCategoryEntity
import com.yallapps.yalltv.core.database.entity.ProfileEntity
import com.yallapps.yalltv.core.database.entity.SourceEntity
import com.yallapps.yalltv.domain.model.AspectPreference
import com.yallapps.yalltv.domain.model.CatalogueKind
import com.yallapps.yalltv.domain.model.ProfilePreferences
import com.yallapps.yalltv.domain.model.StartScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfflinePersonalizationRepositoryTest {

    private lateinit var db: YallTvDatabase
    private lateinit var repository: OfflinePersonalizationRepository

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), YallTvDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = OfflinePersonalizationRepository(db.personalizationDao(), TransactionRunner(db))
        val sourceId = db.sourceDao().insert(SourceEntity(name = "S", type = "M3U_URL", location = "https://example.invalid/a", credentialRef = null, createdAtEpochMillis = 0))
        db.sourceDao().activateGeneration(sourceId, 1, 0, null, null)
        listOf("News", "Sport", "Kids").forEachIndexed { i, name ->
            val category = db.liveDao().insertCategory(LiveCategoryEntity(sourceId = sourceId, generation = 1, remoteKey = name, name = name, position = i))
            db.liveDao().insertChannels(
                listOf(
                    ChannelEntity(
                        sourceId = sourceId, generation = 1, categoryId = category, stableKey = name, kind = "LIVE", name = "$name 1",
                        normalizedName = name.lowercase(), logoUrl = null, tvgId = null, tvgName = null, number = null,
                        streamUrl = "https://example.invalid/$name", xtreamStreamId = null, containerExtension = null, userAgent = null,
                        referrer = null, position = i,
                    ),
                ),
            )
        }
        db.profileDao().insert(ProfileEntity(id = 1, name = "", colorIndex = 0, isKid = false, position = 0, createdAt = 0))
        db.profileDao().insert(ProfileEntity(id = 2, name = "Other", colorIndex = 1, isKid = false, position = 1, createdAt = 0))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun liveCategories() = db.liveDao().observeCategories().first().map { it.name }

    @Test
    fun categoryLayoutIsPerProfile() = runTest {
        val sport = db.liveDao().observeCategories().first().first { it.name == "Sport" }.id
        val kids = db.liveDao().observeCategories().first().first { it.name == "Kids" }.id

        repository.moveCategory(CatalogueKind.LIVE, kids, -2)
        repository.setCategoryHidden(sport, true)
        assertEquals(listOf("Kids", "News"), liveCategories())
        assertEquals(listOf("Kids" to false, "News" to false, "Sport" to true), repository.observeCategories(CatalogueKind.LIVE).first().map { it.name to it.hidden })
        assertEquals(3, db.liveDao().channelIds(null).size) // hidden category content stays in "All"

        db.profileDao().setActive(2)
        assertEquals(listOf("News", "Sport", "Kids"), liveCategories())

        db.profileDao().setActive(1)
        repository.resetCategories(CatalogueKind.LIVE)
        assertEquals(listOf("News", "Sport", "Kids"), liveCategories())
    }

    @Test
    fun preferencesArePerProfileAndValidated() = runTest {
        assertEquals(ProfilePreferences(), repository.observePreferences().first())
        repository.updatePreferences { it.copy(audioLanguage = "fr", subtitleLanguage = "xx", subtitlesEnabled = true, aspect = AspectPreference.ZOOM, startScreen = StartScreen.GUIDE) }
        assertEquals(
            ProfilePreferences(audioLanguage = "fr", subtitleLanguage = null, subtitlesEnabled = true, aspect = AspectPreference.ZOOM, startScreen = StartScreen.GUIDE),
            repository.observePreferences().first(),
        )
        db.profileDao().setActive(2)
        assertEquals(ProfilePreferences(), repository.observePreferences().first())
    }
}
