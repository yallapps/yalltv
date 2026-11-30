package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.data.sync.toJellyfinSession
import com.yallapps.yalltv.core.data.sync.JELLYFIN_EPISODE_KEY
import com.yallapps.yalltv.core.data.sync.JELLYFIN_MOVIE_KEY
import com.yallapps.yalltv.data.jellyfin.JellyfinException
import com.yallapps.yalltv.data.jellyfin.JellyfinClient
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.data.sync.toImportError
import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.dao.VodDao
import com.yallapps.yalltv.core.database.entity.CategoryRow
import com.yallapps.yalltv.core.database.entity.ContinueWatchingRow
import com.yallapps.yalltv.core.database.entity.EpisodeEntity
import com.yallapps.yalltv.core.database.entity.EpisodeRow
import com.yallapps.yalltv.core.database.entity.MovieRow
import com.yallapps.yalltv.core.database.entity.SeriesRow
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.data.xtream.XtreamCredentials
import com.yallapps.yalltv.data.xtream.XtreamException
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.domain.model.Episode
import com.yallapps.yalltv.domain.model.EpisodesLoadResult
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.Movie
import com.yallapps.yalltv.domain.model.PlayableInfo
import com.yallapps.yalltv.domain.model.SearchText
import com.yallapps.yalltv.domain.model.Series
import com.yallapps.yalltv.domain.model.VodCategory
import com.yallapps.yalltv.domain.model.VodFilter
import com.yallapps.yalltv.domain.model.VodSearchResults
import com.yallapps.yalltv.domain.model.WatchProgress
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.VodRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

