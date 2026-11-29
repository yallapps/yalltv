package com.yallapps.yalltv.feature.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.mobile.YallConfirmDialog
import com.yallapps.yalltv.core.designsystem.component.tv.TvConfirmDialog
import com.yallapps.yalltv.domain.model.Reminder
import com.yallapps.yalltv.domain.repository.ReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReminderPromptViewModel @Inject constructor(repository: ReminderRepository) : ViewModel() {
    private val current = MutableStateFlow<Reminder?>(null)

    /** The programme that is starting, while the prompt is shown. */
    val prompt: StateFlow<Reminder?> = current.asStateFlow()

    init {
        viewModelScope.launch { repository.due.collect { current.value = it } }
    }

    fun dismiss() {
        current.value = null
    }
}

/**
 * App-wide prompt shown when a reminded programme starts while YallTV is open (on TV, notifications
 * are mostly hidden, so this is the reminder people actually see). Placed once next to the nav graph.
 */
@Composable
fun ReminderPrompt(formFactor: FormFactor, onWatch: (channelId: Long) -> Unit, viewModel: ReminderPromptViewModel = hiltViewModel()) {
    val reminder by viewModel.prompt.collectAsStateWithLifecycle()
    val due = reminder ?: return
    val title = stringResource(R.string.feature_guide_reminder_title)
    val message = stringResource(R.string.feature_guide_reminder_message, due.programmeTitle, due.channelName)
    val watch = stringResource(R.string.feature_guide_watch)
    val later = stringResource(R.string.feature_guide_reminder_dismiss)
    val confirm = {
        viewModel.dismiss()
        onWatch(due.channelId)
    }
    when (formFactor) {
        FormFactor.TV -> TvConfirmDialog(title, message, watch, later, onConfirm = confirm, onDismiss = viewModel::dismiss)
        FormFactor.MOBILE -> YallConfirmDialog(title, message, watch, later, onConfirm = confirm, onDismiss = viewModel::dismiss)
    }
}
