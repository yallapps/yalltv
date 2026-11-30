package com.yallapps.yalltv.core.data.sync

import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.core.data.repository.withCatchup
import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.dao.EpgDao
import com.yallapps.yalltv.core.database.dao.LiveDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.dao.PersonalizationDao
import com.yallapps.yalltv.core.database.dao.VodDao
import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.core.database.entity.EpisodeEntity
import com.yallapps.yalltv.core.database.entity.LiveCategoryEntity
import com.yallapps.yalltv.core.database.entity.MovieEntity
import com.yallapps.yalltv.core.database.entity.SeriesEntity
import com.yallapps.yalltv.core.database.entity.SourceEntity
import com.yallapps.yalltv.data.playlist.EpisodeNames
import com.yallapps.yalltv.data.playlist.M3uContentKind
import com.yallapps.yalltv.data.playlist.M3uEntry
import com.yallapps.yalltv.data.playlist.M3uParser
import com.yallapps.yalltv.data.jellyfin.JellyfinClient
import com.yallapps.yalltv.data.smb.SmbBrowser
import com.yallapps.yalltv.data.smb.SmbCredentials
import com.yallapps.yalltv.data.smb.SmbException
import com.yallapps.yalltv.data.jellyfin.JellyfinException
import com.yallapps.yalltv.data.jellyfin.JellyfinItem
import com.yallapps.yalltv.data.stalker.StalkerClient
import com.yallapps.yalltv.data.stalker.StalkerCredentials
import com.yallapps.yalltv.data.stalker.StalkerErrorKind
import com.yallapps.yalltv.data.stalker.StalkerException
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.data.xtream.XtreamCredentials
import com.yallapps.yalltv.data.xtream.XtreamErrorKind
import com.yallapps.yalltv.data.xtream.XtreamException
import com.yallapps.yalltv.domain.model.AdultContent
import com.yallapps.yalltv.domain.model.ChannelMatchKey
import com.yallapps.yalltv.domain.model.ImportReportCodec
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.ImportReport
import com.yallapps.yalltv.domain.model.ImportStage
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.SearchText
import com.yallapps.yalltv.domain.model.SourceType
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.SourceSyncManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Imports sources in the application scope (survives screen changes), one job per source.
 *
 * Imports are atomic from the user's point of view: live channels, movies and series are written to
 * generation N+1 while generation N stays visible; only a successful import switches the source to
 * N+1 in a single transaction. Failures and cancellations discard the partial generation and keep
 * the old content. Favorites, history and resume points use stable keys, so they survive.
 */
