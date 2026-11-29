package com.yallapps.yalltv.core.data

import android.content.Context
import androidx.paging.testing.asSnapshot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.data.repository.DefaultPlaybackResolver
import com.yallapps.yalltv.core.data.repository.OfflineEpgRepository
import com.yallapps.yalltv.core.data.repository.OfflineLiveRepository
import com.yallapps.yalltv.core.data.repository.OfflineSourceRepository
import com.yallapps.yalltv.core.data.repository.OfflineVodRepository
import com.yallapps.yalltv.core.data.repository.OfflineDiagnosticsRepository
import com.yallapps.yalltv.core.data.repository.OfflineGuideMappingRepository
import com.yallapps.yalltv.domain.model.StreamProblem
import com.yallapps.yalltv.core.data.sync.CountingInputStream
import com.yallapps.yalltv.core.data.sync.DefaultEpgSyncManager
import com.yallapps.yalltv.core.data.sync.DefaultSourceSyncManager
import com.yallapps.yalltv.core.data.sync.ImportFailure
import com.yallapps.yalltv.core.data.sync.LocalFileAccess
import com.yallapps.yalltv.core.data.sync.PlaylistFetcher
import com.yallapps.yalltv.core.data.sync.PlaylistStream
import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.YallTvDatabase
import com.yallapps.yalltv.core.testing.FakeCredentialRepository
import com.yallapps.yalltv.core.testing.FakeParentalRepository
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.domain.model.AddSourceRequest
import com.yallapps.yalltv.domain.model.AddSourceResult
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.EpgOverrideError
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.EpisodesLoadResult
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.NowNext
import com.yallapps.yalltv.domain.model.PlaybackResolutionError
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.domain.model.VodFilter
import com.yallapps.yalltv.domain.model.VodSort
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/** Movies, series, resume points and XMLTV guide on a real in-memory database. Synthetic data only. */
@RunWith(RobolectricTestRunner::class)
class VodEpgImportTest {

    private lateinit var database: YallTvDatabase
    private lateinit var server: MockWebServer
    private val files = mutableMapOf<String, ByteArray>()
    private val preferences = com.yallapps.yalltv.core.testing.FakeUserPreferencesRepository()
    private val credentials = FakeCredentialRepository()
    private var failVod = false
    private var archive = false

    private val fetcher = object : PlaylistFetcher {
        override suspend fun openUrl(url: String): PlaylistStream {
            val bytes = files[url] ?: throw ImportFailure(ImportError.NOT_FOUND)
            return PlaylistStream(CountingInputStream(bytes.inputStream(), Long.MAX_VALUE), bytes.size.toLong())
        }
        override suspend fun openFile(contentUri: String) = openUrl(contentUri)
    }

