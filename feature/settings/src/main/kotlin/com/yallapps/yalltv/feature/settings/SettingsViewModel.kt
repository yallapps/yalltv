package com.yallapps.yalltv.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import com.yallapps.yalltv.domain.usecase.ClearLocalDataUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ClearDataStatus { Idle, InProgress, Done, Failed }

data class SettingsUiState(
    val reduceMotion: Boolean = false,
    val versionName: String = "",
    val versionCode: Int = 0,
    val clearDataStatus: ClearDataStatus = ClearDataStatus.Idle,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val clearLocalData: ClearLocalDataUseCase,
    buildInfo: AppBuildInfo,
) : ViewModel() {

    private val clearDataStatus = MutableStateFlow(ClearDataStatus.Idle)

    val uiState: StateFlow<SettingsUiState> = combine(
        userPreferencesRepository.preferences,
        clearDataStatus,
    ) { preferences, clearStatus ->
        SettingsUiState(
            reduceMotion = preferences.reduceMotion,
            versionName = buildInfo.versionName,
            versionCode = buildInfo.versionCode,
            clearDataStatus = clearStatus,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(versionName = buildInfo.versionName, versionCode = buildInfo.versionCode),
    )

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setReduceMotion(enabled) }
    }

    fun clearAllLocalData() {
        if (clearDataStatus.value == ClearDataStatus.InProgress) return
        clearDataStatus.value = ClearDataStatus.InProgress
        viewModelScope.launch {
            clearDataStatus.value = try {
                clearLocalData()
                ClearDataStatus.Done
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ClearDataStatus.Failed
            }
        }
    }

    fun acknowledgeClearDataStatus() {
        if (clearDataStatus.value != ClearDataStatus.InProgress) clearDataStatus.value = ClearDataStatus.Idle
    }
}
