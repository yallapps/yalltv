package com.yallapps.yalltv.core.data

import android.content.Context
import androidx.paging.testing.asSnapshot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.data.repository.DefaultPlaybackResolver
import com.yallapps.yalltv.core.data.repository.OfflineLiveRepository
import com.yallapps.yalltv.core.data.repository.OfflineSourceRepository
import com.yallapps.yalltv.core.data.sync.CountingInputStream
import com.yallapps.yalltv.core.data.sync.DefaultSourceSyncManager
import com.yallapps.yalltv.core.data.sync.ImportFailure
import com.yallapps.yalltv.core.data.sync.LocalFileAccess
import com.yallapps.yalltv.core.data.sync.PlaylistFetcher
import com.yallapps.yalltv.core.data.sync.PlaylistStream
import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.YallTvDatabase
import com.yallapps.yalltv.core.testing.FakeCredentialRepository
import com.yallapps.yalltv.core.testing.FakeParentalRepository
import com.yallapps.yalltv.domain.model.PlaybackResolutionError
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.domain.model.AddSourceError
import com.yallapps.yalltv.domain.model.AddSourceRequest
import com.yallapps.yalltv.domain.model.AddSourceResult
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.ImportReport
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.StreamFormat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** End-to-end import pipeline on a real (in-memory) Room database with synthetic sources only. */
@RunWith(RobolectricTestRunner::class)
class SourceImportTest {

    private lateinit var database: YallTvDatabase
    private lateinit var server: MockWebServer
    private val playlists = mutableMapOf<String, String>()
    private var blockingGate: CompletableDeferred<Unit>? = null
    private val credentials = FakeCredentialRepository()

