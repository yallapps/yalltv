package com.yallapps.yalltv.core.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.database.YallTvDatabase
import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.core.database.entity.LiveCategoryEntity
import com.yallapps.yalltv.core.database.entity.ProfileEntity
import com.yallapps.yalltv.core.database.entity.SourceEntity
import com.yallapps.yalltv.core.security.SecretCipher
import com.yallapps.yalltv.core.security.SecureStore
import com.yallapps.yalltv.core.testing.FakeCredentialRepository
import com.yallapps.yalltv.core.testing.InMemoryPreferencesDataStore
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.domain.model.PinCheck
import com.yallapps.yalltv.domain.model.PinError
import com.yallapps.yalltv.domain.model.PinRules
import com.yallapps.yalltv.domain.model.PlaybackResolutionError
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.domain.repository.ParentalAccess
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SecureParentalRepositoryTest {

    private lateinit var db: YallTvDatabase
    private var now = 1_000_000L
    private var sourceId = 0L
    private var newsCategory = 0L
    private var adultCategory = 0L

    /** Test-only reversible "cipher": the real one uses the Android Keystore. */
    private object XorCipher : SecretCipher {
        override fun encrypt(plaintext: ByteArray) = plaintext.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun decrypt(payload: ByteArray) = encrypt(payload)
    }

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), YallTvDatabase::class.java)
            .allowMainThreadQueries().build()
        sourceId = db.sourceDao().insert(SourceEntity(name = "Synthetic", type = "M3U_URL", location = "https://example.invalid/a", credentialRef = null, createdAtEpochMillis = 0))
        db.sourceDao().activateGeneration(sourceId, 1, 0, null, null)
        newsCategory = db.liveDao().insertCategory(LiveCategoryEntity(sourceId = sourceId, generation = 1, remoteKey = "news", name = "News", position = 0))
        adultCategory = db.liveDao().insertCategory(
            LiveCategoryEntity(sourceId = sourceId, generation = 1, remoteKey = "x", name = "XXX Adults", position = 1, isAdult = true),
        )
        db.liveDao().insertChannels(
            listOf("news" to newsCategory, "adult" to adultCategory).mapIndexed { i, (key, category) ->
                ChannelEntity(
                    sourceId = sourceId, generation = 1, categoryId = category, stableKey = key, kind = "LIVE", name = key, normalizedName = key,
                    logoUrl = null, tvgId = null, tvgName = null, number = null, streamUrl = "https://example.invalid/$key.m3u8", xtreamStreamId = null,
                    containerExtension = null, userAgent = null, referrer = null, position = i,
                )
            },
        )
        db.profileDao().insert(ProfileEntity(id = 1, name = "", colorIndex = 0, isKid = false, position = 0, createdAt = 0))
        db.profileDao().insert(ProfileEntity(id = 2, name = "Kid", colorIndex = 1, isKid = true, position = 1, createdAt = 0))
    }

    @After
    fun tearDown() = db.close()

    private fun kotlinx.coroutines.test.TestScope.repository() = SecureParentalRepository(
        db.parentalDao(),
        SecureStore(InMemoryPreferencesDataStore(), XorCipher, UnconfinedTestDispatcher(testScheduler)),
        Clock { now },
    )

    private suspend fun visibleChannels() = db.liveDao().channelIds(null).size

    @Test
    fun restrictedContentIsHiddenInKidsProfilesAndNeedsThePinElsewhere() = runTest {
        val parental = repository()
        assertEquals(ParentalAccess.ALLOWED, parental.accessFor(adultCategory)) // adult filter off, nothing locked

        assertNull(parental.setHideAdult(true))
        assertEquals(ParentalAccess.ALLOWED, parental.accessFor(adultCategory)) // no PIN: adults are not stopped
        db.profileDao().setActive(2)
        assertEquals(1, visibleChannels()) // kids never see the adult category
        assertEquals(listOf("News"), db.liveDao().observeCategories().first().map { it.name })
        assertEquals(ParentalAccess.BLOCKED, parental.accessFor(adultCategory))

        db.profileDao().setActive(1)
        assertEquals(2, visibleChannels())
        assertTrue(db.liveDao().observeCategories().first().first { it.id == adultCategory }.isLocked)

        assertNull(parental.setPin("2468"))
        parental.lockSession()
        assertEquals(ParentalAccess.PIN_REQUIRED, parental.accessFor(adultCategory))
        assertEquals(ParentalAccess.ALLOWED, parental.accessFor(newsCategory))
        assertEquals(PinError.LOCKED_OUT, parental.setCategoryLocked(newsCategory, true)) // changes need the PIN

        assertEquals(PinCheck.Accepted, parental.verify("2468"))
        assertEquals(ParentalAccess.ALLOWED, parental.accessFor(adultCategory))
        assertNull(parental.setCategoryLocked(newsCategory, true))
        db.profileDao().setActive(2)
        assertEquals(0, visibleChannels())

        // The unlock expires.
        now += PinRules.UNLOCK_MILLIS + 1
        assertEquals(ParentalAccess.PIN_REQUIRED, parental.accessFor(newsCategory))
    }

    @Test
    fun wrongPinsAreThrottledAndThePinIsNeverStoredInClear() = runTest {
        val store = SecureStore(InMemoryPreferencesDataStore(), XorCipher, UnconfinedTestDispatcher(testScheduler))
        val parental = SecureParentalRepository(db.parentalDao(), store, Clock { now })
        assertEquals(PinError.INVALID_FORMAT, parental.setPin("12a4"))
        assertNull(parental.setPin("2468"))
        assertFalse(store.get("parental.pin")!!.contains("2468"))
        parental.lockSession()

        repeat(PinRules.MAX_ATTEMPTS - 1) { assertEquals(PinCheck.Rejected(PinRules.MAX_ATTEMPTS - 1 - it), parental.verify("0000")) }
        val lockout = parental.verify("0000")
        assertTrue(lockout is PinCheck.LockedOut)
        assertTrue(parental.verify("2468") is PinCheck.LockedOut) // even the right PIN waits
        now += PinRules.LOCKOUT_MILLIS
        assertEquals(PinCheck.Accepted, parental.verify("2468"))
        assertNull(parental.removePin())
        assertTrue(parental.observeSettings().first().let { !it.pinSet })
    }

    @Test
    fun playbackResolverEnforcesParentalControls() = runTest {
        val parental = repository()
        parental.setHideAdult(true)
        parental.setPin("2468")
        parental.lockSession()
        val resolver = DefaultPlaybackResolver(
            db.liveDao(), db.sourceDao(), FakeCredentialRepository(), XtreamClient(OkHttpClient(), UnconfinedTestDispatcher(testScheduler)),
            db.vodDao(), parental,
        )
        val adultChannel = db.liveDao().channelIds(null).last()
        val error = runCatching { resolver.resolve(adultChannel) }.exceptionOrNull() as PlaybackResolutionException
        assertEquals(PlaybackResolutionError.PARENTAL_PIN_REQUIRED, error.error)
        parental.verify("2468")
        assertEquals("https://example.invalid/adult.m3u8", resolver.resolve(adultChannel).url)
    }
}
