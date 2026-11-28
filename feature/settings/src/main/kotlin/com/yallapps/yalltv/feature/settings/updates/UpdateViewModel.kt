package com.yallapps.yalltv.feature.settings.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.AppUpdate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(private val coordinator: UpdateCoordinator) : ViewModel() {

    val state: StateFlow<UpdateState> = coordinator.state
    val prompt: StateFlow<AppUpdate?> = coordinator.prompt
    val autoCheck: StateFlow<Boolean> = coordinator.autoCheck
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun checkOnStartup() = coordinator.checkOnStartup()

    fun onResume() = coordinator.onAppResumed()

    fun setAutoCheck(enabled: Boolean) = coordinator.setAutoCheck(enabled)

    fun update(update: AppUpdate) {
        coordinator.hidePrompt()
        coordinator.startUpdate(update)
    }

    fun dismissPrompt() = coordinator.dismissPrompt()

    fun retryInstall() = coordinator.retryInstall()

    /** The single "Updates" row in Settings: its action depends on where the flow stands. */
    fun onRowClick() {
        when (val current = state.value) {
            UpdateState.Idle, UpdateState.UpToDate, UpdateState.CheckFailed -> coordinator.checkNow()
            is UpdateState.Available -> coordinator.startUpdate(current.update)
            is UpdateState.DownloadFailed -> coordinator.startUpdate(current.update)
            is UpdateState.NeedsPermission, is UpdateState.Installing, is UpdateState.InstallFailed -> coordinator.retryInstall()
            UpdateState.Checking, is UpdateState.Downloading -> Unit
        }
    }
}
