package com.yallapps.yalltv.core.testing

import androidx.paging.PagingData
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.domain.model.EpgOverrideError
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.Episode
import com.yallapps.yalltv.domain.model.EpisodesLoadResult
import com.yallapps.yalltv.domain.model.Movie
import com.yallapps.yalltv.domain.model.PlayableInfo
import com.yallapps.yalltv.domain.model.Programme
import com.yallapps.yalltv.domain.model.ProgrammeMatch
import com.yallapps.yalltv.domain.model.SearchText
import com.yallapps.yalltv.domain.model.Series
import com.yallapps.yalltv.domain.model.VodCategory
import com.yallapps.yalltv.domain.model.VodSearchResults
import com.yallapps.yalltv.domain.model.WatchProgress
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.VodRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

fun syntheticMovie(id: Long, categoryId: Long? = null, progress: WatchProgress? = null) =
    Movie(id, sourceId = 1, categoryId = categoryId, name = "Movie $id", posterUrl = null, plot = null, year = null, rating = null, durationSeconds = null, progress = progress)

fun syntheticSeries(id: Long, categoryId: Long? = null) =
    Series(id, sourceId = 1, categoryId = categoryId, name = "Series $id", posterUrl = null, plot = null, year = null, rating = null)

fun syntheticEpisode(id: Long, seriesId: Long, season: Int, episode: Int) =
    Episode(id, seriesId, season, episode, title = "Episode $episode", plot = null, durationSeconds = null, imageUrl = null, progress = null)

/** In-memory VOD catalogue for ViewModel tests. */
class FakeVodRepository(
    movies: List<Movie> = emptyList(),
    series: List<Series> = emptyList(),
    episodes: List<Episode> = emptyList(),
) : VodRepository {
    val movies = MutableStateFlow(movies)
    val series = MutableStateFlow(series)
    val episodes = MutableStateFlow(episodes)
    val movieCategories = MutableStateFlow<List<VodCategory>>(emptyList())
    val seriesCategories = MutableStateFlow<List<VodCategory>>(emptyList())
    val progress = MutableStateFlow<Map<Pair<ContentType, Long>, WatchProgress>>(emptyMap())
    var episodesResult: EpisodesLoadResult = EpisodesLoadResult.Loaded
    val loadedDetails = mutableListOf<Long>()
    val episodeLoads = mutableListOf<Pair<Long, Boolean>>()

    override fun observeMovieCategories(): Flow<List<VodCategory>> = movieCategories
    override fun observeSeriesCategories(): Flow<List<VodCategory>> = seriesCategories
    val filters = mutableListOf<com.yallapps.yalltv.domain.model.VodFilter>()
    override fun pagedMovies(categoryId: Long?, filter: com.yallapps.yalltv.domain.model.VodFilter): Flow<PagingData<Movie>> {
        filters += filter
        return flowOf(PagingData.from(movies.value.filter { categoryId == null || it.categoryId == categoryId }))
    }
    override fun pagedSeries(categoryId: Long?, filter: com.yallapps.yalltv.domain.model.VodFilter): Flow<PagingData<Series>> {
        filters += filter
        return flowOf(PagingData.from(series.value.filter { categoryId == null || it.categoryId == categoryId }))
    }
    override fun observeMovie(movieId: Long): Flow<Movie?> = combine(movies, progress) { list, progress ->
        list.firstOrNull { it.id == movieId }?.let { it.copy(progress = progress[ContentType.MOVIE to movieId] ?: it.progress) }
    }
    override suspend fun loadMovieDetails(movieId: Long) {
        loadedDetails += movieId
    }
    override fun observeSeries(seriesId: Long): Flow<Series?> = series.map { list -> list.firstOrNull { it.id == seriesId } }
    override fun observeEpisodes(seriesId: Long): Flow<List<Episode>> = combine(episodes, progress) { list, progress ->
        list.filter { it.seriesId == seriesId }.map { it.copy(progress = progress[ContentType.EPISODE to it.id] ?: it.progress) }
    }
    override suspend fun loadEpisodes(seriesId: Long, force: Boolean): EpisodesLoadResult {
        episodeLoads += seriesId to force
        return episodesResult
    }
    override suspend fun nextEpisode(episodeId: Long): Episode? {
        val current = episodes.value.firstOrNull { it.id == episodeId } ?: return null
        return episodes.value.filter { it.seriesId == current.seriesId }
            .sortedWith(compareBy({ it.season }, { it.episode }))
            .firstOrNull { it.season > current.season || (it.season == current.season && it.episode > current.episode) }
    }
    override suspend fun playableInfo(type: ContentType, contentId: Long): PlayableInfo? = when (type) {
        ContentType.MOVIE -> movies.value.firstOrNull { it.id == contentId }?.let { PlayableInfo(it.name, null, it.posterUrl) }
        ContentType.EPISODE -> episodes.value.firstOrNull { it.id == contentId }?.let { PlayableInfo("Series", "S${it.season} E${it.episode}", null) }
        ContentType.LIVE -> null
    }
    override fun observeContinueWatching(limit: Int): Flow<List<ContinueWatchingItem>> = progress.map { map ->
        map.filterValues { !it.completed }.map { (key, value) ->
            ContinueWatchingItem(key.first, key.second, "${key.first} ${key.second}", null, null, value)
        }.take(limit)
    }
    override fun observeNewMovies(limit: Int): Flow<List<Movie>> =
        movies.map { list -> list.filter { it.year != null && it.posterUrl != null }.sortedByDescending { it.year }.take(limit) }
    override fun observeTopMovies(limit: Int): Flow<List<Movie>> =
        movies.map { list -> list.filter { it.rating != null && it.posterUrl != null }.sortedByDescending { it.rating }.take(limit) }
    override fun observeTopSeries(limit: Int): Flow<List<Series>> =
        series.map { list -> list.filter { it.rating != null && it.posterUrl != null }.sortedByDescending { it.rating }.take(limit) }
    override fun observeMoviesIn(categoryIds: List<Long>, limit: Int): Flow<List<Movie>> =
        movies.map { list -> list.filter { it.categoryId in categoryIds }.sortedByDescending { it.rating ?: 0.0 }.take(limit) }
    override suspend fun saveProgress(type: ContentType, contentId: Long, positionMillis: Long, durationMillis: Long) {
        if (type == ContentType.LIVE) return
        progress.update { it + ((type to contentId) to WatchProgress.of(positionMillis, durationMillis)) }
    }
    override suspend fun progress(type: ContentType, contentId: Long): WatchProgress? = progress.value[type to contentId]
    override suspend fun clearProgress(type: ContentType, contentId: Long) = progress.update { it - (type to contentId) }
    override fun search(query: String, limit: Int): Flow<VodSearchResults> {
        val q = SearchText.normalize(query)
        return combine(movies, series) { movies, series ->
            VodSearchResults(
                movies.filter { SearchText.normalize(it.name).contains(q) }.take(limit),
                series.filter { SearchText.normalize(it.name).contains(q) }.take(limit),
            )
        }
    }
}

