package com.yallapps.yalltv.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.domain.model.AccentColor
import com.yallapps.yalltv.domain.model.LivePauseBuffer
import com.yallapps.yalltv.domain.model.TextSize
import com.yallapps.yalltv.domain.model.ThemeMode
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
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: AccentColor = AccentColor.VIOLET,
    val textSize: TextSize = TextSize.DEFAULT,
    val livePause: LivePauseBuffer = LivePauseBuffer.GB_1,
    val dns: com.yallapps.yalltv.domain.model.DnsProvider = com.yallapps.yalltv.domain.model.DnsProvider.SYSTEM,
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
            themeMode = preferences.themeMode,
            accent = preferences.accent,
            textSize = preferences.textSize,
            livePause = preferences.livePause,
            dns = preferences.dns,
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

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { userPreferencesRepository.setThemeMode(mode) }
    }

    fun setAccent(accent: AccentColor) {
        viewModelScope.launch { userPreferencesRepository.setAccent(accent) }
    }

    fun setTextSize(size: TextSize) {
        viewModelScope.launch { userPreferencesRepository.setTextSize(size) }
    }

    fun setDns(provider: com.yallapps.yalltv.domain.model.DnsProvider) {
        viewModelScope.launch { userPreferencesRepository.setDns(provider) }
    }

    fun setLivePause(buffer: LivePauseBuffer) {
        viewModelScope.launch { userPreferencesRepository.setLivePause(buffer) }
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