@Singleton
class DefaultSourceSyncManager @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    @Dispatcher(YallDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    private val transaction: TransactionRunner,
    private val sourceDao: SourceDao,
    private val liveDao: LiveDao,
    private val vodDao: VodDao,
    private val epgDao: EpgDao,
    private val playlistFetcher: PlaylistFetcher,
    private val xtreamClient: XtreamClient,
    private val credentialRepository: CredentialRepository,
    private val clock: Clock,
    /** Lazy to keep construction acyclic; null in tests that do not exercise the guide. */
    private val epgSync: Provider<DefaultEpgSyncManager>? = null,
    /** Categories hidden in every profile are skipped; null in tests that do not exercise it. */
    private val personalizationDao: PersonalizationDao? = null,
    /** Null in tests that do not import Stalker portals. */
    private val stalkerClient: StalkerClient? = null,
    /** Null in tests that do not import media servers. */
    private val jellyfinClient: JellyfinClient? = null,
    /** Null in tests that do not import shares. */
    private val smbBrowser: SmbBrowser? = null,
) : SourceSyncManager {

    private val states = MutableStateFlow<Map<Long, ImportState>>(emptyMap())
    private val jobs = ConcurrentHashMap<Long, Job>()
    private val parser = M3uParser()

    val currentStates: StateFlow<Map<Long, ImportState>> get() = states

    override fun observe(): Flow<Map<Long, ImportState>> = states

    override fun refresh(sourceId: Long) {
        // Busy only while an import is really running: a job that already published its final state
        // (Succeeded / Failed) may still be winding down, and a refresh requested then must not be lost.
        if (jobs[sourceId]?.isActive == true && states.value[sourceId] is ImportState.Running) return
        setState(sourceId, ImportState.Running(ImportStage.CONNECTING, 0, 0, null))
        val job = scope.launch(ioDispatcher) { runImport(sourceId) }
        // A job cancelled before it ever ran never reaches runImport's handlers: settle its state here.
        job.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                states.update { map -> if (map[sourceId] is ImportState.Running) map + (sourceId to ImportState.Cancelled) else map }
            }
        }
        jobs[sourceId] = job
    }

    override fun cancel(sourceId: Long) {
        jobs.remove(sourceId)?.cancel()
    }

    /** Clears state for a deleted source. */
    fun forget(sourceId: Long) {
        cancel(sourceId)
        states.update { it - sourceId }
    }

    private fun setState(sourceId: Long, state: ImportState) = states.update { it + (sourceId to state) }

    private suspend fun runImport(sourceId: Long) {
        var generation: Int? = null
        val started = clock.nowEpochMillis()
        try {
            val source = sourceDao.get(sourceId) ?: return states.update { it - sourceId }
            val newGeneration = source.activeGeneration + 1
            generation = newGeneration
            discardGeneration(sourceId, newGeneration) // leftovers of an import killed with the process
            val outcome = when (SourceType.entries.firstOrNull { it.name == source.type }) {
                SourceType.M3U_URL -> importM3u(source, newGeneration) { playlistFetcher.openUrl(source.location) }
                SourceType.M3U_FILE -> importM3u(source, newGeneration) { playlistFetcher.openFile(source.location) }
                SourceType.XTREAM -> importXtream(source, newGeneration)
                SourceType.STALKER -> importStalker(source, newGeneration)
                SourceType.JELLYFIN -> importJellyfin(source, newGeneration)
                SourceType.SMB -> importShare(source, newGeneration)
                null -> throw ImportFailure(ImportError.UNKNOWN)
            }
            setState(sourceId, ImportState.Running(ImportStage.SAVING, outcome.counters.processed, 0, null))
            val report = outcome.counters.toReport(clock.nowEpochMillis() - started)
            transaction {
                sourceDao.setReport(sourceId, ImportReportCodec.encode(report))
                sourceDao.activateGeneration(sourceId, newGeneration, clock.nowEpochMillis(), outcome.epgUrl, outcome.accountExpiresAt)
                liveDao.deleteChannelsExcept(sourceId, newGeneration)
                liveDao.deleteCategoriesExcept(sourceId, newGeneration)
                vodDao.deleteMoviesExcept(sourceId, newGeneration)
                vodDao.deleteSeriesExcept(sourceId, newGeneration)
                // Keep the existing guide attached to the new channel rows.
                epgDao.matchChannels(sourceId, source.epgGeneration, newGeneration)
            }
            setState(sourceId, ImportState.Succeeded(report))
            epgSync?.get()?.refreshIfStale(sourceId)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                generation?.let { discardGeneration(sourceId, it) }
                setState(sourceId, ImportState.Cancelled)
            }
            throw e
        } catch (e: ImportFailure) {
            fail(sourceId, generation, e.error)
        } catch (e: PlaylistTooLargeException) {
            fail(sourceId, generation, ImportError.TOO_LARGE)
        } catch (e: IOException) {
            fail(sourceId, generation, ImportError.NETWORK)
        } catch (e: android.database.SQLException) {
            fail(sourceId, generation, ImportError.STORAGE)
        } finally {
            currentCoroutineContext()[Job]?.let { jobs.remove(sourceId, it) }
        }
    }

    private suspend fun fail(sourceId: Long, generation: Int?, error: ImportError) = withContext(NonCancellable) {
        generation?.let { discardGeneration(sourceId, it) }
        sourceDao.setSyncError(sourceId, error.name)
        setState(sourceId, ImportState.Failed(error))
    }

    private suspend fun discardGeneration(sourceId: Long, generation: Int) {
        liveDao.deleteChannelsOf(sourceId, generation)
        liveDao.deleteCategoriesOf(sourceId, generation)
        vodDao.deleteMoviesOf(sourceId, generation)
        vodDao.deleteSeriesOf(sourceId, generation)
    }

    // ---- M3U ----------------------------------------------------------------------------------

    private suspend fun importM3u(source: SourceEntity, generation: Int, open: suspend () -> PlaylistStream): Outcome {
        val counters = Counters()
        val writers = Writers(source.id, generation, counters, skippedKeys(source.id))
        open().use { stream ->
            setState(source.id, ImportState.Running(ImportStage.DOWNLOADING, 0, 0, stream.totalBytes))
            val summary = parser.parse(stream.reader, onIssue = { counters.warnings++ }) { entry ->
                writers.addM3u(entry)
                if (counters.processed % PROGRESS_EVERY == 0) {
                    setState(source.id, ImportState.Running(ImportStage.DOWNLOADING, counters.processed, stream.bytesRead, stream.totalBytes))
                }
            }
            writers.flush()
            counters.invalid = summary.invalidEntries
            counters.warnings -= summary.invalidEntries // invalid entries are reported separately
            if (summary.entries == 0) {
                throw ImportFailure(if (summary.header == null) ImportError.NOT_A_PLAYLIST else ImportError.EMPTY_PLAYLIST)
            }
            return Outcome(counters, epgUrl = summary.header?.epgUrls?.firstOrNull(), accountExpiresAt = null)
        }
    }

    // ---- Xtream -------------------------------------------------------------------------------

    private suspend fun importXtream(source: SourceEntity, generation: Int): Outcome {
        val ref = source.credentialRef ?: throw ImportFailure(ImportError.MISSING_CREDENTIALS)
        val secret = credentialRepository.get(ref) ?: throw ImportFailure(ImportError.MISSING_CREDENTIALS)
        val credentials = XtreamCredentials(source.location, secret.username, secret.password)
        val counters = Counters()
        val writers = Writers(source.id, generation, counters, skippedKeys(source.id))
        try {
            val account = xtreamClient.authenticate(credentials)
            setState(source.id, ImportState.Running(ImportStage.DOWNLOADING, 0, 0, null))
            val liveCategories = writers.categories("LIVE", xtreamClient.liveCategories(credentials).map { it.id to it.name })
            val extension = account.preferredLiveExtension
            xtreamClient.forEachLiveStream(credentials, onSkipped = { counters.invalid++ }) { stream ->
                writers.addChannel(
                    ChannelEntity(
                        sourceId = source.id,
                        generation = generation,
                        categoryId = stream.categoryId?.let(liveCategories::get),
                        stableKey = "xtream:${stream.streamId}",
                        kind = M3uContentKind.LIVE.name,
                        name = stream.name,
                        normalizedName = SearchText.normalize(stream.name),
                        matchKey = ChannelMatchKey.of(stream.name),
                        logoUrl = stream.iconUrl,
                        tvgId = stream.epgChannelId,
                        tvgName = null,
                        number = stream.number,
                        streamUrl = null,
                        xtreamStreamId = stream.streamId,
                        containerExtension = extension,
                        userAgent = null,
                        referrer = null,
                        position = counters.processed,
                        catchupType = if (stream.archiveDays > 0) com.yallapps.yalltv.domain.model.CatchupType.XTREAM.name else null,
                        catchupDays = stream.archiveDays,
                    ),
                )
                progress(source.id, counters)
            }
            // VOD and series are optional: some panels disable them. Failures there do not fail the import.
            optionalPart(counters) {
                val categories = writers.categories("MOVIE", xtreamClient.vodCategories(credentials).map { it.id to it.name })
                xtreamClient.forEachVodStream(credentials, onSkipped = { counters.invalid++ }) { movie ->
                    writers.addMovie(
                        MovieEntity(
                            sourceId = source.id, generation = generation, categoryId = movie.categoryId?.let(categories::get),
                            stableKey = "xtream-vod:${movie.streamId}", name = movie.name, normalizedName = SearchText.normalize(movie.name),
                            posterUrl = movie.posterUrl, plot = null, year = null, rating = movie.rating, durationSeconds = null,
                            streamUrl = null, xtreamStreamId = movie.streamId, containerExtension = movie.containerExtension,
                            userAgent = null, referrer = null, detailsLoaded = false, position = counters.processed,
                        ),
                    )
                    progress(source.id, counters)
                }
            }
            optionalPart(counters) {
                val categories = writers.categories("SERIES", xtreamClient.seriesCategories(credentials).map { it.id to it.name })
                xtreamClient.forEachSeries(credentials, onSkipped = { counters.invalid++ }) { series ->
                    writers.addSeries(
                        SeriesEntity(
                            sourceId = source.id, generation = generation, categoryId = series.categoryId?.let(categories::get),
                            stableKey = "xtream-series:${series.seriesId}", name = series.name, normalizedName = SearchText.normalize(series.name),
                            posterUrl = series.posterUrl, plot = series.plot, year = series.year, rating = series.rating,
                            xtreamSeriesId = series.seriesId, episodesLoadedAt = null, position = counters.processed,
                        ),
                    )
                    progress(source.id, counters)
                }
            }
            writers.flush()
            if (counters.processed == 0) throw ImportFailure(ImportError.EMPTY_PLAYLIST)
            return Outcome(counters, epgUrl = null, accountExpiresAt = account.expiresAtEpochMillis)
        } catch (e: XtreamException) {
            throw ImportFailure(e.kind.toImportError(), e)
        }
    }

    /** Live channels of a Stalker portal; the play command is kept and exchanged for a URL at play time. */
    private suspend fun importStalker(source: SourceEntity, generation: Int): Outcome {
        val client = stalkerClient ?: throw ImportFailure(ImportError.UNKNOWN)
        val ref = source.credentialRef ?: throw ImportFailure(ImportError.MISSING_CREDENTIALS)
        val secret = credentialRepository.get(ref) ?: throw ImportFailure(ImportError.MISSING_CREDENTIALS)
        val credentials = StalkerCredentials(source.location, secret.username)
        val counters = Counters()
        val writers = Writers(source.id, generation, counters, skippedKeys(source.id))
        try {
            val account = client.authenticate(credentials)
            setState(source.id, ImportState.Running(ImportStage.DOWNLOADING, 0, 0, null))
            val genres = writers.categories("LIVE", client.genres(credentials).map { it.id to it.title })
            client.channels(credentials).forEach { channel ->
                writers.addChannel(
                    ChannelEntity(
                        sourceId = source.id,
                        generation = generation,
                        categoryId = channel.genreId?.let(genres::get),
                        stableKey = "stalker:${channel.id}",
                        kind = M3uContentKind.LIVE.name,
                        name = channel.name,
                        normalizedName = SearchText.normalize(channel.name),
                        matchKey = ChannelMatchKey.of(channel.name),
                        logoUrl = channel.logoUrl,
                        tvgId = channel.xmltvId,
                        tvgName = null,
                        number = channel.number,
                        streamUrl = STALKER_CMD_PREFIX + channel.cmd,
                        xtreamStreamId = null,
                        containerExtension = null,
                        userAgent = null,
                        referrer = null,
                        position = counters.processed,
                    ),
                )
                progress(source.id, counters)
            }
            writers.flush()
            if (counters.processed == 0) throw ImportFailure(ImportError.EMPTY_PLAYLIST)
            return Outcome(counters, epgUrl = null, accountExpiresAt = account.expiresAtEpochMillis)
        } catch (e: StalkerException) {
            throw ImportFailure(e.kind.toImportError(), e)
        }
    }

    /**
     * Movies, series and episodes of a Jellyfin / Emby server, one category per library. The server's watch state becomes
     * the active profile's resume points, so "Continue watching" matches the server.
     */
    private suspend fun importJellyfin(source: SourceEntity, generation: Int): Outcome {
        val client = jellyfinClient ?: throw ImportFailure(ImportError.UNKNOWN)
        val ref = source.credentialRef ?: throw ImportFailure(ImportError.MISSING_CREDENTIALS)
        val session = credentialRepository.get(ref)?.toJellyfinSession(source.location) ?: throw ImportFailure(ImportError.MISSING_CREDENTIALS)
        val counters = Counters()
        val writers = Writers(source.id, generation, counters, skippedKeys(source.id))
        val now = clock.nowEpochMillis()
        try {
            setState(source.id, ImportState.Running(ImportStage.DOWNLOADING, 0, 0, null))
            val libraries = client.libraries(session).filter { it.collectionType in setOf(null, "movies", "tvshows", "mixed", "homevideos") }
            for (library in libraries) {
                val hasMovies = library.collectionType != "tvshows"
                val hasSeries = library.collectionType == null || library.collectionType == "tvshows" || library.collectionType == "mixed"
                if (hasMovies) {
                    val category = writers.categories("MOVIE", listOf(library.id to library.name))[library.id]
                    client.forEachItem(session, library.id, "Movie") { item ->
                        val key = JELLYFIN_MOVIE_KEY + item.id
                        writers.addMovie(
                            MovieEntity(
                                sourceId = source.id, generation = generation, categoryId = category, stableKey = key,
                                name = item.name, normalizedName = SearchText.normalize(item.name), posterUrl = item.imageUrl,
                                plot = item.overview, year = item.year, rating = item.rating,
                                durationSeconds = item.runTimeTicks?.let { it / JellyfinClient.TICKS_PER_MILLI / 1000 },
                                streamUrl = JELLYFIN_ITEM_PREFIX + item.id, xtreamStreamId = null, containerExtension = null,
                                userAgent = null, referrer = null, detailsLoaded = true, position = counters.processed,
                            ),
                        )
                        syncServerProgress(source.id, "MOVIE", key, item, now)
                        progress(source.id, counters)
                    }
                }
                if (hasSeries) {
                    val category = writers.categories("SERIES", listOf(library.id to library.name))[library.id]
                    val seriesIds = HashMap<String, Long>()
                    client.forEachItem(session, library.id, "Series") { item ->
                        val key = JELLYFIN_SERIES_KEY + item.id
                        val inserted = vodDao.insertSeries(
                            SeriesEntity(
                                sourceId = source.id, generation = generation, categoryId = category, stableKey = key,
                                name = item.name, normalizedName = SearchText.normalize(item.name), posterUrl = item.imageUrl,
                                plot = item.overview, year = item.year, rating = item.rating, xtreamSeriesId = null,
                                episodesLoadedAt = now, position = counters.processed,
                            ),
                        )
                        counters.processed++
                        if (inserted == -1L) counters.duplicates++ else {
                            counters.vod++
                            seriesIds[item.id] = inserted
                        }
                        progress(source.id, counters)
                    }
                    val episodes = ArrayList<EpisodeEntity>(BATCH_SIZE)
                    client.forEachItem(session, library.id, "Episode") { item ->
                        val seriesId = item.seriesId?.let(seriesIds::get) ?: return@forEachItem
                        val key = JELLYFIN_EPISODE_KEY + item.id
                        episodes += EpisodeEntity(
                            seriesId = seriesId, sourceId = source.id, stableKey = key, season = item.season ?: 0, episode = item.episode ?: 0,
                            title = item.name, plot = item.overview, durationSeconds = item.runTimeTicks?.let { it / JellyfinClient.TICKS_PER_MILLI / 1000 },
                            imageUrl = item.imageUrl, streamUrl = JELLYFIN_ITEM_PREFIX + item.id, xtreamEpisodeId = null,
                            containerExtension = null, userAgent = null, referrer = null,
                        )
                        counters.processed++
                        syncServerProgress(source.id, "EPISODE", key, item, now)
                        if (episodes.size >= BATCH_SIZE) {
                            vodDao.insertEpisodes(episodes).forEach { if (it == -1L) counters.duplicates++ else counters.vod++ }
                            episodes.clear()
                        }
                        progress(source.id, counters)
                    }
                    if (episodes.isNotEmpty()) vodDao.insertEpisodes(episodes).forEach { if (it == -1L) counters.duplicates++ else counters.vod++ }
                }
            }
            writers.flush()
            if (counters.processed == 0) throw ImportFailure(ImportError.EMPTY_PLAYLIST)
            return Outcome(counters, epgUrl = null, accountExpiresAt = null)
        } catch (e: JellyfinException) {
            throw ImportFailure(e.kind.toImportError(), e)
        }
    }

    /**
     * Video files of an SMB share: "Show S01E02" names become series episodes, the others movies (title and year read from
     * the file name); each folder is a category.
     */
    private suspend fun importShare(source: SourceEntity, generation: Int): Outcome {
        val browser = smbBrowser ?: throw ImportFailure(ImportError.UNKNOWN)
        val secret = source.credentialRef?.let { credentialRepository.get(it) }
        val credentials = SmbCredentials(source.location, secret?.username.orEmpty(), secret?.password.orEmpty())
        val counters = Counters()
        val writers = Writers(source.id, generation, counters, skippedKeys(source.id))
        val now = clock.nowEpochMillis()
        try {
            setState(source.id, ImportState.Running(ImportStage.DOWNLOADING, 0, 0, null))
            val files = browser.videos(credentials)
            val seriesIds = HashMap<String, Long>()
            val episodes = ArrayList<EpisodeEntity>(BATCH_SIZE)
            for (file in files) {
                val fileName = file.path.substringAfterLast('/')
                val folder = file.folder
                val parsed = EpisodeNames.parse(fileName.substringBeforeLast('.').replace('.', ' ').replace('_', ' '))
                if (parsed != null) {
                    val category = folder?.let { writers.categories("SERIES", listOf(it to it))[it] }
                    val seriesKey = "smb-series:" + SearchText.normalize(parsed.seriesName)
                    val seriesId = seriesIds[seriesKey] ?: run {
                        val inserted = vodDao.insertSeries(
                            SeriesEntity(
                                sourceId = source.id, generation = generation, categoryId = category, stableKey = seriesKey,
                                name = parsed.seriesName, normalizedName = SearchText.normalize(parsed.seriesName), posterUrl = null,
                                plot = null, year = null, rating = null, xtreamSeriesId = null, episodesLoadedAt = now, position = counters.processed,
                            ),
                        )
                        val id = if (inserted == -1L) vodDao.seriesId(source.id, generation, seriesKey) else inserted.also { counters.vod++ }
                        id?.also { seriesIds[seriesKey] = it }
                    } ?: continue
                    episodes += EpisodeEntity(
                        seriesId = seriesId, sourceId = source.id, stableKey = SMB_KEY + file.path, season = parsed.season,
                        episode = parsed.episode, title = parsed.title ?: fileName.substringBeforeLast('.'), plot = null, durationSeconds = null,
                        imageUrl = null, streamUrl = SMB_FILE_PREFIX + file.path, xtreamEpisodeId = null, containerExtension = null,
                        userAgent = null, referrer = null,
                    )
                    counters.processed++
                    if (episodes.size >= BATCH_SIZE) {
                        vodDao.insertEpisodes(episodes).forEach { if (it == -1L) counters.duplicates++ else counters.vod++ }
                        episodes.clear()
                    }
                } else {
                    val category = folder?.let { writers.categories("MOVIE", listOf(it to it))[it] }
                    val (title, year) = titleAndYear(fileName)
                    writers.addMovie(
                        MovieEntity(
                            sourceId = source.id, generation = generation, categoryId = category, stableKey = SMB_KEY + file.path,
                            name = title, normalizedName = SearchText.normalize(title), posterUrl = null, plot = null, year = year,
                            rating = null, durationSeconds = null, streamUrl = SMB_FILE_PREFIX + file.path, xtreamStreamId = null,
                            containerExtension = null, userAgent = null, referrer = null, detailsLoaded = true, position = counters.processed,
                        ),
                    )
                }
                progress(source.id, counters)
            }
            if (episodes.isNotEmpty()) vodDao.insertEpisodes(episodes).forEach { if (it == -1L) counters.duplicates++ else counters.vod++ }
            writers.flush()
            if (counters.processed == 0) throw ImportFailure(ImportError.EMPTY_PLAYLIST)
            return Outcome(counters, epgUrl = null, accountExpiresAt = null)
        } catch (e: SmbException) {
            throw ImportFailure(e.kind.toImportError(), e)
        }
    }

    /** Writes the server's resume point (or "watched") for the active profile. */
    private suspend fun syncServerProgress(sourceId: Long, type: String, key: String, item: JellyfinItem, now: Long) {
        val data = item.userData ?: return
        val durationMillis = (item.runTimeTicks ?: 0) / JellyfinClient.TICKS_PER_MILLI
        val positionMillis = data.positionTicks / JellyfinClient.TICKS_PER_MILLI
        if (!data.played && positionMillis <= 0) return
        vodDao.upsertProgress(
            sourceId = sourceId,
            contentType = type,
            stableKey = key,
            positionMillis = if (data.played) durationMillis else positionMillis,
            durationMillis = durationMillis,
            completed = data.played,
            updatedAt = data.lastPlayedMillis ?: now,
        )
    }

    private suspend fun optionalPart(counters: Counters, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: XtreamException) {
            if (e.kind == XtreamErrorKind.AUTHENTICATION_FAILED || e.kind == XtreamErrorKind.ACCOUNT_EXPIRED) throw e
            counters.warnings++
        }
    }

    private suspend fun skippedKeys(sourceId: Long): Set<String> = personalizationDao?.keysHiddenEverywhere(sourceId).orEmpty().toSet()

    private fun progress(sourceId: Long, counters: Counters) {
        if (counters.processed % PROGRESS_EVERY == 0) {
            setState(sourceId, ImportState.Running(ImportStage.DOWNLOADING, counters.processed, 0, null))
        }
    }

    // ---- Helpers ------------------------------------------------------------------------------

    private class Counters {
        var processed = 0
        var live = 0
        var vod = 0
        var duplicates = 0
        var invalid = 0
        var warnings = 0
        var categories = 0

        fun toReport(durationMillis: Long) = ImportReport(
            liveChannels = live,
            vodEntries = vod,
            categories = categories,
            duplicates = duplicates,
            invalidEntries = invalid,
            warnings = warnings.coerceAtLeast(0),
            durationMillis = durationMillis,
        )
    }

    private class Outcome(val counters: Counters, val epgUrl: String?, val accountExpiresAt: Long?)

    /** Batched writers for one import generation. */
    private inner class Writers(
        private val sourceId: Long,
        private val generation: Int,
        private val counters: Counters,
        /** "CONTENT_TYPE|remoteKey" of categories whose items are not imported. */
        private val skippedKeys: Set<String> = emptySet(),
    ) {
        private val skippedCategoryIds = HashSet<Long>()
        private val channels = ArrayList<ChannelEntity>(BATCH_SIZE)
        private val movies = ArrayList<MovieEntity>(BATCH_SIZE)
        private val series = ArrayList<SeriesEntity>(BATCH_SIZE)
        private val episodes = ArrayList<EpisodeEntity>(BATCH_SIZE)
        private val categoryIds = HashMap<String, Long>()
        private val m3uSeriesIds = HashMap<String, Long>()

        /** Creates categories of [contentType]; returns remote key -> local id. */
        suspend fun categories(contentType: String, list: List<Pair<String, String>>): Map<String, Long> =
            list.mapIndexedNotNull { index, (remoteKey, name) ->
                remoteKey to category(contentType, remoteKey, name, index)
            }.toMap()

        private suspend fun category(contentType: String, remoteKey: String, name: String, position: Int = categoryIds.size): Long =
            categoryIds.getOrPut("$contentType|$remoteKey") {
                counters.categories++
                // The category itself stays (to be shown again later); only its items are skipped.
                liveDao.insertCategory(
                    LiveCategoryEntity(
                        sourceId = sourceId,
                        generation = generation,
                        remoteKey = remoteKey,
                        name = name,
                        position = position,
                        contentType = contentType,
                        isAdult = AdultContent.looksAdult(name),
                    ),
                ).also { id -> if ("$contentType|$remoteKey" in skippedKeys) skippedCategoryIds += id }
            }

        /** Counts an entry of a skipped category as processed without storing it. */
        private fun skipped(categoryId: Long?): Boolean {
            if (categoryId == null || categoryId !in skippedCategoryIds) return false
            counters.processed++
            return true
        }

        suspend fun addM3u(entry: M3uEntry) {
            val group = entry.groupTitle
            when (entry.kind) {
                M3uContentKind.LIVE -> addChannel(
                    ChannelEntity(
                        sourceId = sourceId,
                        generation = generation,
                        categoryId = group?.let { category("LIVE", it, it) },
                        stableKey = entry.url,
                        kind = M3uContentKind.LIVE.name,
                        name = entry.name,
                        normalizedName = SearchText.normalize(entry.name),
                        matchKey = ChannelMatchKey.of(entry.name),
                        logoUrl = entry.tvgLogo,
                        tvgId = entry.tvgId,
                        tvgName = entry.tvgName,
                        number = null,
                        streamUrl = entry.url,
                        xtreamStreamId = null,
                        containerExtension = null,
                        userAgent = entry.userAgent,
                        referrer = entry.referrer,
                        position = counters.processed,
                    ).withCatchup(entry.catchup),
                )
                M3uContentKind.SERIES -> {
                    val parsed = EpisodeNames.parse(entry.name)
                    if (parsed == null) addM3uMovie(entry, group) else addM3uEpisode(entry, group, parsed)
                }
                M3uContentKind.MOVIE -> addM3uMovie(entry, group)
            }
        }

        private suspend fun addM3uMovie(entry: M3uEntry, group: String?) = addMovie(
            MovieEntity(
                sourceId = sourceId, generation = generation, categoryId = group?.let { category("MOVIE", it, it) },
                stableKey = entry.url, name = entry.name, normalizedName = SearchText.normalize(entry.name), posterUrl = entry.tvgLogo,
                plot = null, year = null, rating = null, durationSeconds = null, streamUrl = entry.url, xtreamStreamId = null,
                containerExtension = null, userAgent = entry.userAgent, referrer = entry.referrer, detailsLoaded = true,
                position = counters.processed,
            ),
        )

        private suspend fun addM3uEpisode(entry: M3uEntry, group: String?, parsed: com.yallapps.yalltv.data.playlist.EpisodeName) {
            if (skipped(group?.let { category("SERIES", it, it) })) return
            val key = "m3u-series:" + SearchText.normalize(parsed.seriesName)
            val seriesId = m3uSeriesIds.getOrPut(key) {
                flush() // series rows must exist before their episodes
                val inserted = vodDao.insertSeries(
                    SeriesEntity(
                        sourceId = sourceId, generation = generation, categoryId = group?.let { category("SERIES", it, it) },
                        stableKey = key, name = parsed.seriesName, normalizedName = SearchText.normalize(parsed.seriesName),
                        posterUrl = entry.tvgLogo, plot = null, year = null, rating = null, xtreamSeriesId = null,
                        episodesLoadedAt = clock.nowEpochMillis(), position = counters.processed,
                    ),
                )
                if (inserted == -1L) vodDao.seriesId(sourceId, generation, key)!! else inserted
            }
            episodes += EpisodeEntity(
                seriesId = seriesId, sourceId = sourceId, stableKey = entry.url, season = parsed.season, episode = parsed.episode,
                title = parsed.title ?: entry.name, plot = null, durationSeconds = null, imageUrl = entry.tvgLogo, streamUrl = entry.url,
                xtreamEpisodeId = null, containerExtension = null, userAgent = entry.userAgent, referrer = entry.referrer,
            )
            counters.processed++
            if (episodes.size >= BATCH_SIZE) flush()
        }

        suspend fun addChannel(channel: ChannelEntity) {
            if (skipped(channel.categoryId)) return
            channels += channel
            counters.processed++
            if (channels.size >= BATCH_SIZE) flush()
        }

        suspend fun addMovie(movie: MovieEntity) {
            if (skipped(movie.categoryId)) return
            movies += movie
            counters.processed++
            if (movies.size >= BATCH_SIZE) flush()
        }

        suspend fun addSeries(item: SeriesEntity) {
            if (skipped(item.categoryId)) return
            series += item
            counters.processed++
            if (series.size >= BATCH_SIZE) flush()
        }

        suspend fun flush() {
            if (channels.isNotEmpty()) {
                count(liveDao.insertChannels(channels)) { counters.live++ }
                channels.clear()
            }
            if (movies.isNotEmpty()) {
                count(vodDao.insertMovies(movies)) { counters.vod++ }
                movies.clear()
            }
            if (series.isNotEmpty()) {
                count(vodDao.insertSeriesList(series)) { counters.vod++ }
                series.clear()
            }
            if (episodes.isNotEmpty()) {
                count(vodDao.insertEpisodes(episodes)) { counters.vod++ }
                episodes.clear()
            }
        }

        private inline fun count(ids: List<Long>, onInserted: () -> Unit) {
            ids.forEach { if (it == -1L) counters.duplicates++ else onInserted() }
        }
    }

    private companion object {
        const val BATCH_SIZE = 500
        const val PROGRESS_EVERY = 250
    }
}