class OfflineVodRepository @Inject constructor(
    private val vodDao: VodDao,
    private val sourceDao: SourceDao,
    private val credentialRepository: CredentialRepository,
    private val xtreamClient: XtreamClient,
    private val transaction: TransactionRunner,
    private val clock: Clock,
    /** Null in tests that do not use media servers. */
    private val jellyfinClient: JellyfinClient? = null,
) : VodRepository {

    override fun observeMovieCategories(): Flow<List<VodCategory>> = vodDao.observeMovieCategories().map { it.map(CategoryRow::toVodCategory) }

    override fun observeSeriesCategories(): Flow<List<VodCategory>> = vodDao.observeSeriesCategories().map { it.map(CategoryRow::toVodCategory) }

    override fun pagedMovies(categoryId: Long?, filter: VodFilter): Flow<PagingData<Movie>> =
        Pager(PagingConfig(pageSize = PAGE_SIZE, prefetchDistance = PAGE_SIZE, enablePlaceholders = false)) {
            vodDao.pagingMovies(categoryId, filter.sort.name, filter.yearFrom, filter.yearTo, filter.minRating?.toDouble())
        }
            .flow.map { data -> data.map(MovieRow::toDomain) }

    override fun pagedSeries(categoryId: Long?, filter: VodFilter): Flow<PagingData<Series>> =
        Pager(PagingConfig(pageSize = PAGE_SIZE, prefetchDistance = PAGE_SIZE, enablePlaceholders = false)) {
            vodDao.pagingSeries(categoryId, filter.sort.name, filter.yearFrom, filter.yearTo, filter.minRating?.toDouble())
        }
            .flow.map { data -> data.map(SeriesRow::toDomain) }

    override fun observeMovie(movieId: Long): Flow<Movie?> = vodDao.observeMovie(movieId).map { it?.toDomain() }

    override suspend fun loadMovieDetails(movieId: Long) {
        val movie = vodDao.movieEntity(movieId) ?: return
        val streamId = movie.xtreamStreamId ?: return
        if (movie.detailsLoaded) return
        val credentials = credentialsOf(movie.sourceId) ?: return
        val info = try {
            xtreamClient.vodInfo(credentials, streamId)
        } catch (e: XtreamException) {
            return // best effort: the movie stays playable without details, retried next time
        } catch (e: IOException) {
            return
        }
        vodDao.updateMovieDetails(movieId, info?.plot, info?.durationSeconds, info?.year)
    }

    override fun observeSeries(seriesId: Long): Flow<Series?> = vodDao.observeSeries(seriesId).map { it?.toDomain() }

    override fun observeEpisodes(seriesId: Long): Flow<List<Episode>> = vodDao.observeEpisodes(seriesId).map { it.map(EpisodeRow::toDomain) }

    override suspend fun loadEpisodes(seriesId: Long, force: Boolean): EpisodesLoadResult {
        val series = vodDao.seriesEntity(seriesId) ?: return EpisodesLoadResult.Failed(ImportError.NOT_FOUND)
        val remoteId = series.xtreamSeriesId ?: return EpisodesLoadResult.Loaded // playlist series: loaded at import
        val loadedAt = series.episodesLoadedAt
        if (!force && loadedAt != null && clock.nowEpochMillis() - loadedAt < EPISODES_TTL_MILLIS) return EpisodesLoadResult.Loaded
        val credentials = credentialsOf(series.sourceId) ?: return EpisodesLoadResult.Failed(ImportError.MISSING_CREDENTIALS)
        val episodes = try {
            xtreamClient.seriesInfo(credentials, remoteId)
        } catch (e: XtreamException) {
            return EpisodesLoadResult.Failed(e.kind.toImportError())
        } catch (e: IOException) {
            return EpisodesLoadResult.Failed(ImportError.NETWORK)
        }
        transaction {
            vodDao.deleteEpisodes(seriesId)
            vodDao.insertEpisodes(
                episodes.map { episode ->
                    EpisodeEntity(
                        seriesId = seriesId,
                        sourceId = series.sourceId,
                        stableKey = "xtream-ep:${episode.id}",
                        season = episode.season,
                        episode = episode.episode,
                        title = episode.title,
                        plot = episode.plot,
                        durationSeconds = episode.durationSeconds,
                        imageUrl = episode.imageUrl,
                        streamUrl = null,
                        xtreamEpisodeId = episode.id,
                        containerExtension = episode.containerExtension,
                        userAgent = null,
                        referrer = null,
                    )
                },
            )
            vodDao.markEpisodesLoaded(seriesId, clock.nowEpochMillis())
        }
        return EpisodesLoadResult.Loaded
    }

    override suspend fun nextEpisode(episodeId: Long): Episode? {
        val current = vodDao.episodeEntity(episodeId) ?: return null
        val next = vodDao.nextEpisode(current.seriesId, current.season, current.episode) ?: return null
        val progress = vodDao.progress(next.sourceId, ContentType.EPISODE.name, next.stableKey)
        return Episode(
            id = next.id,
            seriesId = next.seriesId,
            season = next.season,
            episode = next.episode,
            title = next.title,
            plot = next.plot,
            durationSeconds = next.durationSeconds,
            imageUrl = next.imageUrl,
            progress = progress?.let { WatchProgress(it.positionMillis, it.durationMillis, it.completed) },
        )
    }

    override suspend fun playableInfo(type: ContentType, contentId: Long): PlayableInfo? = when (type) {
        ContentType.MOVIE -> vodDao.movieEntity(contentId)?.let { PlayableInfo(it.name, it.year?.toString(), it.posterUrl) }
        ContentType.EPISODE -> vodDao.episodeEntity(contentId)?.let { episode ->
            val series = vodDao.seriesEntity(episode.seriesId)
            PlayableInfo(
                title = series?.name ?: episode.title,
                subtitle = "S${episode.season} E${episode.episode} · ${episode.title}",
                posterUrl = episode.imageUrl ?: series?.posterUrl,
            )
        }
        ContentType.LIVE -> null
    }

    override fun observeContinueWatching(limit: Int): Flow<List<ContinueWatchingItem>> =
        vodDao.observeContinueWatching(limit).map { rows -> rows.mapNotNull(ContinueWatchingRow::toDomain) }

    override fun observeNewMovies(limit: Int): Flow<List<Movie>> = vodDao.newMovies(limit).map { it.map(MovieRow::toDomain) }

    override fun observeTopMovies(limit: Int): Flow<List<Movie>> = vodDao.topMovies(limit).map { it.map(MovieRow::toDomain) }

    override fun observeTopSeries(limit: Int): Flow<List<Series>> = vodDao.topSeries(limit).map { it.map(SeriesRow::toDomain) }

    override fun observeMoviesIn(categoryIds: List<Long>, limit: Int): Flow<List<Movie>> =
        if (categoryIds.isEmpty()) flowOf(emptyList()) else vodDao.moviesIn(categoryIds, limit).map { it.map(MovieRow::toDomain) }

    override suspend fun saveProgress(type: ContentType, contentId: Long, positionMillis: Long, durationMillis: Long) {
        val (sourceId, stableKey) = keyOf(type, contentId) ?: return
        val progress = WatchProgress.of(positionMillis, durationMillis)
        vodDao.upsertProgress(
            sourceId = sourceId,
            contentType = type.name,
            stableKey = stableKey,
            positionMillis = progress.positionMillis,
            durationMillis = progress.durationMillis,
            completed = progress.completed,
            updatedAt = clock.nowEpochMillis(),
        )
        if (stableKey.startsWith(JELLYFIN_MOVIE_KEY) || stableKey.startsWith(JELLYFIN_EPISODE_KEY)) reportToServer(sourceId, stableKey, progress)
    }

    private val lastReports = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Resume points of Jellyfin items go back to the server (at most every 30 s per item, always when finished). */
    private suspend fun reportToServer(sourceId: Long, stableKey: String, progress: WatchProgress) {
        val client = jellyfinClient ?: return
        val now = clock.nowEpochMillis()
        val last = lastReports[stableKey]
        if (!progress.completed && last != null && now - last < REPORT_EVERY_MILLIS) return
        lastReports[stableKey] = now
        val source = sourceDao.get(sourceId) ?: return
        val session = source.credentialRef?.let { credentialRepository.get(it) }?.toJellyfinSession(source.location) ?: return
        val itemId = stableKey.removePrefix(JELLYFIN_EPISODE_KEY).removePrefix(JELLYFIN_MOVIE_KEY)
        try {
            client.reportProgress(session, itemId, progress.positionMillis * JellyfinClient.TICKS_PER_MILLI, progress.completed)
        } catch (_: JellyfinException) {
            // Offline or server down: the local resume point is kept and the next report catches up.
        }
    }

    override suspend fun progress(type: ContentType, contentId: Long): WatchProgress? {
        val (sourceId, stableKey) = keyOf(type, contentId) ?: return null
        return vodDao.progress(sourceId, type.name, stableKey)?.let { WatchProgress(it.positionMillis, it.durationMillis, it.completed) }
    }

    override suspend fun clearProgress(type: ContentType, contentId: Long) {
        val (sourceId, stableKey) = keyOf(type, contentId) ?: return
        vodDao.deleteProgress(sourceId, type.name, stableKey)
    }

    override fun search(query: String, limit: Int): Flow<VodSearchResults> {
        val pattern = containsPattern(query) ?: return flowOf(VodSearchResults(emptyList(), emptyList()))
        return combine(vodDao.searchMovies(pattern, limit), vodDao.searchSeries(pattern, limit)) { movies, series ->
            VodSearchResults(movies.map(MovieRow::toDomain), series.map(SeriesRow::toDomain))
        }
    }

    private suspend fun keyOf(type: ContentType, contentId: Long): Pair<Long, String>? = when (type) {
        ContentType.MOVIE -> vodDao.movieEntity(contentId)?.let { it.sourceId to it.stableKey }
        ContentType.EPISODE -> vodDao.episodeEntity(contentId)?.let { it.sourceId to it.stableKey }
        ContentType.LIVE -> null // live has no resume point
    }

    private suspend fun credentialsOf(sourceId: Long): XtreamCredentials? {
        val source = sourceDao.get(sourceId) ?: return null
        val secret = source.credentialRef?.let { credentialRepository.get(it) } ?: return null
        return XtreamCredentials(source.location, secret.username, secret.password)
    }

    private companion object {
        const val PAGE_SIZE = 60
        const val EPISODES_TTL_MILLIS = 24L * 60 * 60 * 1000
        const val REPORT_EVERY_MILLIS = 30_000L
    }
}