/** In-memory guide for ViewModel tests. */
class FakeEpgRepository : EpgRepository {
    val states = MutableStateFlow<Map<Long, EpgSyncState>>(emptyMap())
    val schedules = MutableStateFlow<Map<Long, List<Programme>>>(emptyMap())
    val customGuides = mutableMapOf<Long, String?>()
    val refreshed = mutableListOf<Long>()

    override fun observeStates(): Flow<Map<Long, EpgSyncState>> = states
    override fun refresh(sourceId: Long) {
        refreshed += sourceId
    }
    override suspend fun setCustomGuide(sourceId: Long, location: String?): EpgOverrideError? {
        if (location != null && !location.startsWith("https://") && !location.startsWith("http://") && !location.startsWith("content://")) {
            return EpgOverrideError.INVALID_URL
        }
        customGuides[sourceId] = location
        return null
    }
    val extraGuides = kotlinx.coroutines.flow.MutableStateFlow<Map<Long, String>>(emptyMap())
    override suspend fun setExtraGuide(sourceId: Long, location: String?): EpgOverrideError? {
        if (location != null && !location.startsWith("https://") && !location.startsWith("http://")) return EpgOverrideError.INVALID_URL
        extraGuides.update { if (location == null) it - sourceId else it + (sourceId to location) }
        return null
    }
    override fun observeExtraGuides(): Flow<Map<Long, String>> = extraGuides
    override fun observeSchedule(channelId: Long, fromMillis: Long, toMillis: Long): Flow<List<Programme>> =
        schedules.map { map -> map[channelId].orEmpty().filter { it.stopMillis > fromMillis && it.startMillis < toMillis } }
    override fun search(query: String, nowMillis: Long, limit: Int): Flow<List<ProgrammeMatch>> {
        val q = SearchText.normalize(query)
        return schedules.map { map ->
            map.flatMap { (channelId, list) ->
                list.filter { it.stopMillis > nowMillis && SearchText.normalize(it.title).contains(q) }.map { ProgrammeMatch(channelId, "Channel $channelId", it) }
            }.take(limit)
        }
    }
}
