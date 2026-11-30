package com.yallapps.yalltv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import com.yallapps.yalltv.core.designsystem.theme.YallAccent
import com.yallapps.yalltv.core.designsystem.theme.YallAppearance
import com.yallapps.yalltv.core.designsystem.theme.YallThemeMode

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    userPreferencesRepository: UserPreferencesRepository,
    device: com.yallapps.yalltv.domain.repository.DeviceCapabilities,
) : ViewModel() {

    /** Lighter animations on request, in memory-saving mode and on modest devices. */
    val reduceMotion: StateFlow<Boolean> = userPreferencesRepository.preferences
        .map { it.reduceMotion || it.memorySaver || device.tier == com.yallapps.yalltv.domain.repository.DeviceTier.MODEST }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Theme, accent colour and text size from Settings › Display. */
    val appearance: StateFlow<YallAppearance> = userPreferencesRepository.preferences
        .map { prefs ->
            YallAppearance(
                mode = YallThemeMode.valueOf(prefs.themeMode.name),
                accent = YallAccent.valueOf(prefs.accent.name),
                textScale = prefs.textSize.scale,
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, YallAppearance())
}
