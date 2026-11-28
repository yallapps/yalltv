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

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val reduceMotion: StateFlow<Boolean> = userPreferencesRepository.preferences
        .map { it.reduceMotion }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
}
