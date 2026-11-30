package com.yallapps.yalltv.feature.search

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filterNotNull
import com.yallapps.yalltv.domain.repository.PhoneRemoteService
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.Movie
import com.yallapps.yalltv.domain.model.ProgrammeMatch
import com.yallapps.yalltv.domain.model.Series
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.LiveRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.VodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Unified results: live channels and categories, movies, series and upcoming programmes. */
data class SearchSections(
    val query: String,
    val channels: List<LiveChannel> = emptyList(),
    val categories: List<LiveCategory> = emptyList(),
    val movies: List<Movie> = emptyList(),
    val series: List<Series> = emptyList(),
    val programmes: List<ProgrammeMatch> = emptyList(),
) {
    val isEmpty: Boolean get() = channels.isEmpty() && categories.isEmpty() && movies.isEmpty() && series.isEmpty() && programmes.isEmpty()
}

data class SearchUiState(
    val query: String = "",
    val hasSources: Boolean = true,
    val results: SearchSections? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    liveRepository: LiveRepository,
    vodRepository: VodRepository,
    epgRepository: EpgRepository,
    sourceRepository: SourceRepository,
    clock: Clock,
    /** Searches typed on the phone remote; null in tests. */
    private val remote: PhoneRemoteService? = null,
) : ViewModel() {

    init {
        remote?.let { service ->
            viewModelScope.launch {
                service.pendingSearch.filterNotNull().collect { text ->
                    onQueryChange(text)
                    service.consumeSearch()
                }
            }
        }
    }

    private val query: StateFlow<String> = savedStateHandle.getStateFlow(KEY_QUERY, "")

    private val results = query
        .debounce(DEBOUNCE_MS)
        .map { it.trim() }
        .distinctUntilChanged()
        .flatMapLatest { text ->
            combine(
                liveRepository.search(text, RESULT_LIMIT),
                vodRepository.search(text, RESULT_LIMIT),
                epgRepository.search(text, clock.nowEpochMillis(), PROGRAMME_LIMIT),
            ) { live, vod, programmes ->
                SearchSections(text, live.channels, live.categories, vod.movies, vod.series, programmes)
            }
        }

    val uiState: StateFlow<SearchUiState> = combine(query, results, sourceRepository.observeSources()) { query, results, sources ->
        SearchUiState(query = query, hasSources = sources.isNotEmpty(), results = results.takeIf { query.trim().length >= 2 })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onQueryChange(value: String) {
        savedStateHandle[KEY_QUERY] = value.take(MAX_QUERY_LENGTH)
    }

    private companion object {
        const val KEY_QUERY = "query"
        const val DEBOUNCE_MS = 250L
        const val RESULT_LIMIT = 100
        const val PROGRAMME_LIMIT = 50
        const val MAX_QUERY_LENGTH = 100
    }
}
