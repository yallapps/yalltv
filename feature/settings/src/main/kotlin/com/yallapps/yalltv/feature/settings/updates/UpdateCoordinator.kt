package com.yallapps.yalltv.feature.settings.updates

import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.domain.model.AppUpdate
import com.yallapps.yalltv.domain.model.UpdateCheckResult
import com.yallapps.yalltv.domain.model.UpdateDownloadResult
import com.yallapps.yalltv.domain.repository.UpdateInstaller
import com.yallapps.yalltv.domain.repository.UpdateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateState
    data class DownloadFailed(val update: AppUpdate, val checksumMismatch: Boolean) : UpdateState
    /** Verified APK waiting for the user to allow installs from YallTV. */
    data class NeedsPermission(val update: AppUpdate, val path: String) : UpdateState
    /** The system installer was opened. */
    data class Installing(val update: AppUpdate, val path: String) : UpdateState
    data class InstallFailed(val update: AppUpdate, val path: String) : UpdateState
}

/**
 * One update flow for the whole app (startup prompt and Settings share it), running in the application
 * scope so a download survives navigation.
 */
@Singleton
class UpdateCoordinator @Inject constructor(
    private val repository: UpdateRepository,
    private val installer: UpdateInstaller,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    private val mutablePrompt = MutableStateFlow<AppUpdate?>(null)

    /** Update offered by the startup prompt, if any. */
    val prompt: StateFlow<AppUpdate?> = mutablePrompt.asStateFlow()

    val autoCheck: Flow<Boolean> = repository.autoCheck

    private var job: Job? = null
    private val busy get() = job?.isActive == true

    /**
     * Daily silent check; offers the update once per version (until the user says "Later"). A required update
     * (installed build below the minimum supported version) is offered even if it was postponed before.
     */
    fun checkOnStartup() {
        if (busy || mutableState.value != UpdateState.Idle) return
        job = scope.launch {
            if (!repository.isAutoCheckDue()) return@launch
            val result = repository.check()
            if (result is UpdateCheckResult.Available) {
                mutableState.value = UpdateState.Available(result.update)
                val update = result.update
                if (update.required || update.versionCode != repository.dismissedVersionCode()) mutablePrompt.value = update
            }
        }
    }

    fun checkNow() {
        if (busy) return
        job = scope.launch {
            mutableState.value = UpdateState.Checking
            mutableState.value = when (val result = repository.check()) {
                UpdateCheckResult.UpToDate -> UpdateState.UpToDate
                UpdateCheckResult.Failed -> UpdateState.CheckFailed
                is UpdateCheckResult.Available -> UpdateState.Available(result.update)
            }
        }
    }

    fun startUpdate(update: AppUpdate) {
        if (busy) return
        job = scope.launch {
            mutableState.value = UpdateState.Downloading(update, 0f)
            when (val result = repository.download(update) { mutableState.value = UpdateState.Downloading(update, it) }) {
                is UpdateDownloadResult.Ready -> install(update, result.path)
                UpdateDownloadResult.ChecksumMismatch -> mutableState.value = UpdateState.DownloadFailed(update, checksumMismatch = true)
                UpdateDownloadResult.Failed -> mutableState.value = UpdateState.DownloadFailed(update, checksumMismatch = false)
            }
        }
    }

    /** Opens the installer again (after the permission was granted, or if it was closed). */
    fun retryInstall() {
        when (val current = mutableState.value) {
            is UpdateState.NeedsPermission -> install(current.update, current.path)
            is UpdateState.Installing -> install(current.update, current.path)
            is UpdateState.InstallFailed -> install(current.update, current.path)
            else -> Unit
        }
    }

    /** Back from the system settings: continue by itself once installs are allowed. */
    fun onAppResumed() {
        val current = mutableState.value
        if (current is UpdateState.NeedsPermission && installer.canInstall()) install(current.update, current.path)
    }

    /** "Later". Ignored for a required update, which cannot be postponed. */
    fun dismissPrompt() {
        val update = mutablePrompt.value ?: return
        if (update.required) return
        mutablePrompt.value = null
        scope.launch { repository.dismiss(update.versionCode) }
    }

    fun hidePrompt() {
        mutablePrompt.value = null
    }

    fun setAutoCheck(enabled: Boolean) {
        scope.launch { repository.setAutoCheck(enabled) }
    }

    private fun install(update: AppUpdate, path: String) {
        if (!installer.canInstall()) {
            mutableState.value = UpdateState.NeedsPermission(update, path)
            installer.openInstallPermissionSettings()
            return
        }
        mutableState.value = if (installer.install(path)) UpdateState.Installing(update, path) else UpdateState.InstallFailed(update, path)
    }
}