    private val noFileAccess = object : LocalFileAccess(ApplicationProvider.getApplicationContext()) {
        override fun persistReadPermission(contentUri: String) = Unit
        override fun releaseReadPermission(contentUri: String) = Unit
    }

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), YallTvDatabase::class.java)
            .allowMainThreadQueries().build()
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.requestUrl?.encodedPath) {
                    "/stream/ok.m3u8" -> MockResponse().setHeader("Content-Type", "application/vnd.apple.mpegurl").setBody("#EXTM3U\n#EXT-X-VERSION:3\n")
                    "/stream/login.m3u8" -> MockResponse().setHeader("Content-Type", "text/html").setBody("<html>login</html>")
                    "/stream/gone.ts" -> MockResponse().setResponseCode(404)
                    else -> xtreamResponse(request.requestUrl?.queryParameter("action"))
                }
            }
            start()
        }
    }

    @After
    fun tearDown() {
        database.close()
        server.shutdown()
    }

    private fun xtreamResponse(action: String?): MockResponse = when (action) {
        null -> MockResponse().setBody(
            """{"user_info":{"auth":1,"status":"Active","allowed_output_formats":["m3u8"]},"server_info":{"timezone":"Europe/Paris"}}""",
        )
        "get_live_categories" -> MockResponse().setBody("[]")
        "get_live_streams" -> if (archive) {
            MockResponse().setBody("""[{"stream_id":1,"name":"Synthetic Live","tv_archive":1,"tv_archive_duration":"3"}]""")
        } else {
            MockResponse().setBody("""[{"stream_id":1,"name":"Synthetic Live"}]""")
        }
        "get_vod_categories" -> MockResponse().setBody("""[{"category_id":"7","category_name":"Cinema"}]""")
        "get_vod_streams" -> if (failVod) {
            MockResponse().setResponseCode(500)
        } else {
            MockResponse().setBody("""[{"stream_id":501,"name":"Synthetic Film","category_id":"7","container_extension":"mkv","rating":"7.5"}]""")
        }
        "get_vod_info" -> MockResponse().setBody("""{"info":{"plot":"A synthetic plot","duration_secs":5400,"releasedate":"2020-05-01"}}""")
        "get_series_categories" -> MockResponse().setBody("""[{"category_id":"9","category_name":"Shows"}]""")
        "get_series" -> MockResponse().setBody("""[{"series_id":900,"name":"Synthetic Series","category_id":"9"}]""")
        "get_series_info" -> MockResponse().setBody(
            """{"episodes":{"1":[{"id":"9002","episode_num":2,"title":"Second"},{"id":"9001","episode_num":1,"title":"Pilot"}]}}""",
        )
        else -> MockResponse().setResponseCode(404)
    }

    private class Env(
        val sources: OfflineSourceRepository,
        val sync: DefaultSourceSyncManager,
        val epgSync: DefaultEpgSyncManager,
        val live: OfflineLiveRepository,
        val vod: OfflineVodRepository,
        val epg: OfflineEpgRepository,
        val resolver: DefaultPlaybackResolver,
    )

    private fun TestScope.env(): Env {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val clock = Clock { NOW }
        val xtream = XtreamClient(OkHttpClient(), dispatcher)
        val transaction = TransactionRunner(database)
        val epgSync = DefaultEpgSyncManager(
            backgroundScope, dispatcher, transaction, database.sourceDao(), database.epgDao(), fetcher, xtream, credentials, clock, preferences,
        )
        val sync = DefaultSourceSyncManager(
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            transaction = transaction,
            sourceDao = database.sourceDao(),
            liveDao = database.liveDao(),
            vodDao = database.vodDao(),
            epgDao = database.epgDao(),
            playlistFetcher = fetcher,
            xtreamClient = xtream,
            credentialRepository = credentials,
            clock = clock,
            epgSync = { epgSync },
        )
        return Env(
            sources = OfflineSourceRepository(database.sourceDao(), credentials, sync, xtream, noFileAccess, clock, epgSync),
            sync = sync,
            epgSync = epgSync,
            live = OfflineLiveRepository(database.liveDao(), clock),
            vod = OfflineVodRepository(database.vodDao(), database.sourceDao(), credentials, xtream, transaction, clock),
            epg = OfflineEpgRepository(epgSync, database.epgDao(), database.sourceDao(), noFileAccess, preferences),
            resolver = DefaultPlaybackResolver(database.liveDao(), database.sourceDao(), credentials, xtream, database.vodDao(), FakeParentalRepository()),
        )
    }

    private suspend fun Env.awaitImport(sourceId: Long): ImportState =
        sync.observe().first { val s = it[sourceId]; s is ImportState.Succeeded || s is ImportState.Failed || s is ImportState.Cancelled }[sourceId]!!

    private suspend fun Env.awaitGuide(sourceId: Long): EpgSyncState =
        epg.observeStates().first { val s = it[sourceId]; s != null && s != EpgSyncState.Running }[sourceId]!!

    private suspend fun Env.addM3u(): Long {
        files[PLAYLIST] = PLAYLIST_TEXT.toByteArray()
        val id = (sources.add(AddSourceRequest.M3uUrl("Synthetic", PLAYLIST)) as AddSourceResult.Added).sourceId
        assertTrue(awaitImport(id) is ImportState.Succeeded)
        awaitGuide(id) // the guide refresh follows every import; let it settle before the test ends
        return id
    }

    @Test
    fun m3uSplitsLiveMoviesAndSeriesIntoTheirOwnCatalogues() = runTest {
        val env = env()
        val id = env.addM3u()

        val report = (env.sync.observe().first()[id] as ImportState.Succeeded).report
        assertEquals(2, report.liveChannels)
        assertEquals(3, report.vodEntries) // 1 movie + 2 episodes

        assertEquals(listOf("Synthetic News", "Synthetic Sport"), env.live.pagedChannels(ChannelFilter.All).asSnapshot().map { it.name })
        assertEquals(listOf("News"), env.live.observeCategories().first().map { it.name })
        assertEquals(listOf("Films" to 1), env.vod.observeMovieCategories().first().map { it.name to it.itemCount })
        assertEquals(listOf("Shows" to 1), env.vod.observeSeriesCategories().first().map { it.name to it.itemCount })

        val movie = env.vod.pagedMovies(null).asSnapshot().single()
        assertEquals("Synthetic Movie", movie.name)
        assertNull(movie.progress)
        val series = env.vod.pagedSeries(null).asSnapshot().single()
        assertEquals("Synthetic Show", series.name)
        assertEquals(EpisodesLoadResult.Loaded, env.vod.loadEpisodes(series.id))
        val episodes = env.vod.observeEpisodes(series.id).first()
        assertEquals(listOf(1 to "Pilot", 2 to "Second"), episodes.map { it.episode to it.title })

        assertEquals("https://example.invalid/movie/u/p/10.mkv", env.resolver.resolveMovie(movie.id).url)
        assertEquals("https://example.invalid/series/u/p/12.mkv", env.resolver.resolveEpisode(episodes[1].id).url)
        assertEquals(episodes[1].id, env.vod.nextEpisode(episodes[0].id)?.id)
        assertNull(env.vod.nextEpisode(episodes[1].id))

        assertEquals(2, env.vod.search("synthetic", 10).first().let { it.movies.size + it.series.size })

        // Sorts keep every title; year and rating filters leave out titles without them.
        for (sort in VodSort.entries) {
            assertEquals(listOf(movie.id), env.vod.pagedMovies(null, VodFilter(sort = sort)).asSnapshot().map { it.id })
            assertEquals(listOf(series.id), env.vod.pagedSeries(null, VodFilter(sort = sort)).asSnapshot().map { it.id })
        }
        assertEquals(emptyList<Long>(), env.vod.pagedMovies(null, VodFilter(minRating = 5)).asSnapshot().map { it.id })
        assertEquals(emptyList<Long>(), env.vod.pagedSeries(null, VodFilter(decade = 2020)).asSnapshot().map { it.id })
        // Home discovery queries run; this title has no poster, so none of them suggests it.
        assertEquals(0, env.vod.observeNewMovies(10).first().size + env.vod.observeTopMovies(10).first().size + env.vod.observeTopSeries(10).first().size)
        assertEquals(0, env.vod.observeMoviesIn(listOfNotNull(movie.categoryId), 10).first().size)
    }

    @Test
    fun resumePointsFeedContinueWatchingAndSurviveReimport() = runTest {
        val env = env()
        val id = env.addM3u()
        val movie = env.vod.pagedMovies(null).asSnapshot().single()
        val series = env.vod.pagedSeries(null).asSnapshot().single()
        val (pilot, second) = env.vod.observeEpisodes(series.id).first()

        env.vod.saveProgress(ContentType.MOVIE, movie.id, positionMillis = 600_000, durationMillis = 6_000_000)
        env.vod.saveProgress(ContentType.EPISODE, pilot.id, positionMillis = 2_900_000, durationMillis = 3_000_000) // finished
        env.vod.saveProgress(ContentType.EPISODE, second.id, positionMillis = 60_000, durationMillis = 3_000_000)
        env.vod.saveProgress(ContentType.LIVE, 1, positionMillis = 60_000, durationMillis = 0) // ignored

        val items = env.vod.observeContinueWatching(10).first()
        assertEquals(setOf(ContentType.MOVIE to movie.id, ContentType.EPISODE to second.id), items.map { it.type to it.contentId }.toSet())
        assertEquals("S1 E2 · Second", items.first { it.type == ContentType.EPISODE }.subtitle)
        assertTrue(env.vod.progress(ContentType.EPISODE, pilot.id)!!.completed)

        // Re-import: new rows, same stable keys -> resume points are kept.
        env.sync.refresh(id)
        env.awaitImport(id)
        val reimported = env.vod.pagedMovies(null).asSnapshot().single()
        assertFalse(reimported.id == movie.id)
        assertEquals(600_000L, reimported.progress?.positionMillis)
        assertTrue(reimported.progress!!.resumable)
        assertEquals(2, env.vod.observeContinueWatching(10).first().size)

        env.vod.clearProgress(ContentType.MOVIE, reimported.id)
        assertNull(env.vod.progress(ContentType.MOVIE, reimported.id))
    }

    @Test
    fun guideIsImportedMatchedToChannelsAndSearchable() = runTest {
        val env = env()
        files[GUIDE] = GUIDE_TEXT.toByteArray()
        val id = env.addM3u()

        assertEquals(EpgSyncState.Succeeded(channels = 2, programmes = 3, matchedChannels = 2), env.awaitGuide(id))
        val news = env.live.pagedChannels(ChannelFilter.All).asSnapshot().first { it.name == "Synthetic News" }
        val schedule = env.epg.observeSchedule(news.id, NOW - HOUR, NOW + 3 * HOUR).first()
        assertEquals(listOf("Evening News", "Late Show"), schedule.map { it.title })
        assertEquals("Evening News", NowNext.from(schedule, NOW).now?.title)
        assertEquals("Late Show", NowNext.from(schedule, NOW).next?.title)

        val matches = env.epg.search("late", NOW, 10).first()
        assertEquals(listOf("Synthetic News" to "Late Show"), matches.map { it.channelName to it.programme.title })
        assertEquals(NOW, env.sources.observeSources().first().single().epgSyncedAtEpochMillis)

        // A broken refresh keeps the previous guide and records the error.
        files[GUIDE] = "<html><body>login</body></html>".toByteArray()
        env.epg.refresh(id)
        assertEquals(EpgSyncState.Failed(ImportError.NOT_A_GUIDE), env.awaitGuide(id))
        assertEquals(2, env.epg.observeSchedule(news.id, NOW - HOUR, NOW + 3 * HOUR).first().size)
        assertEquals(ImportError.NOT_A_GUIDE, env.sources.observeSources().first().single().epgError)

        // The guide stays attached after a playlist re-import (new channel rows).
        env.sync.refresh(id)
        env.awaitImport(id)
        val reimported = env.live.pagedChannels(ChannelFilter.All).asSnapshot().first { it.name == "Synthetic News" }
        assertEquals(2, env.epg.observeSchedule(reimported.id, NOW - HOUR, NOW + 3 * HOUR).first().size)
    }

    @Test
    fun customGuideIsValidatedAndMayBeCompressed() = runTest {
        val env = env()
        val id = env.addM3u()
        assertEquals(EpgSyncState.Failed(ImportError.NOT_FOUND), env.awaitGuide(id)) // announced guide not reachable

        assertEquals(EpgOverrideError.UNSUPPORTED_URL, env.epg.setCustomGuide(id, "ftp://example.invalid/guide.xml"))
        assertEquals(EpgOverrideError.INVALID_URL, env.epg.setCustomGuide(id, "not a url"))

        files[CUSTOM_GUIDE] = gzip(GUIDE_TEXT)
        assertNull(env.epg.setCustomGuide(id, CUSTOM_GUIDE))
        assertEquals(EpgSyncState.Succeeded(channels = 2, programmes = 3, matchedChannels = 2), env.awaitGuide(id))
        val source = env.sources.observeSources().first().single()
        assertEquals(CUSTOM_GUIDE, source.customEpgUrl)
        assertNull(source.epgError)

        env.sources.delete(id)
        assertTrue(env.epgSync.observe().first().isEmpty())
    }

    @Test
    fun xtreamCataloguesLoadLazilyAndBuildUrlsAtPlayTime() = runTest {
        val env = env()
        val id = (env.sources.add(AddSourceRequest.Xtream("Panel", server.url("/").toString(), "u", "p")) as AddSourceResult.Added).sourceId
        val report = (env.awaitImport(id) as ImportState.Succeeded).report
        env.awaitGuide(id)
        assertEquals(1, report.liveChannels)
        assertEquals(2, report.vodEntries)

        val movie = env.vod.pagedMovies(null).asSnapshot().single()
        assertEquals(listOf("Cinema"), env.vod.observeMovieCategories().first().map { it.name })
        assertEquals(7.5, movie.rating!!, 0.0)
        assertNull(movie.plot)
        env.vod.loadMovieDetails(movie.id)
        val detailed = env.vod.observeMovie(movie.id).first()!!
        assertEquals("A synthetic plot", detailed.plot)
        assertEquals(5400L, detailed.durationSeconds)
        assertEquals(2020, detailed.year)
        assertTrue(env.resolver.resolveMovie(movie.id).url.endsWith("/movie/u/p/501.mkv"))

        val series = env.vod.pagedSeries(null).asSnapshot().single()
        assertTrue(env.vod.observeEpisodes(series.id).first().isEmpty())
        assertEquals(EpisodesLoadResult.Loaded, env.vod.loadEpisodes(series.id))
        val episodes = env.vod.observeEpisodes(series.id).first()
        assertEquals(listOf("Pilot", "Second"), episodes.map { it.title })
        assertTrue(env.resolver.resolveEpisode(episodes.first().id).url.endsWith("/series/u/p/9001.mp4"))

        // Resume points survive a forced episode reload (rows are recreated).
        env.vod.saveProgress(ContentType.EPISODE, episodes.first().id, 120_000, 1_000_000)
        env.vod.loadEpisodes(series.id, force = true)
        assertEquals(120_000L, env.vod.observeEpisodes(series.id).first().first().progress?.positionMillis)
    }

    @Test
    fun xtreamVodFailureIsAWarningNotAFailure() = runTest {
        val env = env()
        failVod = true
        val id = (env.sources.add(AddSourceRequest.Xtream("Panel", server.url("/").toString(), "u", "p")) as AddSourceResult.Added).sourceId
        val report = (env.awaitImport(id) as ImportState.Succeeded).report
        env.awaitGuide(id)
        assertEquals(1, report.liveChannels)
        assertEquals(1, report.vodEntries) // the series catalogue still loaded
        assertEquals(1, report.warnings)
    }

    @Test
    fun missingEpisodeIsReported() = runTest {
        val env = env()
        env.addM3u()
        val missing = runCatching { env.resolver.resolveEpisode(999) }.exceptionOrNull()
        assertEquals(PlaybackResolutionError.CONTENT_NOT_FOUND, (missing as PlaybackResolutionException).error)
    }

    private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()

    @Test
    fun tolerantAndManualGuideMatching() = runTest {
        val env = env()
        files[PLAYLIST] = """
            #EXTM3U url-tvg="$GUIDE"
            #EXTINF:-1,FR | Synthetic Docs HD
            https://example.invalid/live/docs.m3u8
            #EXTINF:-1,Synthetic Music
            https://example.invalid/live/music.m3u8
        """.trimIndent().toByteArray()
        files[GUIDE] = """
            <tv>
              <channel id="docs.x"><display-name>Synthetic Docs</display-name></channel>
              <channel id="tunes.x"><display-name>Tunes Channel</display-name></channel>
              <programme channel="docs.x" start="20231114220000 +0000" stop="20231114230000 +0000"><title>Docs Now</title></programme>
              <programme channel="tunes.x" start="20231114220000 +0000" stop="20231114230000 +0000"><title>Tunes Now</title></programme>
            </tv>
        """.trimIndent().toByteArray()
        val id = (env.sources.add(AddSourceRequest.M3uUrl("Synthetic", PLAYLIST)) as AddSourceResult.Added).sourceId
        env.awaitImport(id)
        assertEquals(EpgSyncState.Succeeded(channels = 2, programmes = 2, matchedChannels = 1), env.awaitGuide(id)) // docs by tolerant key

        val channels = env.live.pagedChannels(ChannelFilter.All).asSnapshot()
        val docs = channels.first { it.name.contains("Docs") }
        val music = channels.first { it.name == "Synthetic Music" }
        assertEquals(listOf("Docs Now"), env.epg.observeSchedule(docs.id, NOW - HOUR, NOW + HOUR).first().map { it.title })
        assertTrue(env.epg.observeSchedule(music.id, NOW - HOUR, NOW + HOUR).first().isEmpty())

        // Manual choice: offered from the guide, applied at once, kept after a re-import.
        val mapping = OfflineGuideMappingRepository(database.liveDao(), database.epgDao(), database.sourceDao(), TransactionRunner(database))
        assertEquals(listOf("tunes.x"), mapping.observeGuideChannels(music.id, "tunes", 10).first().map { it.id })
        mapping.setMapping(music.id, "tunes.x")
        assertEquals("tunes.x", mapping.observeMapping(music.id).first())
        assertEquals(listOf("Tunes Now"), env.epg.observeSchedule(music.id, NOW - HOUR, NOW + HOUR).first().map { it.title })
        env.sync.refresh(id)
        env.awaitImport(id)
        val reimported = env.live.pagedChannels(ChannelFilter.All).asSnapshot().first { it.name == "Synthetic Music" }
        assertEquals(listOf("Tunes Now"), env.epg.observeSchedule(reimported.id, NOW - HOUR, NOW + HOUR).first().map { it.title })
        mapping.setMapping(reimported.id, null)
        assertTrue(env.epg.observeSchedule(reimported.id, NOW - HOUR, NOW + HOUR).first().isEmpty())
    }

    @Test
    fun additionalGuideOnlyCompletesChannelsWithoutProgrammes() = runTest {
        val env = env()
        files[PLAYLIST] = """
            #EXTM3U url-tvg="$GUIDE"
            #EXTINF:-1,FR | Synthetic Docs HD
            https://example.invalid/live/docs.m3u8
            #EXTINF:-1,Synthetic Music
            https://example.invalid/live/music.m3u8
        """.trimIndent().toByteArray()
        files[GUIDE] = """
            <tv>
              <channel id="docs.x"><display-name>Synthetic Docs</display-name></channel>
              <channel id="music.main"><display-name>Synthetic Music</display-name></channel>
              <programme channel="docs.x" start="20231114220000 +0000" stop="20231114230000 +0000"><title>Docs Now</title></programme>
            </tv>
        """.trimIndent().toByteArray()
        files[EXTRA_GUIDE] = """
            <tv>
              <channel id="docs.extra"><display-name>Synthetic Docs</display-name></channel>
              <channel id="music.extra"><display-name>Synthetic Music</display-name></channel>
              <programme channel="docs.extra" start="20231114220000 +0000" stop="20231114230000 +0000"><title>Should Not Replace</title></programme>
              <programme channel="music.extra" start="20231114220000 +0000" stop="20231114230000 +0000"><title>Extra Music</title></programme>
            </tv>
        """.trimIndent().toByteArray()
        val id = (env.sources.add(AddSourceRequest.M3uUrl("Synthetic", PLAYLIST)) as AddSourceResult.Added).sourceId
        env.awaitImport(id)
        env.awaitGuide(id)

        assertEquals(EpgOverrideError.INVALID_URL, env.epg.setExtraGuide(id, "not a url"))
        assertNull(env.epg.setExtraGuide(id, EXTRA_GUIDE))
        assertTrue(env.awaitGuide(id) is EpgSyncState.Succeeded)
        assertEquals(EXTRA_GUIDE, env.epg.observeExtraGuides().first()[id])

        val channels = env.live.pagedChannels(ChannelFilter.All).asSnapshot()
        val docs = channels.first { it.name.contains("Docs") }
        val music = channels.first { it.name == "Synthetic Music" }
        assertEquals(listOf("Docs Now"), env.epg.observeSchedule(docs.id, NOW - HOUR, NOW + HOUR).first().map { it.title })
        assertEquals(listOf("Extra Music"), env.epg.observeSchedule(music.id, NOW - HOUR, NOW + HOUR).first().map { it.title })

        // A broken additional guide never fails the refresh; the main guide still loads.
        files[EXTRA_GUIDE] = "<html>down</html>".toByteArray()
        env.epg.refresh(id)
        assertTrue(env.awaitGuide(id) is EpgSyncState.Succeeded)
        assertEquals(listOf("Docs Now"), env.epg.observeSchedule(docs.id, NOW - HOUR, NOW + HOUR).first().map { it.title })

        assertNull(env.epg.setExtraGuide(id, null))
        assertTrue(env.epg.observeExtraGuides().first().isEmpty())
        env.awaitGuide(id)
    }

    @Test
    fun diagnosticsReportContentAndCheckStreams() = runTest {
        val env = env()
        val base = server.url("/stream/").toString()
        files[PLAYLIST] = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://example.invalid/logo.png" group-title="News",Working
            ${base}ok.m3u8
            #EXTINF:-1 group-title="News",Login page
            ${base}login.m3u8
            #EXTINF:-1,Gone
            ${base}gone.ts
        """.trimIndent().toByteArray()
        val id = (env.sources.add(AddSourceRequest.M3uUrl("Synthetic", PLAYLIST)) as AddSourceResult.Added).sourceId
        env.awaitImport(id)
        env.awaitGuide(id)
        val diagnostics = OfflineDiagnosticsRepository(database.diagnosticsDao(), database.sourceDao(), env.resolver, OkHttpClient(), UnconfinedTestDispatcher(testScheduler), com.yallapps.yalltv.core.testing.FakeCredentialRepository(), com.yallapps.yalltv.data.xtream.XtreamClient(OkHttpClient()))

        val stats = diagnostics.observe(id).first()!!
        assertEquals(3, stats.liveChannels)
        assertEquals(2, stats.withoutLogo)
        assertEquals(1, stats.withoutCategory)
        assertEquals(3, stats.lastReport?.liveChannels)

        val result = diagnostics.checkStreams(id, limit = 20) { _, _ -> }
        assertEquals(3, result.checked)
        assertEquals(1, result.working)
        assertEquals(mapOf("Login page" to StreamProblem.NOT_A_STREAM, "Gone" to StreamProblem.NOT_FOUND), result.failures.associate { it.channelName to it.problem })
    }

    @Test
    fun xtreamArchiveIsReplayedThroughTheTimeshiftEndpoint() = runTest {
        val env = env()
        archive = true
        val id = (env.sources.add(AddSourceRequest.Xtream("Panel", server.url("/").toString(), "u", "p")) as AddSourceResult.Added).sourceId
        env.awaitImport(id)
        env.awaitGuide(id)
        val channel = env.live.pagedChannels(ChannelFilter.All).asSnapshot().single()
        assertEquals(3, channel.catchupDays)

        // 2023-11-14 21:00 UTC = 22:00 in Paris, the panel's zone; 45 minutes.
        val start = 1_699_995_600_000L
        val source = env.resolver.resolveCatchup(channel.id, start, start + 45 * 60_000)
        assertEquals(server.url("/timeshift/u/p/45/2023-11-14:22-00/1.ts").toString(), source.url)
    }

    @Test
    fun m3uReplayIsBuiltFromThePlaylistTemplate() = runTest {
        val env = env()
        files[PLAYLIST] = """
            #EXTM3U
            #EXTINF:-1 catchup="append" catchup-days="2" catchup-source="?utc={utc}&lutc={lutc}",Replay
            https://example.invalid/replay.m3u8
            #EXTINF:-1,Plain
            https://example.invalid/plain.m3u8
        """.trimIndent().toByteArray()
        val id = (env.sources.add(AddSourceRequest.M3uUrl("Synthetic", PLAYLIST)) as AddSourceResult.Added).sourceId
        env.awaitImport(id)
        env.awaitGuide(id)
        val (replay, plain) = env.live.pagedChannels(ChannelFilter.All).asSnapshot()
        assertEquals(2, replay.catchupDays)
        assertEquals(0, plain.catchupDays)

        val start = 1_699_995_600_000L
        val source = env.resolver.resolveCatchup(replay.id, start, start + 60_000)
        assertTrue(source.url.startsWith("https://example.invalid/replay.m3u8?utc=1699995600&lutc="))
        val error = runCatching { env.resolver.resolveCatchup(plain.id, start, start + 60_000) }.exceptionOrNull()
        assertEquals(PlaybackResolutionError.CATCHUP_UNAVAILABLE, (error as PlaybackResolutionException).error)
    }

    private companion object {
        /** 2023-11-14 22:13:20 UTC. */
        const val NOW = 1_700_000_000_000L
        const val HOUR = 3_600_000L
        const val PLAYLIST = "https://example.invalid/playlist.m3u"
        const val GUIDE = "https://example.invalid/guide.xml"
        const val CUSTOM_GUIDE = "https://example.invalid/custom.xml.gz"
        const val EXTRA_GUIDE = "https://example.invalid/extra.xml"

        val PLAYLIST_TEXT = """
            #EXTM3U url-tvg="$GUIDE"
            #EXTINF:-1 tvg-id="news.syn" group-title="News",Synthetic News
            https://example.invalid/live/news.m3u8
            #EXTINF:-1,Synthetic Sport
            https://example.invalid/live/sport.m3u8
            #EXTINF:-1 group-title="Films",Synthetic Movie
            https://example.invalid/movie/u/p/10.mkv
            #EXTINF:-1 group-title="Shows",Synthetic Show S01E02 - Second
            https://example.invalid/series/u/p/12.mkv
            #EXTINF:-1 group-title="Shows",Synthetic Show S01E01 - Pilot
            https://example.invalid/series/u/p/11.mkv
        """.trimIndent()

        val GUIDE_TEXT = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="NEWS.SYN"><display-name>Synthetic News HD</display-name></channel>
              <channel id="sport.x"><display-name>Synthetic Sport</display-name></channel>
              <programme channel="NEWS.SYN" start="20231114220000 +0000" stop="20231114230000 +0000"><title>Evening News</title></programme>
              <programme channel="NEWS.SYN" start="20231115000000 +0100" stop="20231115010000 +0100"><title>Late Show</title></programme>
              <programme channel="sport.x" start="20231114210000 +0000" stop="20231115000000 +0000"><title>Match</title></programme>
              <programme channel="sport.x" start="20231001000000 +0000" stop="20231001010000 +0000"><title>Old</title></programme>
            </tv>
        """.trimIndent()
    }
}
