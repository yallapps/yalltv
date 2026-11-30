package com.yallapps.yalltv.feature.settings.updates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.mobile.YallConfirmDialog
import com.yallapps.yalltv.core.designsystem.component.tv.TvConfirmDialog
import com.yallapps.yalltv.feature.settings.R

/**
 * App-wide update prompt, placed once next to the navigation graph. Runs the daily check at startup and,
 * when the user accepts, follows the download until the system installer opens.
 */
@Composable
fun UpdatePrompt(formFactor: FormFactor, viewModel: UpdateViewModel = hiltViewModel()) {
    val offered by viewModel.prompt.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var following by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.checkOnStartup() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LaunchedEffect(state) { if (state is UpdateState.Installing) following = false }

    val update = offered
    val content: DialogContent? = when {
        update != null -> DialogContent(
            title = stringResource(R.string.update_available_title),
            message = stringResource(R.string.update_available_message, update.versionName) +
                (if (update.required) "\n\n" + stringResource(R.string.update_required_message) else "") +
                update.notes.take(NOTES_MAX).let { if (it.isBlank()) "" else "\n\n$it" },
            confirm = stringResource(R.string.update_action_update),
            // A required update has no "Later" button, and Back does not close it.
            dismiss = if (update.required) null else stringResource(R.string.update_action_later),
            onConfirm = {
                following = true
                viewModel.update(update)
            },
            onDismiss = if (update.required) ({}) else viewModel::dismissPrompt,
        )
        !following -> null
        else -> when (val current = state) {
            is UpdateState.Downloading -> DialogContent(
                title = stringResource(R.string.update_available_title),
                message = stringResource(R.string.update_downloading, (current.progress * 100).toInt()),
                confirm = stringResource(R.string.update_action_hide),
                dismiss = stringResource(R.string.update_action_hide),
                onConfirm = { following = false },
                onDismiss = { following = false },
            )
            is UpdateState.DownloadFailed -> DialogContent(
                title = stringResource(R.string.update_available_title),
                message = stringResource(if (current.checksumMismatch) R.string.update_checksum_failed else R.string.update_download_failed),
                confirm = stringResource(R.string.update_action_retry),
                dismiss = stringResource(R.string.update_action_close),
                onConfirm = { viewModel.update(current.update) },
                onDismiss = { following = false },
            )
            is UpdateState.NeedsPermission -> DialogContent(
                title = stringResource(R.string.update_permission_title),
                message = stringResource(R.string.update_permission_message),
                confirm = stringResource(R.string.update_action_install),
                dismiss = stringResource(R.string.update_action_later),
                onConfirm = viewModel::retryInstall,
                onDismiss = { following = false },
            )
            is UpdateState.InstallFailed -> DialogContent(
                title = stringResource(R.string.update_available_title),
                message = stringResource(R.string.update_install_failed),
                confirm = stringResource(R.string.update_action_retry),
                dismiss = stringResource(R.string.update_action_close),
                onConfirm = viewModel::retryInstall,
                onDismiss = { following = false },
            )
            else -> null
        }
    }

    content ?: return
    when (formFactor) {
        FormFactor.TV -> TvConfirmDialog(
            title = content.title,
            message = content.message,
            confirmLabel = content.confirm,
            dismissLabel = content.dismiss,
            onConfirm = content.onConfirm,
            onDismiss = content.onDismiss,
        )
        FormFactor.MOBILE -> YallConfirmDialog(
            title = content.title,
            message = content.message,
            confirmLabel = content.confirm,
            dismissLabel = content.dismiss,
            onConfirm = content.onConfirm,
            onDismiss = content.onDismiss,
        )
    }
}

/** Subtitle of the "Updates" row in Settings. */
@Composable
internal fun UpdateState.summary(): String = when (this) {
    UpdateState.Idle -> stringResource(R.string.update_row_idle)
    UpdateState.Checking -> stringResource(R.string.update_row_checking)
    UpdateState.UpToDate -> stringResource(R.string.update_row_up_to_date)
    UpdateState.CheckFailed -> stringResource(R.string.update_row_check_failed)
    is UpdateState.Available -> stringResource(R.string.update_row_available, update.versionName)
    is UpdateState.Downloading -> stringResource(R.string.update_downloading, (progress * 100).toInt())
    is UpdateState.DownloadFailed -> stringResource(if (checksumMismatch) R.string.update_checksum_failed else R.string.update_download_failed)
    is UpdateState.NeedsPermission -> stringResource(R.string.update_permission_message)
    is UpdateState.Installing -> stringResource(R.string.update_row_installing)
    is UpdateState.InstallFailed -> stringResource(R.string.update_install_failed)
}

private class DialogContent(
    val title: String,
    val message: String,
    val confirm: String,
    /** null = no dismiss button. */
    val dismiss: String?,
    val onConfirm: () -> Unit,
    val onDismiss: () -> Unit,
)

private const val NOTES_MAX = 600
