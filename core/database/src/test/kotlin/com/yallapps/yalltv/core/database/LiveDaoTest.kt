package com.yallapps.yalltv.core.database

import android.content.Context
import androidx.paging.testing.asSnapshot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yallapps.yalltv.core.database.dao.LiveDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.core.database.entity.LiveCategoryEntity
import com.yallapps.yalltv.core.database.entity.SourceEntity
import androidx.paging.Pager
import androidx.paging.PagingConfig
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
class LiveDaoTest {

    private lateinit var database: YallTvDatabase
    private lateinit var sources: SourceDao
    private lateinit var live: LiveDao
    private var sourceId = 0L

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, YallTvDatabase::class.java).allowMainThreadQueries().build()
        sources = database.sourceDao()
        live = database.liveDao()
        sourceId = sources.insert(SourceEntity(name = "S", type = "M3U_URL", location = "https://example.invalid", credentialRef = null, createdAtEpochMillis = 1))
    }

    @After
    fun tearDown() = database.close()

    private fun channel(key: String, generation: Int, categoryId: Long?, position: Int, kind: String = "LIVE", name: String = key) =
        ChannelEntity(
            sourceId = sourceId, generation = generation, categoryId = categoryId, stableKey = key, kind = kind,
            name = name, normalizedName = name.lowercase(), logoUrl = null, tvgId = null, tvgName = null, number = null,
            streamUrl = "https://example.invalid/$key", xtreamStreamId = null, containerExtension = null,
            userAgent = null, referrer = null, position = position,
        )

    private suspend fun seedGeneration(generation: Int, names: List<String>): Long {
        val category = live.insertCategory(LiveCategoryEntity(sourceId = sourceId, generation = generation, remoteKey = "News", name = "News", position = 0))
        live.insertChannels(names.mapIndexed { i, n -> channel(n, generation, category, i) })
        return category
    }

    @Test
    fun duplicatesAreIgnoredAndReportedAsMinusOne() = runTest {
        val ids = live.insertChannels(listOf(channel("a", 1, null, 0), channel("a", 1, null, 1), channel("b", 1, null, 2)))
        assertEquals(1, ids.count { it == -1L })
    }

    @Test
    fun onlyTheActiveGenerationIsVisible() = runTest {
        seedGeneration(0, listOf("old1", "old2"))
        val newCategory = seedGeneration(1, listOf("new1"))

        assertEquals(2, live.channelIds(null).size)

        sources.activateGeneration(sourceId, 1, syncedAt = 5, epgUrl = null, accountExpiresAt = null)
        live.deleteChannelsExcept(sourceId, 1)
        live.deleteCategoriesExcept(sourceId, 1)

        assertEquals(1, live.channelIds(null).size)
        val categories = live.observeCategories().first()
        assertEquals(listOf(newCategory), categories.map { it.id })
        assertEquals(1, categories.single().channelCount)
    }

    @Test
    fun categoriesOnlyCountLiveChannels() = runTest {
        val category = live.insertCategory(LiveCategoryEntity(sourceId = sourceId, generation = 0, remoteKey = "VOD", name = "VOD", position = 0))
        live.insertChannels(listOf(channel("m", 0, category, 0, kind = "MOVIE")))
        assertTrue(live.observeCategories().first().isEmpty())
    }

    @Test
    fun favoritesAndRecentSurviveReimportThroughStableKeys() = runTest {
        seedGeneration(0, listOf("a", "b", "c"))
        live.addFavorite(sourceId, "b", addedAt = 10)
        live.upsertRecent(sourceId, "c", watchedAt = 20)

        // Re-import: new generation with the same stable keys, old generation removed.
        seedGeneration(1, listOf("a", "b", "c"))
        sources.activateGeneration(sourceId, 1, 30, null, null)
        live.deleteChannelsExcept(sourceId, 1)

        val favorites = Pager(PagingConfig(pageSize = 10)) { live.pagingFavorites() }.flow.asSnapshot()
        assertEquals(listOf("b"), favorites.map { it.name })
        assertTrue(favorites.single().isFavorite)
        assertEquals(listOf("c"), live.observeRecent(10).first().map { it.name })
    }

    @Test
    fun pagingByCategoryAndSearch() = runTest {
        val category = seedGeneration(0, listOf("Alpha News", "Beta Sport", "News 24"))
        live.insertChannels(listOf(channel("x", 0, null, 9, name = "Other News")))

        val inCategory = Pager(PagingConfig(pageSize = 2)) { live.pagingChannels(category) }.flow.asSnapshot()
        assertEquals(listOf("Alpha News", "Beta Sport", "News 24"), inCategory.map { it.name })

        val found = live.searchChannels("%news%", "news%", 10).first().map { it.name }
        assertEquals("News 24", found.first()) // prefix matches first
        assertEquals(setOf("Alpha News", "News 24", "Other News"), found.toSet())
    }

    @Test
    fun removingFavoriteAndTrimmingRecent() = runTest {
        seedGeneration(0, listOf("a", "b", "c"))
        live.addFavorite(sourceId, "a", 1)
        live.removeFavorite(sourceId, "a")
        assertTrue(live.favoriteIds().isEmpty())

        listOf("a", "b", "c").forEachIndexed { i, key -> live.upsertRecent(sourceId, key, i.toLong()) }
        live.trimRecent(keep = 2)
        assertEquals(2, live.recentIds(10).size)
    }

    @Test
    fun deletingSourceCascadesToContent() = runTest {
        seedGeneration(0, listOf("a"))
        val id = live.channelIds(null).single()
        sources.deleteById(sourceId)
        assertNull(live.channelEntity(id))
    }
}
