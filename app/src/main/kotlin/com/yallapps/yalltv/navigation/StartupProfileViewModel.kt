package com.yallapps.yalltv.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.StartScreen
import com.yallapps.yalltv.domain.repository.ParentalRepository
import com.yallapps.yalltv.domain.repository.PersonalizationRepository
import com.yallapps.yalltv.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * App-start behaviour (activity scoped): asks "Who's watching?" when several profiles exist, then
 * opens the profile's start screen. Also drops the parental unlock when the app goes to background.
 */
@HiltViewModel
class StartupProfileViewModel @Inject constructor(
    profileRepository: ProfileRepository,
    private val parentalRepository: ParentalRepository,
    private val personalizationRepository: PersonalizationRepository,
) : ViewModel() {

    private val ask = MutableStateFlow(false)
    val askProfile: StateFlow<Boolean> = ask

    private val start = MutableStateFlow<StartScreen?>(null)

    /** Non-null when the shell should open this screen (then call [startConsumed]). */
    val startScreen: StateFlow<StartScreen?> = start

    init {
        viewModelScope.launch {
            if (profileRepository.observeProfiles().first().size > 1) ask.value = true else emitStartScreen()
        }
    }

    fun onBackground() = parentalRepository.lockSession()

    fun consumed() {
        ask.value = false
    }

    /** A profile was chosen in the picker: open its start screen. */
    fun profileChosen() {
        viewModelScope.launch { emitStartScreen() }
    }

    fun startConsumed() {
        start.value = null
    }

    private suspend fun emitStartScreen() {
        val screen = personalizationRepository.observePreferences().first().startScreen
        if (screen != StartScreen.HOME) start.value = screen
    }
}
