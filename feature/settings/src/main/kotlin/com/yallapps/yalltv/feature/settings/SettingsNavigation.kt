package com.yallapps.yalltv.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.feature.settings.mobile.SettingsMobileScreen
import com.yallapps.yalltv.feature.settings.tv.SettingsTvScreen
import com.yallapps.yalltv.feature.settings.updates.UpdateState
import com.yallapps.yalltv.feature.settings.updates.UpdateViewModel
import com.yallapps.yalltv.domain.model.AccentColor
import com.yallapps.yalltv.domain.model.LivePauseBuffer
import com.yallapps.yalltv.domain.model.TextSize
import com.yallapps.yalltv.domain.model.ThemeMode
import com.yallapps.yalltv.core.designsystem.component.ChoiceDialog
import com.yallapps.yalltv.core.designsystem.component.ChoiceOption
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

fun NavGraphBuilder.settingsScreen(
    formFactor: FormFactor,
    onManageSources: () -> Unit,
    onOpenSupport: () -> Unit,
    onManageProfiles: () -> Unit,
    onOpenParental: () -> Unit,
    onOpenPersonalization: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    onOpenPhoneRemote: () -> Unit = {},
) {
    composable<SettingsRoute> {
        SettingsEntry(formFactor, onManageSources, onOpenSupport, onManageProfiles, onOpenParental, onOpenPersonalization, onOpenDownloads, onOpenStorage, onOpenPhoneRemote)
    }
}

/** Callbacks shared by both presentations. */
internal class SettingsActions(
    val onReduceMotionChange: (Boolean) -> Unit,
    val onClearAllData: () -> Unit,
    val onAcknowledgeClearStatus: () -> Unit,
    val onManageSources: () -> Unit,
    val onOpenSupport: () -> Unit,
    val onManageProfiles: () -> Unit,
    val onOpenParental: () -> Unit,
    val onOpenPersonalization: () -> Unit,
    val onOpenDownloads: () -> Unit,
    val onOpenStorage: () -> Unit,
    val onOpenPhoneRemote: () -> Unit,
    val onThemeMode: (ThemeMode) -> Unit,
    val onAccent: (AccentColor) -> Unit,
    val onTextSize: (TextSize) -> Unit,
    val onLivePause: (LivePauseBuffer) -> Unit,
    val onDns: (com.yallapps.yalltv.domain.model.DnsProvider) -> Unit,
    val onAutoUpdateChange: (Boolean) -> Unit,
    val onUpdateClick: () -> Unit,
)

/** State of the Updates section, shared by both presentations. */
internal data class UpdatesSection(val state: UpdateState, val autoCheck: Boolean)

@Composable
internal fun SettingsEntry(
    formFactor: FormFactor,
    onManageSources: () -> Unit,
    onOpenSupport: () -> Unit,
    onManageProfiles: () -> Unit,
    onOpenParental: () -> Unit,
    onOpenPersonalization: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenStorage: () -> Unit = {},
    onOpenPhoneRemote: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    updateViewModel: UpdateViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val autoCheck by updateViewModel.autoCheck.collectAsStateWithLifecycle()
    val updates = UpdatesSection(updateState, autoCheck)
    val actions = SettingsActions(
        onReduceMotionChange = viewModel::setReduceMotion,
        onClearAllData = viewModel::clearAllLocalData,
        onAcknowledgeClearStatus = viewModel::acknowledgeClearDataStatus,
        onManageSources = onManageSources,
        onOpenSupport = onOpenSupport,
        onManageProfiles = onManageProfiles,
        onOpenParental = onOpenParental,
        onOpenPersonalization = onOpenPersonalization,
        onOpenDownloads = onOpenDownloads,
        onOpenStorage = onOpenStorage,
        onOpenPhoneRemote = onOpenPhoneRemote,
        onThemeMode = viewModel::setThemeMode,
        onAccent = viewModel::setAccent,
        onTextSize = viewModel::setTextSize,
        onLivePause = viewModel::setLivePause,
        onDns = viewModel::setDns,
        onAutoUpdateChange = updateViewModel::setAutoCheck,
        onUpdateClick = updateViewModel::onRowClick,
    )
    when (formFactor) {
        FormFactor.TV -> SettingsTvScreen(state, updates, actions)
        FormFactor.MOBILE -> SettingsMobileScreen(state, updates, actions)
    }
}

@Composable
internal fun ClearDataStatus.message(): String? = when (this) {
    ClearDataStatus.Idle -> null
    ClearDataStatus.InProgress -> stringResource(R.string.feature_settings_clear_in_progress)
    ClearDataStatus.Done -> stringResource(R.string.feature_settings_clear_done)
    ClearDataStatus.Failed -> stringResource(R.string.feature_settings_clear_failed)
}

