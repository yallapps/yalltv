package com.yallapps.yalltv.core.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.YallTvDatabase
import com.yallapps.yalltv.core.database.entity.SourceEntity
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.model.ProfileEditResult
import com.yallapps.yalltv.domain.model.ProfileError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfflineProfileRepositoryTest {

    private lateinit var db: YallTvDatabase
    private lateinit var repository: OfflineProfileRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), YallTvDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = OfflineProfileRepository(db.profileDao(), db.personalizationDao(), TransactionRunner(db), Clock { 1_000 })
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun defaultProfileExistsAndNamesAreValidated() = runTest {
        assertEquals(listOf(Profile(1, "", 0, isKid = false)), repository.observeProfiles().first())
        assertEquals(1L, repository.observeActive().first().id)

        assertEquals(ProfileEditResult.Invalid(ProfileError.NAME_REQUIRED), repository.create("   ", isKid = false, colorIndex = 1))
        assertEquals(ProfileEditResult.Invalid(ProfileError.NAME_TOO_LONG), repository.create("x".repeat(21), isKid = false, colorIndex = 1))
        val kid = (repository.create("  Léa   B ", isKid = true, colorIndex = 8) as ProfileEditResult.Saved).profileId
        assertEquals(Profile(kid, "Léa B", 2, isKid = true), repository.observeProfiles().first().last())

        repeat(Profile.MAX_PROFILES - 2) { repository.create("P$it", isKid = false, colorIndex = 0) }
        assertEquals(ProfileEditResult.Invalid(ProfileError.TOO_MANY_PROFILES), repository.create("One more", false, 0))
    }

    @Test
    fun deletingTheActiveProfileSwitchesAndRemovesItsData() = runTest {
        val sourceId = db.sourceDao().insert(SourceEntity(name = "S", type = "M3U_URL", location = "https://example.invalid/a", credentialRef = null, createdAtEpochMillis = 0))
        val second = (repository.create("Second", isKid = false, colorIndex = 1) as ProfileEditResult.Saved).profileId
        repository.switchTo(second)
        assertEquals(second, repository.observeActive().first().id)
        db.vodDao().upsertProgress(sourceId, "MOVIE", "m", 60_000, 600_000, false, 1)

        assertNull(repository.delete(second))
        assertEquals(1L, repository.observeActive().first().id)
        assertEquals(ProfileError.LAST_PROFILE, repository.delete(1))
        repository.switchTo(second) // ignored: the profile no longer exists
        assertEquals(1L, repository.observeActive().first().id)
        db.profileDao().setActive(second)
        assertTrue(db.vodDao().progress(sourceId, "MOVIE", "m") == null)
    }
}
