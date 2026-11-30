package com.yallapps.yalltv.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.AdaptiveToggleRow
import com.yallapps.yalltv.core.designsystem.component.QrCode
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.repository.PhoneRemoteService
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
data object PhoneRemoteRoute

data class PhoneRemoteUiState(val enabled: Boolean = false, val url: String? = null)

@HiltViewModel
class PhoneRemoteViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val remote: PhoneRemoteService,
) : ViewModel() {

    val uiState: StateFlow<PhoneRemoteUiState> = combine(preferences.preferences, remote.url) { prefs, url ->
        PhoneRemoteUiState(enabled = prefs.phoneRemote, url = url.takeIf { prefs.phoneRemote })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhoneRemoteUiState())

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setPhoneRemote(enabled) }
    }

    fun renewKey() {
        viewModelScope.launch { remote.renewKey() }
    }
}

fun NavGraphBuilder.phoneRemoteScreen(formFactor: FormFactor) {
    composable<PhoneRemoteRoute> {
        val viewModel: PhoneRemoteViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        PhoneRemoteScreen(state, formFactor == FormFactor.TV, viewModel::setEnabled, viewModel::renewKey)
    }
}

/** Phone remote setting: off by default; when on, a QR code opens the remote page on a phone on the same Wi-Fi. */
@Composable
internal fun PhoneRemoteScreen(state: PhoneRemoteUiState, isTv: Boolean, onEnabled: (Boolean) -> Unit, onRenewKey: () -> Unit) {
    val padding = if (isTv) Modifier.padding(horizontal = 48.dp, vertical = 27.dp) else Modifier.padding(YallSpacing.md)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(padding).testTag("phone_remote_screen"),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.md),
    ) {
        ScreenHeader(stringResource(R.string.remote_title), subtitle = stringResource(R.string.remote_subtitle))
        AdaptiveToggleRow(
            title = stringResource(R.string.remote_enable),
            subtitle = stringResource(R.string.remote_enable_help),
            checked = state.enabled,
            onCheckedChange = onEnabled,
            isTv = isTv,
            modifier = Modifier.widthIn(max = 720.dp).testTag("phone_remote_toggle"),
        )
        if (state.enabled) {
            val url = state.url
            if (url == null) {
                Text(stringResource(R.string.remote_no_network), style = YallTheme.typography.body, color = YallTheme.colors.warning)
            } else {
                Text(stringResource(R.string.remote_scan), style = YallTheme.typography.body, color = YallTheme.colors.textPrimary)
                QrCode(url, contentDescription = stringResource(R.string.remote_qr_description), size = if (isTv) 220.dp else 200.dp)
                Text(url.substringBefore("?"), style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary, modifier = Modifier.testTag("phone_remote_url"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    AdaptiveButton(
                        stringResource(R.string.remote_renew),
                        onRenewKey,
                        isTv,
                        Modifier.testTag("phone_remote_renew"),
                        style = ActionStyle.Secondary,
                        icon = YallIcons.Refresh,
                    )
                }
                Text(stringResource(R.string.remote_privacy), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
            }
        }
    }
}
