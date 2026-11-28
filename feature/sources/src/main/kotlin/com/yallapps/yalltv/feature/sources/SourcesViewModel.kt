package com.yallapps.yalltv.feature.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.Source
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.SourceSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SourceItem(val source: Source, val importState: ImportState, val guideState: EpgSyncState = EpgSyncState.Idle)

data class SourcesUiState(
    val loading: Boolean = true,
    val items: List<SourceItem> = emptyList(),
)

@HiltViewModel
class SourcesViewModel @Inject constructor(
    private val sourceRepository: SourceRepository,
    private val syncManager: SourceSyncManager,
    epgRepository: EpgRepository,
) : ViewModel() {

    val uiState: StateFlow<SourcesUiState> = combine(
        sourceRepository.observeSources(),
        syncManager.observe(),
        epgRepository.observeStates(),
    ) { sources, states, guides ->
        SourcesUiState(
            loading = false,
            items = sources.map { SourceItem(it, states[it.id] ?: ImportState.Idle, guides[it.id] ?: EpgSyncState.Idle) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SourcesUiState())

    fun refresh(sourceId: Long) = syncManager.refresh(sourceId)

    fun cancelImport(sourceId: Long) = syncManager.cancel(sourceId)

    fun delete(sourceId: Long) {
        viewModelScope.launch { sourceRepository.delete(sourceId) }
    }
}
