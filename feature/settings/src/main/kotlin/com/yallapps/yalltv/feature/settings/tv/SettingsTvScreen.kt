package com.yallapps.yalltv.feature.settings.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.component.tv.TvConfirmDialog
import com.yallapps.yalltv.core.designsystem.component.tv.TvListRow
import com.yallapps.yalltv.core.designsystem.component.tv.TvToggleRow
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.feature.settings.ClearDataStatus
import com.yallapps.yalltv.feature.settings.R
import com.yallapps.yalltv.feature.settings.SettingsActions
import com.yallapps.yalltv.feature.settings.SettingsUiState
import com.yallapps.yalltv.feature.settings.AppearanceDialog
import com.yallapps.yalltv.feature.settings.AppearancePicker
import com.yallapps.yalltv.feature.settings.label
import com.yallapps.yalltv.feature.settings.UpdatesSection
import com.yallapps.yalltv.feature.settings.updates.summary
import com.yallapps.yalltv.feature.settings.message
import androidx.compose.ui.platform.testTag

@Composable
internal fun SettingsTvScreen(state: SettingsUiState, updates: UpdatesSection, actions: SettingsActions) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var picker by rememberSaveable { mutableStateOf<AppearancePicker?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .tvSafePadding(),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.sm),
    ) {
        item { ScreenHeader(title = stringResource(R.string.feature_settings_title)) }

        item { SectionSpacer(stringResource(R.string.feature_settings_section_sources)) }
        item {
            TvListRow(
                title = stringResource(R.string.feature_settings_manage_sources),
                subtitle = stringResource(R.string.feature_settings_manage_sources_summary),
                icon = YallIcons.Playlist,
                onClick = actions.onManageSources,
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.feature_settings_profiles),
                subtitle = stringResource(R.string.feature_settings_profiles_summary),
                icon = YallIcons.Home,
                onClick = actions.onManageProfiles,
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.feature_settings_parental),
                subtitle = stringResource(R.string.feature_settings_parental_summary),
                icon = YallIcons.Shield,
                onClick = actions.onOpenParental,
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.feature_settings_personalization),
                subtitle = stringResource(R.string.feature_settings_personalization_summary),
                icon = YallIcons.Settings,
                onClick = actions.onOpenPersonalization,
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.feature_settings_downloads),
                subtitle = stringResource(R.string.feature_settings_downloads_summary),
                icon = YallIcons.Download,
                onClick = actions.onOpenDownloads,
                modifier = Modifier.widthIn(max = 880.dp).testTag("settings_downloads"),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.storage_title),
                subtitle = stringResource(R.string.storage_summary),
                icon = YallIcons.File,
                onClick = actions.onOpenStorage,
                modifier = Modifier.widthIn(max = 880.dp).testTag("settings_storage"),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.remote_title),
                subtitle = stringResource(R.string.remote_summary),
                icon = YallIcons.Search,
                onClick = actions.onOpenPhoneRemote,
                modifier = Modifier.widthIn(max = 880.dp).testTag("settings_phone_remote"),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.live_pause_title),
                subtitle = stringResource(R.string.live_pause_summary, state.livePause.label()),
                icon = YallIcons.Pause,
                onClick = { picker = AppearancePicker.LIVE_PAUSE },
                modifier = Modifier.widthIn(max = 880.dp).testTag("settings_live_pause"),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.dns_title),
                subtitle = stringResource(R.string.dns_summary, state.dns.label()),
                icon = YallIcons.Shield,
                onClick = { picker = AppearancePicker.DNS },
                modifier = Modifier.widthIn(max = 880.dp).testTag("settings_dns"),
            )
        }

        item { SectionSpacer(stringResource(R.string.feature_settings_section_display)) }
        item {
            TvToggleRow(
                title = stringResource(R.string.feature_settings_reduce_motion),
                subtitle = stringResource(R.string.feature_settings_reduce_motion_summary),
                checked = state.reduceMotion,
                onCheckedChange = actions.onReduceMotionChange,
                icon = YallIcons.Settings,
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.appearance_theme),
                subtitle = state.themeMode.label(),
                icon = YallIcons.Settings,
                onClick = { picker = AppearancePicker.THEME },
                modifier = Modifier.widthIn(max = 880.dp).testTag("settings_theme"),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.appearance_accent),
                subtitle = state.accent.label(),
                icon = YallIcons.Star,
                onClick = { picker = AppearancePicker.ACCENT },
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }
        item {
            TvListRow(
                title = stringResource(R.string.appearance_text_size),
                subtitle = state.textSize.label(),
                icon = YallIcons.Info,
                onClick = { picker = AppearancePicker.TEXT_SIZE },
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }

        item { SectionSpacer(stringResource(R.string.feature_settings_section_support)) }
        item {
            TvListRow(
                title = stringResource(R.string.feature_settings_support),
                subtitle = stringResource(R.string.feature_settings_support_summary),
                icon = YallIcons.Star,
                onClick = actions.onOpenSupport,
                modifier = Modifier.widthIn(max = 880.dp).testTag("settings_support"),
            )
        }

        item { SectionSpacer(stringResource(R.string.feature_settings_section_privacy)) }
        item { InfoText(stringResource(R.string.feature_settings_privacy_summary)) }
        item {
            TvListRow(
                title = stringResource(R.string.feature_settings_clear_data),
                subtitle = state.clearDataStatus.message() ?: stringResource(R.string.feature_settings_clear_data_summary),
                icon = YallIcons.Shield,
                onClick = {
                    if (state.clearDataStatus != ClearDataStatus.InProgress) {
                        actions.onAcknowledgeClearStatus()
                        confirmClear = true
                    }
                },
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }

        item { SectionSpacer(stringResource(R.string.feature_settings_section_updates)) }
        item {
            TvListRow(
                title = stringResource(R.string.update_row_title),
                subtitle = updates.state.summary(),
                icon = YallIcons.Info,
                onClick = actions.onUpdateClick,
                modifier = Modifier.widthIn(max = 880.dp).testTag("settings_update"),
            )
        }
        item {
            TvToggleRow(
                title = stringResource(R.string.update_auto_check),
                subtitle = stringResource(R.string.update_auto_check_summary),
                checked = updates.autoCheck,
                onCheckedChange = actions.onAutoUpdateChange,
                icon = YallIcons.Settings,
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }

        item { SectionSpacer(stringResource(R.string.feature_settings_section_about)) }
        item {
            TvListRow(
                title = stringResource(R.string.feature_settings_about),
                subtitle = stringResource(R.string.feature_settings_version, state.versionName, state.versionCode),
                icon = YallIcons.Info,
                onClick = { showAbout = true },
                modifier = Modifier.widthIn(max = 880.dp),
            )
        }
    }

    AppearanceDialog(picker, state, actions, isTv = true) { picker = null }

    if (confirmClear) {
        TvConfirmDialog(
            title = stringResource(R.string.feature_settings_clear_confirm_title),
            message = stringResource(R.string.feature_settings_clear_confirm_message),
            confirmLabel = stringResource(R.string.feature_settings_clear_confirm_action),
            dismissLabel = stringResource(R.string.feature_settings_cancel),
            onConfirm = {
                confirmClear = false
                actions.onClearAllData()
            },
            onDismiss = { confirmClear = false },
            destructive = true,
        )
    }
    if (showAbout) {
        TvConfirmDialog(
            title = stringResource(R.string.feature_settings_about),
            message = stringResource(R.string.feature_settings_about_message),
            confirmLabel = stringResource(R.string.feature_settings_ok),
            dismissLabel = stringResource(R.string.feature_settings_close),
            onConfirm = { showAbout = false },
            onDismiss = { showAbout = false },
        )
    }
}

@Composable
private fun SectionSpacer(label: String) {
    Spacer(Modifier.height(YallSpacing.md))
    SectionLabel(label)
}

@Composable
private fun InfoText(text: String) {
    Text(
        text = text,
        style = YallTheme.typography.body,
        color = YallTheme.colors.textSecondary,
        modifier = Modifier
            .widthIn(max = 880.dp)
            .padding(vertical = YallSpacing.xxs),
    )
}
