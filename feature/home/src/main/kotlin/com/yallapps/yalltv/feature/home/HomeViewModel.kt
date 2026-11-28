package com.yallapps.yalltv.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.repository.LiveRepository
import com.yallapps.yalltv.domain.repository.ProfileRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.VodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(
        val sourceCount: Int,
        val recent: List<LiveChannel> = emptyList(),
        val continueWatching: List<ContinueWatchingItem> = emptyList(),
        val profile: Profile? = null,
        val profileCount: Int = 1,
        /** Simple mode for the active profile: six large tiles instead of the full Home. */
        val simpleMode: Boolean = false,
    ) : HomeUiState
}

/** Shortcuts offered on Home; the app shell maps them to destinations. */
enum class HomeShortcut { LIVE, GUIDE, MOVIES, SERIES, SOURCES, SUPPORT, PROFILES, SEARCH, SETTINGS }

@HiltViewModel
class HomeViewModel @Inject constructor(
    sourceRepository: SourceRepository,
    liveRepository: LiveRepository,
    vodRepository: VodRepository,
    profileRepository: ProfileRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        sourceRepository.observeSources(),
        liveRepository.observeRecent(RECENT_ON_HOME),
        vodRepository.observeContinueWatching(CONTINUE_ON_HOME),
        combine(profileRepository.observeActive(), profileRepository.observeProfiles()) { active, all -> active to all.size },
        userPreferencesRepository.preferences,
    ) { sources, recent, continueWatching, (profile, profileCount), prefs ->
        HomeUiState.Ready(
            sourceCount = sources.size,
            recent = recent,
            continueWatching = continueWatching,
            profile = profile,
            profileCount = profileCount,
            simpleMode = profile.id in prefs.simpleModeProfiles,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    private companion object {
        const val RECENT_ON_HOME = 12
        const val CONTINUE_ON_HOME = 20
    }
}