/** Which appearance picker is open in Settings › Display. */
internal enum class AppearancePicker { THEME, ACCENT, TEXT_SIZE, LIVE_PAUSE, DNS }

@Composable
internal fun com.yallapps.yalltv.domain.model.DnsProvider.label(): String = stringResource(
    when (this) {
        com.yallapps.yalltv.domain.model.DnsProvider.SYSTEM -> R.string.dns_system
        com.yallapps.yalltv.domain.model.DnsProvider.CLOUDFLARE -> R.string.dns_cloudflare
        com.yallapps.yalltv.domain.model.DnsProvider.GOOGLE -> R.string.dns_google
        com.yallapps.yalltv.domain.model.DnsProvider.QUAD9 -> R.string.dns_quad9
    },
)

@Composable
internal fun LivePauseBuffer.label(): String = when (this) {
    LivePauseBuffer.OFF -> stringResource(R.string.live_pause_off)
    LivePauseBuffer.MB_512 -> stringResource(R.string.live_pause_size_mb, megabytes)
    else -> stringResource(R.string.live_pause_size_gb, megabytes / 1024)
}

@Composable
internal fun ThemeMode.label(): String = stringResource(
    when (this) {
        ThemeMode.DARK -> R.string.appearance_theme_dark
        ThemeMode.BLACK -> R.string.appearance_theme_black
        ThemeMode.LIGHT -> R.string.appearance_theme_light
        ThemeMode.SYSTEM -> R.string.appearance_theme_system
    },
)

@Composable
internal fun AccentColor.label(): String = stringResource(
    when (this) {
        AccentColor.VIOLET -> R.string.appearance_accent_violet
        AccentColor.BLUE -> R.string.appearance_accent_blue
        AccentColor.TEAL -> R.string.appearance_accent_teal
        AccentColor.AMBER -> R.string.appearance_accent_amber
        AccentColor.ROSE -> R.string.appearance_accent_rose
    },
)

@Composable
internal fun TextSize.label(): String = stringResource(
    when (this) {
        TextSize.SMALL -> R.string.appearance_text_small
        TextSize.DEFAULT -> R.string.appearance_text_default
        TextSize.LARGE -> R.string.appearance_text_large
        TextSize.EXTRA_LARGE -> R.string.appearance_text_extra_large
    },
)

/** The open appearance picker as a choice dialog (TV and mobile). */
@Composable
internal fun AppearanceDialog(picker: AppearancePicker?, state: SettingsUiState, actions: SettingsActions, isTv: Boolean, onDismiss: () -> Unit) {
    when (picker) {
        AppearancePicker.THEME -> ChoiceDialog(
            title = stringResource(R.string.appearance_theme),
            options = ThemeMode.entries.map { ChoiceOption(it.label(), it == state.themeMode) },
            onSelect = { actions.onThemeMode(ThemeMode.entries[it]); onDismiss() },
            onDismiss = onDismiss,
            isTv = isTv,
        )
        AppearancePicker.ACCENT -> ChoiceDialog(
            title = stringResource(R.string.appearance_accent),
            options = AccentColor.entries.map { ChoiceOption(it.label(), it == state.accent) },
            onSelect = { actions.onAccent(AccentColor.entries[it]); onDismiss() },
            onDismiss = onDismiss,
            isTv = isTv,
        )
        AppearancePicker.LIVE_PAUSE -> ChoiceDialog(
            title = stringResource(R.string.live_pause_title),
            options = LivePauseBuffer.entries.map { ChoiceOption(it.label(), it == state.livePause) },
            onSelect = { actions.onLivePause(LivePauseBuffer.entries[it]); onDismiss() },
            onDismiss = onDismiss,
            isTv = isTv,
        )
        AppearancePicker.DNS -> ChoiceDialog(
            title = stringResource(R.string.dns_title),
            options = com.yallapps.yalltv.domain.model.DnsProvider.entries.map { ChoiceOption(it.label(), it == state.dns) },
            onSelect = { actions.onDns(com.yallapps.yalltv.domain.model.DnsProvider.entries[it]); onDismiss() },
            onDismiss = onDismiss,
            isTv = isTv,
        )
        AppearancePicker.TEXT_SIZE -> ChoiceDialog(
            title = stringResource(R.string.appearance_text_size),
            options = TextSize.entries.map { ChoiceOption(it.label(), it == state.textSize) },
            onSelect = { actions.onTextSize(TextSize.entries[it]); onDismiss() },
            onDismiss = onDismiss,
            isTv = isTv,
        )
        null -> Unit
    }
}
