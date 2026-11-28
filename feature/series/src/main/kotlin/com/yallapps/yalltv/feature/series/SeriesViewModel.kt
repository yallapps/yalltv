package com.yallapps.yalltv.feature.series

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.yallapps.yalltv.domain.model.Episode
import com.yallapps.yalltv.domain.model.EpisodesLoadResult
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.Series
import com.yallapps.yalltv.domain.model.VodCategory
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeriesUiState(
    val loading: Boolean = true,
    val hasSources: Boolean = false,
    val importing: Boolean = false,
    val categories: List<VodCategory> = emptyList(),
    val selected: Long? = null,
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

    val uiState: StateFlow<SeriesUiState> = combine(
        sourceRepository.observeSources(),
        syncManager.observe(),
        vodRepository.observeSeriesCategories(),
        selected,
    ) { sources, sync, categories, selected ->
        SeriesUiState(
            loading = false,
            hasSources = sources.isNotEmpty(),
            importing = sync.values.any { it is ImportState.Running },
            categories = categories,
            selected = selected,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SeriesUiState())

    val series: Flow<PagingData<Series>> = selected.flatMapLatest { vodRepository.pagedSeries(it) }.cachedIn(viewModelScope)

    fun select(categoryId: Long?) {
        savedStateHandle[KEY_CATEGORY] = categoryId
    }

    private companion object {
        const val KEY_CATEGORY = "category"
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
)

@HiltViewModel
class SeriesDetailsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val vodRepository: VodRepository,
) : ViewModel() {

    private val seriesId = savedStateHandle.toRoute<SeriesDetailsRoute>().seriesId
    private val status = MutableStateFlow<EpisodesStatus>(EpisodesStatus.Loading)
    private val season: StateFlow<Int?> = savedStateHandle.getStateFlow<Int?>(KEY_SEASON, null)
    private var loadJob: Job? = null

    val uiState: StateFlow<SeriesDetailsUiState> = combine(
        vodRepository.observeSeries(seriesId),
        vodRepository.observeEpisodes(seriesId),
        status,
        season,
    ) { series, episodes, status, chosen ->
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
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SeriesDetailsUiState())

    init {
        load(force = false)
    }

    fun retry() = load(force = true)

    fun selectSeason(season: Int) {
        savedStateHandle[KEY_SEASON] = season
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