/** Prefix of a Stalker channel's stored play command (exchanged for a URL by [com.yallapps.yalltv.data.stalker.StalkerClient.createLink]). */
internal const val STALKER_CMD_PREFIX = "stalker-cmd:"

internal fun StalkerErrorKind.toImportError(): ImportError = when (this) {
    StalkerErrorKind.INVALID_PORTAL -> ImportError.NOT_FOUND
    StalkerErrorKind.INVALID_MAC, StalkerErrorKind.AUTHENTICATION_FAILED -> ImportError.AUTHENTICATION_FAILED
    StalkerErrorKind.NETWORK -> ImportError.NETWORK
    StalkerErrorKind.TIMEOUT -> ImportError.TIMEOUT
    StalkerErrorKind.HTTP_ERROR -> ImportError.SERVER_ERROR
    StalkerErrorKind.INVALID_RESPONSE -> ImportError.INVALID_RESPONSE
}

internal fun XtreamErrorKind.toImportError(): ImportError = when (this) {
    XtreamErrorKind.INVALID_SERVER_URL -> ImportError.NOT_FOUND
    XtreamErrorKind.NETWORK -> ImportError.NETWORK
    XtreamErrorKind.TIMEOUT -> ImportError.TIMEOUT
    XtreamErrorKind.HTTP_ERROR -> ImportError.SERVER_ERROR
    XtreamErrorKind.AUTHENTICATION_FAILED -> ImportError.AUTHENTICATION_FAILED
    XtreamErrorKind.ACCOUNT_EXPIRED -> ImportError.ACCOUNT_EXPIRED
    XtreamErrorKind.ACCOUNT_DISABLED -> ImportError.ACCOUNT_DISABLED
    XtreamErrorKind.INVALID_RESPONSE -> ImportError.INVALID_RESPONSE
}
