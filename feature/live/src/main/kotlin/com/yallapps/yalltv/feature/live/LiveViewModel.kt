package com.yallapps.yalltv.feature.live

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.ChannelFilterCodec
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.domain.model.NowNext
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.LiveRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.SourceSyncManager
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

data class LiveUiState(
    val loading: Boolean = true,
    val hasSources: Boolean = false,
    val importing: Boolean = false,
    val categories: List<LiveCategory> = emptyList(),
    val selected: ChannelFilter = ChannelFilter.All,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LiveViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val liveRepository: LiveRepository,
    sourceRepository: SourceRepository,
    syncManager: SourceSyncManager,
    private val epgRepository: EpgRepository,
    clock: Clock,
) : ViewModel() {

    private val ticker = minuteTicker(clock).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** Programme on air and the next one for a channel row; refreshed every 30 s. */
    internal fun onAir(channelId: Long): Flow<OnAir> = ticker.flatMapLatest { now ->
        epgRepository.observeSchedule(channelId, now, now + NOW_NEXT_WINDOW_MILLIS).map { OnAir(NowNext.from(it, now), now) }
    }.distinctUntilChanged()

    private val initialFilter: ChannelFilter = runCatching { savedStateHandle.toRoute<LiveRoute>() }.getOrNull()
        ?.categoryId?.let { ChannelFilter.Category(it) } ?: ChannelFilter.All

    private val selectedFilter: StateFlow<ChannelFilter> = savedStateHandle
        .getStateFlow(KEY_FILTER, ChannelFilterCodec.encode(initialFilter))
        .map { ChannelFilterCodec.decode(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialFilter)

    val uiState: StateFlow<LiveUiState> = combine(
        sourceRepository.observeSources(),
        syncManager.observe(),
        liveRepository.observeCategories(),
        selectedFilter,
    ) { sources, sync, categories, selected ->
        LiveUiState(
            loading = false,
            hasSources = sources.isNotEmpty(),
            importing = sync.values.any { it is ImportState.Running },
            categories = categories,
            selected = selected,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveUiState())

    val channels: Flow<PagingData<LiveChannel>> = selectedFilter
        .flatMapLatest { liveRepository.pagedChannels(it) }
        .cachedIn(viewModelScope)

    fun select(filter: ChannelFilter) {
        savedStateHandle[KEY_FILTER] = ChannelFilterCodec.encode(filter)
    }

    fun toggleFavorite(channel: LiveChannel) {
        viewModelScope.launch { liveRepository.setFavorite(channel.id, !channel.isFavorite) }
    }

    private companion object {
        const val KEY_FILTER = "filter"
        const val NOW_NEXT_WINDOW_MILLIS = 12L * 60 * 60 * 1000
    }
}