    private val fetcher = object : PlaylistFetcher {
        override suspend fun openUrl(url: String): PlaylistStream {
            blockingGate?.await()
            val text = playlists[url] ?: throw ImportFailure(ImportError.NOT_FOUND)
            return PlaylistStream(CountingInputStream(text.byteInputStream(), Long.MAX_VALUE), text.length.toLong())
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
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        database.close()
        server.shutdown()
    }

    private class Env(val sources: OfflineSourceRepository, val sync: DefaultSourceSyncManager, val live: OfflineLiveRepository, val resolver: DefaultPlaybackResolver)

    private fun TestScope.env(): Env {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val clock = Clock { 1_000 }
        val xtream = XtreamClient(OkHttpClient(), dispatcher)
        val sync = DefaultSourceSyncManager(
            scope = backgroundScope,
            ioDispatcher = dispatcher,
            transaction = TransactionRunner(database),
            sourceDao = database.sourceDao(),
            liveDao = database.liveDao(),
            vodDao = database.vodDao(),
            epgDao = database.epgDao(),
            playlistFetcher = fetcher,
            xtreamClient = xtream,
            credentialRepository = credentials,
            clock = clock,
            personalizationDao = database.personalizationDao(),
        )
        val sources = OfflineSourceRepository(
            sourceDao = database.sourceDao(),
            credentialRepository = credentials,
            syncManager = sync,
            xtreamClient = xtream,
            localFileAccess = noFileAccess,
            clock = clock,
        )
        return Env(sources, sync, OfflineLiveRepository(database.liveDao(), clock), DefaultPlaybackResolver(database.liveDao(), database.sourceDao(), credentials, xtream, database.vodDao(), FakeParentalRepository()))
    }

    private suspend fun Env.awaitEnd(sourceId: Long): ImportState =
        sync.observe().first { val s = it[sourceId]; s is ImportState.Succeeded || s is ImportState.Failed || s is ImportState.Cancelled }[sourceId]!!

    private fun playlist(vararg channels: Pair<String, String>) = buildString {
        appendLine("#EXTM3U url-tvg=\"https://example.invalid/epg.xml\"")
        channels.forEach { (name, group) ->
            appendLine("#EXTINF:-1 tvg-id=\"$name.id\" group-title=\"$group\",$name")
            appendLine("https://example.invalid/live/$name.m3u8")
        }
    }

    @Test
    fun m3uImportReportsDiagnosticsAndExposesChannels() = runTest {
        val env = env()
        playlists[URL] = playlist("News1" to "News", "News2" to "News", "Sport1" to "Sports") +
            "#EXTINF:-1 group-title=\"News\",News1 again\nhttps://example.invalid/live/News1.m3u8\n" + // duplicate URL
            "#EXTINF:-1,Movie\nhttps://example.invalid/movie/u/p/1.mkv\n" + // VOD kept for later phases
            "#EXTINF:-1,Broken\nrtmp://example.invalid/x\n" // invalid

        val id = (env.sources.add(AddSourceRequest.M3uUrl("My playlist", URL)) as AddSourceResult.Added).sourceId
        val report = (env.awaitEnd(id) as ImportState.Succeeded).report

        assertEquals(ImportReport(liveChannels = 3, vodEntries = 1, categories = 2, duplicates = 1, invalidEntries = 1, warnings = 0, durationMillis = 0), report)
        val categories = env.live.observeCategories().first()
        assertEquals(listOf("News" to 2, "Sports" to 1), categories.map { it.name to it.channelCount })
        val all = env.live.pagedChannels(ChannelFilter.All).asSnapshot()
        assertEquals(listOf("News1", "News2", "Sport1"), all.map { it.name })

        val source = env.sources.observeSources().first().single()
        assertEquals("https://example.invalid/epg.xml", source.epgUrl)
        assertEquals(1_000L, source.lastSyncAtEpochMillis)
        assertNull(source.lastSyncError)

        val playback = env.resolver.resolve(all.first().id)
        assertEquals("https://example.invalid/live/News1.m3u8", playback.url)
        assertEquals(StreamFormat.HLS, playback.format)
    }

    @Test
    fun failedRefreshKeepsPreviousContentAndRecordsError() = runTest {
        val env = env()
        playlists[URL] = playlist("A" to "G", "B" to "G")
        val id = (env.sources.add(AddSourceRequest.M3uUrl("P", URL)) as AddSourceResult.Added).sourceId
        env.awaitEnd(id)

        playlists[URL] = "<html>login page</html>"
        env.sync.refresh(id)
        assertEquals(ImportState.Failed(ImportError.NOT_A_PLAYLIST), env.awaitEnd(id))

        assertEquals(2, env.live.channelIds(ChannelFilter.All).size)
        assertEquals(ImportError.NOT_A_PLAYLIST, env.sources.observeSources().first().single().lastSyncError)
    }

    @Test
    fun reimportReplacesContentAtomicallyAndKeepsFavorites() = runTest {
        val env = env()
        playlists[URL] = playlist("A" to "G", "B" to "G")
        val id = (env.sources.add(AddSourceRequest.M3uUrl("P", URL)) as AddSourceResult.Added).sourceId
        env.awaitEnd(id)
        val b = env.live.pagedChannels(ChannelFilter.All).asSnapshot().first { it.name == "B" }
        env.live.setFavorite(b.id, true)
        env.live.markWatched(b.id)

        playlists[URL] = playlist("B" to "G2", "C" to "G2")
        env.sync.refresh(id)
        env.awaitEnd(id)

        assertEquals(listOf("B", "C"), env.live.pagedChannels(ChannelFilter.All).asSnapshot().map { it.name })
        val favorites = env.live.pagedChannels(ChannelFilter.Favorites).asSnapshot()
        assertEquals(listOf("B"), favorites.map { it.name })
        assertTrue(favorites.single().isFavorite)
        assertEquals(listOf("B"), env.live.observeRecent(10).first().map { it.name })
        assertEquals(listOf("G2"), env.live.observeCategories().first().map { it.name })
    }

    @Test
    fun categoriesHiddenEverywhereAreNotImportedUntilShownAgain() = runTest {
        val env = env()
        val personalization = com.yallapps.yalltv.core.data.repository.OfflinePersonalizationRepository(
            database.personalizationDao(),
            TransactionRunner(database),
            syncManager = { env.sync },
        )
        playlists[URL] = playlist("A" to "Keep", "B" to "Skip", "C" to "Skip")
        val id = (env.sources.add(AddSourceRequest.M3uUrl("P", URL)) as AddSourceResult.Added).sourceId
        env.awaitEnd(id)
        val skip = personalization.observeCategories(com.yallapps.yalltv.domain.model.CatalogueKind.LIVE).first().first { it.name == "Skip" }
        personalization.setCategoryHidden(skip.id, true)

        env.sync.refresh(id)
        env.awaitEnd(id)
        assertEquals(listOf("A"), env.live.pagedChannels(ChannelFilter.All).asSnapshot().map { it.name })
        // The category stays in the editor, marked as not loaded, so it can be shown again.
        val hidden = personalization.observeCategories(com.yallapps.yalltv.domain.model.CatalogueKind.LIVE).first().first { it.name == "Skip" }
        assertTrue(hidden.hidden)
        assertFalse(hidden.loaded)

        personalization.setCategoryHidden(hidden.id, false) // reloads the source
        env.awaitEnd(id)
        assertEquals(listOf("A", "B", "C"), env.live.pagedChannels(ChannelFilter.All).asSnapshot().map { it.name })
    }

    @Test
    fun cancelledImportLeavesNoPartialContent() = runTest {
        val env = env()
        playlists[URL] = playlist("A" to "G")
        blockingGate = CompletableDeferred()
        val id = (env.sources.add(AddSourceRequest.M3uUrl("P", URL)) as AddSourceResult.Added).sourceId

        env.sync.cancel(id)
        assertEquals(ImportState.Cancelled, env.awaitEnd(id))
        assertTrue(env.live.channelIds(ChannelFilter.All).isEmpty())
    }

    @Test
    fun searchIsAccentAndCaseInsensitive() = runTest {
        val env = env()
        playlists[URL] = playlist("Télé_Info" to "Actualités", "Sport" to "Sports")
        val id = (env.sources.add(AddSourceRequest.M3uUrl("P", URL)) as AddSourceResult.Added).sourceId
        env.awaitEnd(id)

        val results = env.live.search("tele_", 20).first()
        assertEquals(listOf("Télé_Info"), results.channels.map { it.name })
        assertEquals(listOf("Actualités"), env.live.search("ACTU", 20).first().categories.map { it.name })
        assertTrue(env.live.search("t", 20).first().isEmpty) // too short
    }

    @Test
    fun addValidatesInputWithoutSourceLimit() = runTest {
        val env = env()
        assertEquals(AddSourceResult.Invalid(AddSourceError.NAME_REQUIRED), env.sources.add(AddSourceRequest.M3uUrl(" ", URL)))
        assertEquals(AddSourceResult.Invalid(AddSourceError.UNSUPPORTED_URL), env.sources.add(AddSourceRequest.M3uUrl("X", "file:///sdcard/a.m3u")))
        assertEquals(AddSourceResult.Invalid(AddSourceError.INVALID_URL), env.sources.add(AddSourceRequest.M3uUrl("X", "not a url")))
        assertEquals(AddSourceResult.Invalid(AddSourceError.INVALID_SERVER), env.sources.add(AddSourceRequest.Xtream("X", "", "u", "p")))
        assertEquals(AddSourceResult.Invalid(AddSourceError.CREDENTIALS_REQUIRED), env.sources.add(AddSourceRequest.Xtream("X", "example.invalid", "u", "")))

        // No source limit.
        playlists[URL] = playlist("A" to "G")
        assertTrue(env.sources.add(AddSourceRequest.M3uUrl("First", URL)) is AddSourceResult.Added)
        assertTrue(env.sources.add(AddSourceRequest.M3uUrl("Second", URL)) is AddSourceResult.Added)
    }

    @Test
    fun xtreamSourceStoresCredentialsEncryptedAndBuildsUrlsAtPlayTime() = runTest {
        val env = env()
        val auth = """{"user_info":{"auth":1,"status":"Active","exp_date":"2000000000","allowed_output_formats":["m3u8"]}}"""
        server.enqueue(MockResponse().setBody(auth)) // validation on add
        server.enqueue(MockResponse().setBody(auth)) // import
        server.enqueue(MockResponse().setBody("""[{"category_id":"5","category_name":"News"}]"""))
        server.enqueue(MockResponse().setBody("""[{"stream_id":77,"name":"Synthetic News","category_id":"5","num":1}]"""))
        repeat(4) { server.enqueue(MockResponse().setBody("[]")) } // no VOD or series on this panel

        val serverUrl = server.url("/").toString()
        val id = (env.sources.add(AddSourceRequest.Xtream("Provider", serverUrl, "synthetic-user", "synthetic-pass")) as AddSourceResult.Added).sourceId
        assertTrue(env.awaitEnd(id) is ImportState.Succeeded)

        val source = env.sources.observeSources().first().single()
        assertFalse(source.location.contains("synthetic-pass"))
        assertEquals(2_000_000_000_000L, source.accountExpiresAtEpochMillis)
        assertEquals("synthetic-pass", credentials.entries.values.single().password)

        val channel = env.live.pagedChannels(ChannelFilter.All).asSnapshot().single()
        val playback = env.resolver.resolve(channel.id)
        assertTrue(playback.url.endsWith("/live/synthetic-user/synthetic-pass/77.m3u8"))
        assertEquals(StreamFormat.HLS, playback.format)
        assertFalse(playback.toString().contains("synthetic-pass"))

        env.sources.delete(id)
        assertTrue(credentials.entries.isEmpty())
        assertTrue(env.live.channelIds(ChannelFilter.All).isEmpty())
    }

    @Test
    fun xtreamWrongPasswordIsRejectedBeforeSaving() = runTest {
        val env = env()
        server.enqueue(MockResponse().setBody("""{"user_info":{"auth":0}}"""))
        val result = env.sources.add(AddSourceRequest.Xtream("P", server.url("/").toString(), "u", "wrong"))
        assertEquals(AddSourceResult.Invalid(AddSourceError.AUTHENTICATION_FAILED), result)
        assertEquals(0, env.sources.count())
        assertTrue(credentials.entries.isEmpty())
    }

    private companion object {
        const val URL = "https://example.invalid/playlist.m3u"
    }
}
