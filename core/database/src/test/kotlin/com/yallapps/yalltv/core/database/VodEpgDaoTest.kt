package com.yallapps.yalltv.core.database

import android.content.Context
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.testing.asSnapshot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.core.database.entity.EpgChannelEntity
import com.yallapps.yalltv.core.database.entity.EpisodeEntity
import com.yallapps.yalltv.core.database.entity.LiveCategoryEntity
import com.yallapps.yalltv.core.database.entity.MovieEntity
import com.yallapps.yalltv.core.database.entity.ProgrammeEntity
import com.yallapps.yalltv.core.database.entity.SeriesEntity
import com.yallapps.yalltv.core.database.entity.SourceEntity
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
class VodEpgDaoTest {

    private lateinit var db: YallTvDatabase
    private var sourceId = 0L

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), YallTvDatabase::class.java).allowMainThreadQueries().build()
        sourceId = db.sourceDao().insert(SourceEntity(name = "S", type = "XTREAM", location = "https://example.invalid", credentialRef = "r", createdAtEpochMillis = 1))
    }

    @After
    fun tearDown() = db.close()

    private fun movie(key: String, category: Long?, position: Int) = MovieEntity(
        sourceId = sourceId, generation = 0, categoryId = category, stableKey = key, name = "Movie $key", normalizedName = "movie $key",
        posterUrl = null, plot = null, year = 2020, rating = 7.0, durationSeconds = 5400, streamUrl = null, xtreamStreamId = 1,
        containerExtension = "mp4", userAgent = null, referrer = null, detailsLoaded = false, position = position,
    )

    private fun episode(seriesId: Long, season: Int, number: Int) = EpisodeEntity(
        seriesId = seriesId, sourceId = sourceId, stableKey = "ep-$season-$number", season = season, episode = number,
        title = "Ep $number", plot = null, durationSeconds = 1500, imageUrl = null, streamUrl = null, xtreamEpisodeId = number.toLong(),
        containerExtension = "mp4", userAgent = null, referrer = null,
    )

    @Test
    fun moviesByCategoryWithProgressAndContinueWatching() = runTest {
        val vod = db.vodDao()
        val category = db.liveDao().insertCategory(LiveCategoryEntity(sourceId = sourceId, generation = 0, remoteKey = "1", name = "Action", position = 0, contentType = "MOVIE"))
        vod.insertMovies(listOf(movie("a", category, 0), movie("b", category, 1), movie("a", null, 2)))

        assertEquals(listOf("Action" to 2), vod.observeMovieCategories().first().map { it.name to it.channelCount })
        assertTrue(db.liveDao().observeCategories().first().isEmpty()) // VOD categories never appear in live TV

        vod.upsertProgress(sourceId, "MOVIE", "b", 60_000, 5_400_000, completed = false, updatedAt = 10)
        val movies = Pager(PagingConfig(10)) { vod.pagingMovies(category, "PROVIDER", null, null, null) }.flow.asSnapshot()
        assertEquals(listOf("Movie a", "Movie b"), movies.map { it.name })
        assertEquals(60_000L, movies[1].positionMillis)

        val continueWatching = vod.observeContinueWatching(10).first()
        assertEquals(listOf("Movie b"), continueWatching.map { it.title })

        vod.upsertProgress(sourceId, "MOVIE", "b", 5_390_000, 5_400_000, completed = true, updatedAt = 20)
        assertTrue(vod.observeContinueWatching(10).first().isEmpty())
    }

    @Test
    fun seriesEpisodesNextEpisodeAndCascade() = runTest {
        val vod = db.vodDao()
        val seriesId = vod.insertSeries(
            SeriesEntity(sourceId = sourceId, generation = 0, categoryId = null, stableKey = "s1", name = "Show", normalizedName = "show",
                posterUrl = null, plot = null, year = null, rating = null, xtreamSeriesId = 9, episodesLoadedAt = null, position = 0),
        )
        vod.insertEpisodes(listOf(episode(seriesId, 2, 1), episode(seriesId, 1, 2), episode(seriesId, 1, 1)))

        assertEquals(listOf(1 to 1, 1 to 2, 2 to 1), vod.observeEpisodes(seriesId).first().map { it.season to it.episode })
        assertEquals(2, vod.nextEpisode(seriesId, 1, 1)!!.episode)
        assertEquals(2, vod.nextEpisode(seriesId, 1, 2)!!.season)
        assertNull(vod.nextEpisode(seriesId, 2, 1))

        vod.upsertProgress(sourceId, "EPISODE", "ep-1-2", 30_000, 1_500_000, false, 5)
        assertEquals("S1 E2 · Ep 2", vod.observeContinueWatching(5).first().single().subtitle)

        vod.deleteSeriesExcept(sourceId, keep = 1) // re-import with a new generation
        assertTrue(vod.observeEpisodes(seriesId).first().isEmpty())
    }

    @Test
    fun epgMatchingNowNextAndSearch() = runTest {
        val live = db.liveDao()
        val epg = db.epgDao()
        live.insertChannels(
            listOf(
                ChannelEntity(sourceId = sourceId, generation = 0, categoryId = null, stableKey = "1", kind = "LIVE", name = "Synthetic News",
                    normalizedName = "synthetic news", logoUrl = null, tvgId = "NEWS.syn", tvgName = null, number = 1, streamUrl = null,
                    xtreamStreamId = 1, containerExtension = "ts", userAgent = null, referrer = null, position = 0),
                ChannelEntity(sourceId = sourceId, generation = 0, categoryId = null, stableKey = "2", kind = "LIVE", name = "Sport One",
                    normalizedName = "sport one", logoUrl = null, tvgId = null, tvgName = null, number = 2, streamUrl = null,
                    xtreamStreamId = 2, containerExtension = "ts", userAgent = null, referrer = null, position = 1),
                ChannelEntity(sourceId = sourceId, generation = 0, categoryId = null, stableKey = "3", kind = "LIVE", name = "Unknown",
                    normalizedName = "unknown", logoUrl = null, tvgId = null, tvgName = null, number = 3, streamUrl = null,
                    xtreamStreamId = 3, containerExtension = "ts", userAgent = null, referrer = null, position = 2),
            ),
        )
        epg.insertChannels(listOf(EpgChannelEntity(sourceId, 1, "news.syn", "news"), EpgChannelEntity(sourceId, 1, "sport1", "sport one")))
        epg.insertProgrammes(
            listOf(
                ProgrammeEntity(sourceId = sourceId, generation = 1, epgChannelId = "news.syn", startAt = 0, stopAt = 100, title = "Morning", normalizedTitle = "morning", subtitle = null, description = null, category = null),
                ProgrammeEntity(sourceId = sourceId, generation = 1, epgChannelId = "news.syn", startAt = 100, stopAt = 200, title = "Noon News", normalizedTitle = "noon news", subtitle = null, description = null, category = null),
                ProgrammeEntity(sourceId = sourceId, generation = 1, epgChannelId = "sport1", startAt = 50, stopAt = 150, title = "Match", normalizedTitle = "match", subtitle = null, description = null, category = null),
            ),
        )
        epg.activate(sourceId, generation = 1, syncedAt = 1)
        epg.matchChannels(sourceId, epgGeneration = 1, liveGeneration = 0)
        assertEquals(2, epg.matchedChannelCount(sourceId, 0))

        val ids = live.channelIds(null)
        assertEquals(listOf("Morning", "Noon News"), epg.observeSchedule(ids[0], from = 50, to = 300).first().map { it.title }) // by tvg-id (case-insensitive)
        assertEquals(listOf("Match"), epg.observeSchedule(ids[1], from = 0, to = 300).first().map { it.title }) // by display name
        assertTrue(epg.observeSchedule(ids[2], 0, 300).first().isEmpty())

        assertEquals(listOf("Noon News"), epg.searchProgrammes("%news%", now = 120, limit = 10).first().map { it.title })
    }
}
