package com.yallapps.yalltv.feature.movies

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.Movie
import com.yallapps.yalltv.domain.model.VodCategory
import com.yallapps.yalltv.domain.model.VodFilter
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.SourceSyncManager
import com.yallapps.yalltv.domain.repository.VodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.yallapps.yalltv.domain.model.DownloadItem
import com.yallapps.yalltv.domain.model.DownloadStatus
import com.yallapps.yalltv.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

data class MoviesUiState(
    val loading: Boolean = true,
    val hasSources: Boolean = false,
    val importing: Boolean = false,
    val categories: List<VodCategory> = emptyList(),
    /** null = all movies. */
    val selected: Long? = null,
    val filter: VodFilter = VodFilter(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MoviesViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val vodRepository: VodRepository,
    sourceRepository: SourceRepository,
    syncManager: SourceSyncManager,
) : ViewModel() {

    private val selected: StateFlow<Long?> = savedStateHandle.getStateFlow<Long?>(KEY_CATEGORY, null)
    private val filter: StateFlow<VodFilter> = savedStateHandle.getStateFlow<String?>(KEY_FILTER, null)
        .map(VodFilter::decode)
        .stateIn(viewModelScope, SharingStarted.Eagerly, VodFilter.decode(savedStateHandle[KEY_FILTER]))

    val uiState: StateFlow<MoviesUiState> = combine(
        sourceRepository.observeSources(),
        syncManager.observe(),
        vodRepository.observeMovieCategories(),
        selected,
        filter,
    ) { sources, sync, categories, selected, filter ->
        MoviesUiState(
            loading = false,
            hasSources = sources.isNotEmpty(),
            importing = sync.values.any { it is ImportState.Running },
            categories = categories,
            selected = selected,
            filter = filter,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoviesUiState())

    val movies: Flow<PagingData<Movie>> = combine(selected, filter) { category, filter -> category to filter }
        .flatMapLatest { (category, filter) -> vodRepository.pagedMovies(category, filter) }.cachedIn(viewModelScope)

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

data class MovieDetailsUiState(val loading: Boolean = true, val movie: Movie? = null, val download: DownloadItem? = null, val downloadFailed: Boolean = false)

@HiltViewModel
class MovieDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val vodRepository: VodRepository,
    private val downloads: DownloadRepository,
) : ViewModel() {

    private val movieId = savedStateHandle.toRoute<MovieDetailsRoute>().movieId
    private val downloadFailed = MutableStateFlow(false)

    val uiState: StateFlow<MovieDetailsUiState> = combine(
        vodRepository.observeMovie(movieId),
        downloads.downloads.map { list -> list.firstOrNull { it.type == ContentType.MOVIE && it.contentId == movieId } },
        downloadFailed,
    ) { movie, download, failed -> MovieDetailsUiState(loading = false, movie = movie, download = download, downloadFailed = failed) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MovieDetailsUiState())

    /** Download / pause / resume / delete, depending on where the download stands. */
    fun onDownload() {
        val movie = uiState.value.movie ?: return
        val current = uiState.value.download
        when (current?.status) {
            null, DownloadStatus.FAILED -> viewModelScope.launch {
                if (current != null) downloads.remove(ContentType.MOVIE, movieId)
                downloadFailed.value = !downloads.start(ContentType.MOVIE, movieId, movie.name, movie.year?.toString(), movie.posterUrl)
            }
            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> downloads.pause(ContentType.MOVIE, movieId)
            DownloadStatus.PAUSED -> downloads.resume(ContentType.MOVIE, movieId)
            DownloadStatus.COMPLETED -> downloads.remove(ContentType.MOVIE, movieId)
        }
    }

    init {
        // Plot and duration are fetched on demand from Xtream panels; best effort.
        viewModelScope.launch { vodRepository.loadMovieDetails(movieId) }
    }

    fun clearProgress() {
        viewModelScope.launch { vodRepository.clearProgress(ContentType.MOVIE, movieId) }
    }
}
