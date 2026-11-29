package com.yallapps.yalltv.feature.series

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.DownloadItem
import com.yallapps.yalltv.domain.model.DownloadStatus
import com.yallapps.yalltv.domain.model.Episode
import com.yallapps.yalltv.domain.model.EpisodesLoadResult
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.Series
import com.yallapps.yalltv.domain.model.VodCategory
import com.yallapps.yalltv.domain.model.VodFilter
import com.yallapps.yalltv.domain.repository.DownloadRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.SourceSyncManager
import com.yallapps.yalltv.domain.repository.VodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class SeriesUiState(
    val loading: Boolean = true,
    val hasSources: Boolean = false,
    val importing: Boolean = false,
    val categories: List<VodCategory> = emptyList(),
    val selected: Long? = null,
    val filter: VodFilter = VodFilter(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SeriesViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val vodRepository: VodRepository,
    sourceRepository: SourceRepository,
    syncManager: SourceSyncManager,
) : ViewModel() {

    private val selected: StateFlow<Long?> = savedStateHandle.getStateFlow<Long?>(KEY_CATEGORY, null)
    private val filter: StateFlow<VodFilter> = savedStateHandle.getStateFlow<String?>(KEY_FILTER, null)
        .map(VodFilter::decode)
        .stateIn(viewModelScope, SharingStarted.Eagerly, VodFilter.decode(savedStateHandle[KEY_FILTER]))

    val uiState: StateFlow<SeriesUiState> = combine(
        sourceRepository.observeSources(),
        syncManager.observe(),
        vodRepository.observeSeriesCategories(),
        selected,
        filter,
    ) { sources, sync, categories, selected, filter ->
        SeriesUiState(
            loading = false,
            hasSources = sources.isNotEmpty(),
            importing = sync.values.any { it is ImportState.Running },
            categories = categories,
            selected = selected,
            filter = filter,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SeriesUiState())

    val series: Flow<PagingData<Series>> = combine(selected, filter) { category, filter -> category to filter }
        .flatMapLatest { (category, filter) -> vodRepository.pagedSeries(category, filter) }.cachedIn(viewModelScope)

    fun select(categoryId: Long?) {
        savedStateHandle[KEY_CATEGORY] = categoryId
    }

    /** Sort and filters, kept across categories and process death. */
    fun setFilter(value: VodFilter) {
        savedStateHandle[KEY_FILTER] = value.encode()
    }

    private companion object {
        const val KEY_CATEGORY = "category"
        const val KEY_FILTER = "filter"
    }
}

sealed interface EpisodesStatus {
    data object Loading : EpisodesStatus
    data object Ready : EpisodesStatus
    data class Failed(val error: ImportError) : EpisodesStatus
}

data class SeriesDetailsUiState(
    val loading: Boolean = true,
    val series: Series? = null,
    val seasons: List<Int> = emptyList(),
    val selectedSeason: Int? = null,
    /** Episodes of [selectedSeason]. */
    val episodes: List<Episode> = emptyList(),
    val status: EpisodesStatus = EpisodesStatus.Loading,
    /** Where "Continue" leads: the started episode, else the first unwatched one. */
    val continueWith: Episode? = null,
    /** Downloads of this series' episodes, by episode id. */
    val downloads: Map<Long, DownloadItem> = emptyMap(),
    /** Episodes whose download could not start (missing credentials, parental lock…). */
    val downloadFailed: Set<Long> = emptySet(),
) {
    /** Where the selected season's downloads stand. */
    val seasonDownload: SeasonDownload
        get() {
            val saved = episodes.mapNotNull { downloads[it.id] }.filter { it.status != DownloadStatus.FAILED }
            return when {
                episodes.isEmpty() -> SeasonDownload.None
                saved.size == episodes.size && saved.all { it.status == DownloadStatus.COMPLETED } -> SeasonDownload.Completed
                saved.isEmpty() -> SeasonDownload.None
                else -> SeasonDownload.Partial(saved.count { it.status == DownloadStatus.COMPLETED }, episodes.size)
            }
        }
}

sealed interface SeasonDownload {
    data object None : SeasonDownload
    data class Partial(val completed: Int, val total: Int) : SeasonDownload
    data object Completed : SeasonDownload
}

@HiltViewModel
class SeriesDetailsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val vodRepository: VodRepository,
    private val downloads: DownloadRepository,
) : ViewModel() {

    private val seriesId = savedStateHandle.toRoute<SeriesDetailsRoute>().seriesId
    private val status = MutableStateFlow<EpisodesStatus>(EpisodesStatus.Loading)
    private val season: StateFlow<Int?> = savedStateHandle.getStateFlow<Int?>(KEY_SEASON, null)
    private var loadJob: Job? = null
    private val downloadFailed = MutableStateFlow<Set<Long>>(emptySet())
    private val episodeDownloads = combine(
        downloads.downloads.map { list -> list.filter { it.type == ContentType.EPISODE }.associateBy { it.contentId } },
        downloadFailed,
    ) { saved, failed -> saved to failed }

    val uiState: StateFlow<SeriesDetailsUiState> = combine(
        vodRepository.observeSeries(seriesId),
        vodRepository.observeEpisodes(seriesId),
        status,
        season,
        episodeDownloads,
    ) { series, episodes, status, chosen, (saved, failed) ->
        val seasons = episodes.map { it.season }.distinct().sorted()
        val continueWith = episodes.firstOrNull { it.progress?.resumable == true }
            ?: episodes.firstOrNull { it.progress?.completed != true }
        val selected = chosen?.takeIf { it in seasons } ?: continueWith?.season ?: seasons.firstOrNull()
        SeriesDetailsUiState(
            loading = false,
            series = series,
            seasons = seasons,
            selectedSeason = selected,
            episodes = episodes.filter { it.season == selected },
            // Episodes already in the database are shown even while a refresh runs or fails.
            status = if (episodes.isNotEmpty() && status is EpisodesStatus.Loading) EpisodesStatus.Ready else status,
            continueWith = continueWith,
            downloads = episodes.mapNotNull { e -> saved[e.id]?.let { e.id to it } }.toMap(),
            downloadFailed = failed,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SeriesDetailsUiState())

    init {
        load(force = false)
    }

    fun retry() = load(force = true)

    fun selectSeason(season: Int) {
        savedStateHandle[KEY_SEASON] = season
    }

    /** Download / pause / resume / delete one episode, depending on where its download stands. */
    fun onEpisodeDownload(episode: Episode) {
        val current = uiState.value.downloads[episode.id]
        when (current?.status) {
            null, DownloadStatus.FAILED -> viewModelScope.launch {
                if (current != null) downloads.remove(ContentType.EPISODE, episode.id)
                startDownload(episode)
            }
            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> downloads.pause(ContentType.EPISODE, episode.id)
            DownloadStatus.PAUSED -> downloads.resume(ContentType.EPISODE, episode.id)
            DownloadStatus.COMPLETED -> downloads.remove(ContentType.EPISODE, episode.id)
        }
    }

    /** Queues every episode of the selected season not saved yet; deletes the season once it is fully downloaded. */
    fun onSeasonDownload() {
        val state = uiState.value
        if (state.seasonDownload == SeasonDownload.Completed) {
            state.episodes.forEach { downloads.remove(ContentType.EPISODE, it.id) }
            return
        }
        viewModelScope.launch {
            state.episodes.forEach { episode ->
                val current = state.downloads[episode.id]
                when (current?.status) {
                    null -> startDownload(episode)
                    DownloadStatus.FAILED -> {
                        downloads.remove(ContentType.EPISODE, episode.id)
                        startDownload(episode)
                    }
                    DownloadStatus.PAUSED -> downloads.resume(ContentType.EPISODE, episode.id)
                    else -> Unit
                }
            }
        }
    }

    private suspend fun startDownload(episode: Episode) {
        val series = uiState.value.series
        val subtitle = listOfNotNull(series?.name, String.format(Locale.ROOT, "S%02dE%02d", episode.season, episode.episode)).joinToString(" · ")
        val started = downloads.start(ContentType.EPISODE, episode.id, episode.title, subtitle, series?.posterUrl)
        downloadFailed.update { if (started) it - episode.id else it + episode.id }
    }

    private fun load(force: Boolean) {
        if (loadJob?.isActive == true) return
        status.value = EpisodesStatus.Loading
        loadJob = viewModelScope.launch {
            status.value = when (val result = vodRepository.loadEpisodes(seriesId, force)) {
                EpisodesLoadResult.Loaded -> EpisodesStatus.Ready
                is EpisodesLoadResult.Failed -> EpisodesStatus.Failed(result.error)
            }
        }
    }

    private companion object {
        const val KEY_SEASON = "season"
    }
}
