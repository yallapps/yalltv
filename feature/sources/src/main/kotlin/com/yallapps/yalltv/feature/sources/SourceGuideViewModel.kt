package com.yallapps.yalltv.feature.sources

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.yallapps.yalltv.domain.model.EpgOverrideError
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.Source
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SourceGuideUiState(
    val loading: Boolean = true,
    val source: Source? = null,
    val sync: EpgSyncState = EpgSyncState.Idle,
    val url: String = "",
    val error: EpgOverrideError? = null,
    val saving: Boolean = false,
    /** Additional guide completing channels the main guide leaves empty. */
    val extraGuide: String? = null,
    val extraUrl: String = "",
    val extraError: EpgOverrideError? = null,
)

/** Per-source guide settings: automatic guide, custom XMLTV URL or file, manual refresh. */
@HiltViewModel
class SourceGuideViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    sourceRepository: SourceRepository,
    private val epgRepository: EpgRepository,
) : ViewModel() {

    private val sourceId = savedStateHandle.toRoute<SourceGuideRoute>().sourceId
    private val url = savedStateHandle.getStateFlow(KEY_URL, "")
    private val error = MutableStateFlow<EpgOverrideError?>(null)
    private val saving = MutableStateFlow(false)
    private val extraUrl = savedStateHandle.getStateFlow(KEY_EXTRA_URL, "")
    private val extraError = MutableStateFlow<EpgOverrideError?>(null)

    val uiState: StateFlow<SourceGuideUiState> = combine(
        sourceRepository.observeSources(),
        epgRepository.observeStates(),
        url,
        error,
        saving,
    ) { sources, states, url, error, saving ->
        SourceGuideUiState(
            loading = false,
            source = sources.firstOrNull { it.id == sourceId },
            sync = states[sourceId] ?: EpgSyncState.Idle,
            url = url,
            error = error,
            saving = saving,
        )
    }.combine(combine(epgRepository.observeExtraGuides(), extraUrl, extraError) { guides, url, error -> Triple(guides[sourceId], url, error) }) { state, (guide, url, error) ->
        state.copy(extraGuide = guide, extraUrl = url, extraError = error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SourceGuideUiState())

    fun onUrlChange(value: String) {
        savedStateHandle[KEY_URL] = value.trim().take(MAX_URL_LENGTH)
        error.value = null
    }

    fun saveUrl() = apply(url.value.ifBlank { null } ?: run { error.value = EpgOverrideError.INVALID_URL; return })

    fun onFilePicked(contentUri: String) = apply(contentUri)

    /** Back to the guide announced by the playlist or the Xtream server. */
    fun useAutomatic() = apply(null)

    fun refresh() = epgRepository.refresh(sourceId)

    fun onExtraUrlChange(value: String) {
        savedStateHandle[KEY_EXTRA_URL] = value.trim().take(MAX_URL_LENGTH)
        extraError.value = null
    }

    fun saveExtra() {
        val value = extraUrl.value.ifBlank { null } ?: run { extraError.value = EpgOverrideError.INVALID_URL; return }
        applyExtra(value)
    }

    fun removeExtra() = applyExtra(null)

    private fun applyExtra(location: String?) {
        if (saving.value) return
        saving.value = true
        viewModelScope.launch {
            val result = epgRepository.setExtraGuide(sourceId, location)
            extraError.value = result
            if (result == null) savedStateHandle[KEY_EXTRA_URL] = ""
            saving.value = false
        }
    }

    private fun apply(location: String?) {
        if (saving.value) return
        saving.value = true
        viewModelScope.launch {
            val result = epgRepository.setCustomGuide(sourceId, location)
            error.value = result
            if (result == null) savedStateHandle[KEY_URL] = ""
            saving.value = false
        }
    }

    private companion object {
        const val KEY_URL = "url"
        const val KEY_EXTRA_URL = "extra_url"
        const val MAX_URL_LENGTH = 2_048
    }
}
