package com.yallapps.yalltv.feature.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.QrCode
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.repository.PhoneTransferService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SendFromPhoneState {
    data object Starting : SendFromPhoneState
    data class Waiting(val url: String) : SendFromPhoneState
    /** No Wi-Fi or Ethernet address: the phone has nothing to reach. */
    data object NoNetwork : SendFromPhoneState
    data class Added(val sourceId: Long) : SendFromPhoneState
}

@HiltViewModel
class SendFromPhoneViewModel @Inject constructor(private val service: PhoneTransferService) : ViewModel() {

    private val state = MutableStateFlow<SendFromPhoneState>(SendFromPhoneState.Starting)
    val uiState: StateFlow<SendFromPhoneState> = state.asStateFlow()

    init {
        viewModelScope.launch { service.added.collect { id -> state.value = SendFromPhoneState.Added(id) } }
        start()
    }

    fun start() {
        viewModelScope.launch {
            state.value = SendFromPhoneState.Starting
            val session = service.start()
            state.update { if (it is SendFromPhoneState.Added) it else session?.let { s -> SendFromPhoneState.Waiting(s.url) } ?: SendFromPhoneState.NoNetwork }
        }
    }

    override fun onCleared() {
        service.stop()
    }
}

@Composable
internal fun SendFromPhoneScreen(state: SendFromPhoneState, isTv: Boolean, onRetry: () -> Unit, onAdded: () -> Unit) {
    LaunchedEffect(state) { if (state is SendFromPhoneState.Added) onAdded() }
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .then(padding),
    ) {
        ScreenHeader(title = stringResource(R.string.sources_phone_title), subtitle = stringResource(R.string.sources_phone_subtitle))
        Spacer(Modifier.height(YallSpacing.lg))
        when (state) {
            SendFromPhoneState.Starting, is SendFromPhoneState.Added -> Text(
                stringResource(R.string.sources_phone_starting),
                style = YallTheme.typography.body,
                color = YallTheme.colors.textSecondary,
            )
            SendFromPhoneState.NoNetwork -> Column(verticalArrangement = Arrangement.spacedBy(YallSpacing.md)) {
                Text(
                    stringResource(R.string.sources_phone_no_network),
                    style = YallTheme.typography.body,
                    color = YallTheme.colors.error,
                    modifier = Modifier.widthIn(max = 640.dp),
                )
                AdaptiveButton(text = stringResource(R.string.sources_phone_retry), onClick = onRetry, isTv = isTv, style = ActionStyle.Secondary)
            }
            is SendFromPhoneState.Waiting -> Row(verticalAlignment = Alignment.Top) {
                QrCode(
                    content = state.url,
                    contentDescription = stringResource(R.string.sources_phone_qr),
                    size = if (isTv) 260.dp else 220.dp,
                    modifier = Modifier.testTag("phone_qr"),
                )
                Spacer(Modifier.width(YallSpacing.xl))
                Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    Step(1, stringResource(R.string.sources_phone_step_wifi))
                    Step(2, stringResource(R.string.sources_phone_step_scan))
                    Step(3, stringResource(R.string.sources_phone_step_fill))
                    Spacer(Modifier.height(YallSpacing.xs))
                    Text(stringResource(R.string.sources_phone_or_type), style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
                    Text(state.url, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary, modifier = Modifier.testTag("phone_url"))
                    Spacer(Modifier.height(YallSpacing.xs))
                    Text(stringResource(R.string.sources_phone_notice), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
                }
            }
        }
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text("$number.", style = YallTheme.typography.title, color = YallTheme.colors.accent)
        Spacer(Modifier.width(YallSpacing.sm))
        Text(text, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary)
    }
}
