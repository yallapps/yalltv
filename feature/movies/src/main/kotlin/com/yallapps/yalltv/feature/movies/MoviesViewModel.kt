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

data class MoviesUiState(
    val loading: Boolean = true,
    val hasSources: Boolean = false,
    val importing: Boolean = false,
    val categories: List<VodCategory> = emptyList(),
    /** null = all movies. */
    val selected: Long? = null,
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

    val uiState: StateFlow<MoviesUiState> = combine(
        sourceRepository.observeSources(),
        syncManager.observe(),
        vodRepository.observeMovieCategories(),
        selected,
    ) { sources, sync, categories, selected ->
        MoviesUiState(
            loading = false,
            hasSources = sources.isNotEmpty(),
            importing = sync.values.any { it is ImportState.Running },
            categories = categories,
            selected = selected,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoviesUiState())

    val movies: Flow<PagingData<Movie>> = selected.flatMapLatest { vodRepository.pagedMovies(it) }.cachedIn(viewModelScope)

    fun select(categoryId: Long?) {
        savedStateHandle[KEY_CATEGORY] = categoryId
    }

    private companion object {
        const val KEY_CATEGORY = "category"
    }
}

data class MovieDetailsUiState(val loading: Boolean = true, val movie: Movie? = null)

@HiltViewModel
class MovieDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val vodRepository: VodRepository,
) : ViewModel() {

    private val movieId = savedStateHandle.toRoute<MovieDetailsRoute>().movieId

    val uiState: StateFlow<MovieDetailsUiState> = vodRepository.observeMovie(movieId)
        .map { MovieDetailsUiState(loading = false, movie = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MovieDetailsUiState())

    init {
        // Plot and duration are fetched on demand from Xtream panels; best effort.
        viewModelScope.launch { vodRepository.loadMovieDetails(movieId) }
    }

    fun clearProgress() {
        viewModelScope.launch { vodRepository.clearProgress(ContentType.MOVIE, movieId) }
    }
}
