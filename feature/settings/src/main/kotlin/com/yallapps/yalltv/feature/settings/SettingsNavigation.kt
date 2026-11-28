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
) {
    composable<SettingsRoute> { SettingsEntry(formFactor, onManageSources, onOpenSupport, onManageProfiles, onOpenParental, onOpenPersonalization) }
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
)

@Composable
internal fun SettingsEntry(
    formFactor: FormFactor,
    onManageSources: () -> Unit,
    onOpenSupport: () -> Unit,
    onManageProfiles: () -> Unit,
    onOpenParental: () -> Unit,
    onOpenPersonalization: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = SettingsActions(
        onReduceMotionChange = viewModel::setReduceMotion,
        onClearAllData = viewModel::clearAllLocalData,
        onAcknowledgeClearStatus = viewModel::acknowledgeClearDataStatus,
        onManageSources = onManageSources,
        onOpenSupport = onOpenSupport,
        onManageProfiles = onManageProfiles,
        onOpenParental = onOpenParental,
        onOpenPersonalization = onOpenPersonalization,
    )
    when (formFactor) {
        FormFactor.TV -> SettingsTvScreen(state, actions)
        FormFactor.MOBILE -> SettingsMobileScreen(state, actions)
    }
}

@Composable
internal fun ClearDataStatus.message(): String? = when (this) {
    ClearDataStatus.Idle -> null
    ClearDataStatus.InProgress -> stringResource(R.string.feature_settings_clear_in_progress)
    ClearDataStatus.Done -> stringResource(R.string.feature_settings_clear_done)
    ClearDataStatus.Failed -> stringResource(R.string.feature_settings_clear_failed)
}