/** LIKE pattern for a "contains" search on normalized text, or null when the query is too short. */
internal fun containsPattern(query: String): String? {
    val normalized = SearchText.normalize(query)
    if (normalized.length < 2) return null
    val escaped = normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    return "%$escaped%"
}

private fun progressOf(position: Long?, duration: Long?, completed: Boolean?): WatchProgress? =
    position?.let { WatchProgress(it, duration ?: 0, completed ?: false) }

private fun CategoryRow.toVodCategory() = VodCategory(id = id, sourceId = sourceId, name = name, itemCount = channelCount, locked = isLocked)

private fun MovieRow.toDomain() = Movie(
    id = id,
    sourceId = sourceId,
    categoryId = categoryId,
    name = name,
    posterUrl = posterUrl,
    plot = plot,
    year = year,
    rating = rating,
    durationSeconds = durationSeconds,
    progress = progressOf(positionMillis, progressDurationMillis, completed),
)

private fun SeriesRow.toDomain() = Series(id, sourceId, categoryId, name, posterUrl, plot, year, rating)

private fun EpisodeRow.toDomain() = Episode(
    id = id,
    seriesId = seriesId,
    season = season,
    episode = episode,
    title = title,
    plot = plot,
    durationSeconds = durationSeconds,
    imageUrl = imageUrl,
    progress = progressOf(positionMillis, progressDurationMillis, completed),
)

private fun ContinueWatchingRow.toDomain(): ContinueWatchingItem? {
    val type = ContentType.entries.firstOrNull { it.name == contentType } ?: return null
    return ContinueWatchingItem(type, contentId, title, subtitle, posterUrl, WatchProgress.of(positionMillis, durationMillis))
}
