package com.yallapps.yalltv.feature.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.ParentalCategory
import com.yallapps.yalltv.domain.model.ParentalSettings
import com.yallapps.yalltv.domain.model.PinCheck
import com.yallapps.yalltv.domain.model.PinError
import com.yallapps.yalltv.domain.repository.ParentalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which PIN step is on screen. */
sealed interface PinStep {
    /** Unlock with the current PIN before changing anything. */
    data class Unlock(val attemptsLeft: Int? = null, val lockedOut: Boolean = false) : PinStep

    /** Choose a new PIN, then confirm it. */
    data object Choose : PinStep
    data class Confirm(val first: String, val mismatch: Boolean = false) : PinStep
}

data class ParentalUiState(
    val loading: Boolean = true,
    val settings: ParentalSettings = ParentalSettings(pinSet = false, hideAdult = false),
    val unlocked: Boolean = false,
    val categories: List<ParentalCategory> = emptyList(),
    val pinStep: PinStep? = null,
    val error: PinError? = null,
) {
    /** Settings are editable once unlocked, or while no PIN protects them. */
    val editable: Boolean get() = !settings.pinSet || unlocked
}

@HiltViewModel
class ParentalViewModel @Inject constructor(private val parental: ParentalRepository) : ViewModel() {

    private val pinStep = MutableStateFlow<PinStep?>(null)
    private val error = MutableStateFlow<PinError?>(null)

    val uiState: StateFlow<ParentalUiState> = combine(
        parental.observeSettings(),
        parental.unlocked,
        parental.observeCategories(),
        pinStep,
        error,
    ) { settings, unlocked, categories, step, error ->
        ParentalUiState(loading = false, settings = settings, unlocked = unlocked, categories = categories, pinStep = step, error = error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ParentalUiState())

    fun startUnlock() {
        pinStep.value = PinStep.Unlock()
    }

    /** Set or change the PIN: asks the current one first when needed. */
    fun startChangePin() {
        pinStep.value = if (uiState.value.editable) PinStep.Choose else PinStep.Unlock()
    }

    fun cancelPin() {
        pinStep.value = null
    }

    fun onPinEntered(pin: String) {
        when (val step = pinStep.value) {
            is PinStep.Unlock -> viewModelScope.launch {
                pinStep.value = when (val check = parental.verify(pin)) {
                    PinCheck.Accepted -> null
                    is PinCheck.Rejected -> PinStep.Unlock(attemptsLeft = check.attemptsLeft)
                    is PinCheck.LockedOut -> PinStep.Unlock(lockedOut = true)
                }
            }
            PinStep.Choose -> pinStep.value = PinStep.Confirm(pin)
            is PinStep.Confirm -> if (pin != step.first) {
                pinStep.value = PinStep.Confirm(step.first, mismatch = true)
            } else {
                viewModelScope.launch {
                    error.value = parental.setPin(pin)
                    pinStep.value = null
                }
            }
            null -> Unit
        }
    }

    fun removePin() = perform { parental.removePin() }

    fun setHideAdult(hide: Boolean) = perform { parental.setHideAdult(hide) }

    fun setCategoryLocked(categoryId: Long, locked: Boolean) = perform { parental.setCategoryLocked(categoryId, locked) }

    fun lock() = parental.lockSession()

    private fun perform(action: suspend () -> PinError?) {
        viewModelScope.launch { error.value = action() }
    }
}
