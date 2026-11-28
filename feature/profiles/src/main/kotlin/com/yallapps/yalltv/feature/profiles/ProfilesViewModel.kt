package com.yallapps.yalltv.feature.profiles

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.model.ProfileEditResult
import com.yallapps.yalltv.domain.model.ProfileError
import com.yallapps.yalltv.domain.model.PinCheck
import com.yallapps.yalltv.domain.repository.ParentalRepository
import com.yallapps.yalltv.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfilesUiState(
    val loading: Boolean = true,
    val profiles: List<Profile> = emptyList(),
    val activeId: Long? = null,
    /** Set once a profile was chosen: the screen closes. */
    val selected: Long? = null,
    /** Leaving a kids profile for another profile asks for the parental PIN. */
    val pinFor: PendingSwitch? = null,
    /** Profile management is protected by the PIN while a kids profile is active. */
    val manageLocked: Boolean = false,
) {
    val canAdd: Boolean get() = profiles.size < Profile.MAX_PROFILES
}

data class PendingSwitch(val profileId: Long, val attemptsLeft: Int? = null, val lockedOut: Boolean = false)

/** "Who's watching?" picker and profile management list. */
@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val parental: ParentalRepository,
) : ViewModel() {

    private val selected = MutableStateFlow<Long?>(null)
    private val pending = MutableStateFlow<PendingSwitch?>(null)

    val uiState: StateFlow<ProfilesUiState> = combine(
        profileRepository.observeProfiles(),
        profileRepository.observeActive(),
        selected,
        pending,
        combine(parental.observeSettings(), parental.unlocked) { settings, unlocked -> settings.pinSet && !unlocked },
    ) { profiles, active, selected, pending, pinLocked ->
        ProfilesUiState(
            loading = false,
            profiles = profiles,
            activeId = active.id,
            selected = selected,
            pinFor = pending,
            manageLocked = active.isKid && pinLocked,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfilesUiState())

    fun select(profileId: Long) {
        val state = uiState.value
        val active = state.profiles.firstOrNull { it.id == state.activeId }
        val target = state.profiles.firstOrNull { it.id == profileId } ?: return
        viewModelScope.launch {
            val pinSet = parental.observeSettings().first().pinSet
            if (active?.isKid == true && !target.isKid && pinSet && !parental.unlocked.value) {
                pending.value = PendingSwitch(profileId)
            } else {
                switch(target.id, target.isKid)
            }
        }
    }

    fun submitPin(pin: String) {
        val target = pending.value ?: return
        viewModelScope.launch {
            when (val check = parental.verify(pin)) {
                PinCheck.Accepted -> {
                    pending.value = null
                    if (target.profileId != NO_SWITCH) switch(target.profileId, kid = false)
                }
                is PinCheck.Rejected -> pending.value = target.copy(attemptsLeft = check.attemptsLeft, lockedOut = false)
                is PinCheck.LockedOut -> pending.value = target.copy(lockedOut = true)
            }
        }
    }

    /** Unlocks profile management (no profile switch). */
    fun unlockManagement() {
        pending.value = PendingSwitch(NO_SWITCH)
    }

    fun cancelPin() {
        pending.value = null
    }

    private companion object {
        const val NO_SWITCH = -1L
    }

    private suspend fun switch(profileId: Long, kid: Boolean) {
        profileRepository.switchTo(profileId)
        // Entering a kids profile ends any parental unlock.
        if (kid) parental.lockSession()
        selected.value = profileId
    }
}

data class EditProfileUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val isKid: Boolean = false,
    val colorIndex: Int = 0,
    val canDelete: Boolean = false,
    val error: ProfileError? = null,
    val saving: Boolean = false,
    /** True once saved or deleted: the screen closes. */
    val done: Boolean = false,
)

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val profileId: Long? = savedStateHandle.toRoute<EditProfileRoute>().profileId

    private val state = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = state

    init {
        viewModelScope.launch {
            val profiles = profileRepository.observeProfiles().first()
            val profile = profiles.firstOrNull { it.id == profileId }
            state.value = if (profile == null) {
                EditProfileUiState(loading = false, isNew = true, colorIndex = profiles.size % Profile.COLOR_COUNT)
            } else {
                EditProfileUiState(
                    loading = false,
                    isNew = false,
                    name = profile.name,
                    isKid = profile.isKid,
                    colorIndex = profile.colorIndex,
                    canDelete = profiles.size > 1,
                )
            }
        }
    }

    fun onNameChange(value: String) = state.update { it.copy(name = value.take(Profile.MAX_NAME_LENGTH + 5), error = null) }

    fun onKidChange(value: Boolean) = state.update { it.copy(isKid = value) }

    fun onColorChange(index: Int) = state.update { it.copy(colorIndex = index.mod(Profile.COLOR_COUNT)) }

    fun save() {
        val current = state.value
        if (current.saving) return
        state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = if (profileId == null) {
                profileRepository.create(current.name, current.isKid, current.colorIndex)
            } else {
                profileRepository.update(profileId, current.name, current.isKid, current.colorIndex)
            }
            state.update {
                when (result) {
                    is ProfileEditResult.Saved -> it.copy(saving = false, done = true)
                    is ProfileEditResult.Invalid -> it.copy(saving = false, error = result.error)
                }
            }
        }
    }

    fun delete() {
        val id = profileId ?: return
        viewModelScope.launch {
            val error = profileRepository.delete(id)
            state.update { if (error == null) it.copy(done = true) else it.copy(error = error) }
        }
    }
}
