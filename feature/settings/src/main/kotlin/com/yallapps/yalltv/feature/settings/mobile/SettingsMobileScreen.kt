package com.yallapps.yalltv.feature.settings.mobile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.component.mobile.YallButton
import com.yallapps.yalltv.core.designsystem.component.mobile.YallButtonStyle
import com.yallapps.yalltv.core.designsystem.component.mobile.YallCard
import com.yallapps.yalltv.core.designsystem.component.mobile.YallConfirmDialog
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
internal fun SettingsMobileScreen(state: SettingsUiState, updates: UpdatesSection, actions: SettingsActions) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var picker by rememberSaveable { mutableStateOf<AppearancePicker?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(YallSpacing.md),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.sm),
    ) {
        item { ScreenHeader(title = stringResource(R.string.feature_settings_title)) }

        item { SectionLabel(stringResource(R.string.feature_settings_section_sources), Modifier.padding(top = YallSpacing.md)) }
        item {
            YallCard(Modifier.fillMaxWidth(), onClick = actions.onManageSources) {
                RowText(
                    icon = YallIcons.Playlist,
                    title = stringResource(R.string.feature_settings_manage_sources),
                    subtitle = stringResource(R.string.feature_settings_manage_sources_summary),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth(), onClick = actions.onManageProfiles) {
                RowText(
                    icon = YallIcons.Home,
                    title = stringResource(R.string.feature_settings_profiles),
                    subtitle = stringResource(R.string.feature_settings_profiles_summary),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth(), onClick = actions.onOpenParental) {
                RowText(
                    icon = YallIcons.Shield,
                    title = stringResource(R.string.feature_settings_parental),
                    subtitle = stringResource(R.string.feature_settings_parental_summary),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth(), onClick = actions.onOpenPersonalization) {
                RowText(
                    icon = YallIcons.Settings,
                    title = stringResource(R.string.feature_settings_personalization),
                    subtitle = stringResource(R.string.feature_settings_personalization_summary),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth().testTag("settings_downloads"), onClick = actions.onOpenDownloads) {
                RowText(
                    icon = YallIcons.Download,
                    title = stringResource(R.string.feature_settings_downloads),
                    subtitle = stringResource(R.string.feature_settings_downloads_summary),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth().testTag("settings_phone_remote"), onClick = actions.onOpenPhoneRemote) {
                RowText(
                    icon = YallIcons.Search,
                    title = stringResource(R.string.remote_title),
                    subtitle = stringResource(R.string.remote_summary),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth().testTag("settings_storage"), onClick = actions.onOpenStorage) {
                RowText(
                    icon = YallIcons.File,
                    title = stringResource(R.string.storage_title),
                    subtitle = stringResource(R.string.storage_summary),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth().testTag("settings_live_pause"), onClick = { picker = AppearancePicker.LIVE_PAUSE }) {
                RowText(
                    icon = YallIcons.Pause,
                    title = stringResource(R.string.live_pause_title),
                    subtitle = stringResource(R.string.live_pause_summary, state.livePause.label()),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth().testTag("settings_dns"), onClick = { picker = AppearancePicker.DNS }) {
                RowText(
                    icon = YallIcons.Shield,
                    title = stringResource(R.string.dns_title),
                    subtitle = stringResource(R.string.dns_summary, state.dns.label()),
                )
            }
        }

        item { SectionLabel(stringResource(R.string.feature_settings_section_display), Modifier.padding(top = YallSpacing.md)) }
        item {
            YallCard(Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = state.reduceMotion, role = Role.Switch, onValueChange = actions.onReduceMotionChange),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RowText(
                        icon = YallIcons.Settings,
                        title = stringResource(R.string.feature_settings_reduce_motion),
                        subtitle = stringResource(R.string.feature_settings_reduce_motion_summary),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = state.reduceMotion,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = YallTheme.colors.accent,
                            checkedThumbColor = YallTheme.colors.onAccent,
                        ),
                    )
                }
            }
        }

        item { AppearanceRow(stringResource(R.string.appearance_theme), state.themeMode.label(), YallIcons.Settings) { picker = AppearancePicker.THEME } }
        item { AppearanceRow(stringResource(R.string.appearance_accent), state.accent.label(), YallIcons.Star) { picker = AppearancePicker.ACCENT } }
        item { AppearanceRow(stringResource(R.string.appearance_text_size), state.textSize.label(), YallIcons.Info) { picker = AppearancePicker.TEXT_SIZE } }

        item { SectionLabel(stringResource(R.string.feature_settings_section_support), Modifier.padding(top = YallSpacing.md)) }
        item {
            YallCard(Modifier.fillMaxWidth().testTag("settings_support"), onClick = actions.onOpenSupport) {
                RowText(
                    icon = YallIcons.Star,
                    title = stringResource(R.string.feature_settings_support),
                    subtitle = stringResource(R.string.feature_settings_support_summary),
                )
            }
        }

        item { SectionLabel(stringResource(R.string.feature_settings_section_privacy), Modifier.padding(top = YallSpacing.md)) }
        item {
            YallCard(Modifier.fillMaxWidth()) {
                RowText(
                    icon = YallIcons.Shield,
                    title = stringResource(R.string.feature_settings_clear_data),
                    subtitle = stringResource(R.string.feature_settings_privacy_summary),
                )
                Spacer(Modifier.size(YallSpacing.md))
                YallButton(
                    text = stringResource(R.string.feature_settings_clear_data),
                    onClick = {
                        actions.onAcknowledgeClearStatus()
                        confirmClear = true
                    },
                    style = YallButtonStyle.Destructive,
                    enabled = state.clearDataStatus != ClearDataStatus.InProgress,
                )
                state.clearDataStatus.message()?.let { status ->
                    Spacer(Modifier.size(YallSpacing.xs))
                    Text(
                        status,
                        style = YallTheme.typography.caption,
                        color = if (state.clearDataStatus == ClearDataStatus.Failed) YallTheme.colors.error else YallTheme.colors.success,
                    )
                }
            }
        }

        item { SectionLabel(stringResource(R.string.feature_settings_section_updates), Modifier.padding(top = YallSpacing.md)) }
        item {
            YallCard(Modifier.fillMaxWidth().testTag("settings_update"), onClick = actions.onUpdateClick) {
                RowText(
                    icon = YallIcons.Info,
                    title = stringResource(R.string.update_row_title),
                    subtitle = updates.state.summary(),
                )
            }
        }
        item {
            YallCard(Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = updates.autoCheck, role = Role.Switch, onValueChange = actions.onAutoUpdateChange),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RowText(
                        icon = YallIcons.Settings,
                        title = stringResource(R.string.update_auto_check),
                        subtitle = stringResource(R.string.update_auto_check_summary),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = updates.autoCheck,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = YallTheme.colors.accent,
                            checkedThumbColor = YallTheme.colors.onAccent,
                        ),
                    )
                }
            }
        }

        item { SectionLabel(stringResource(R.string.feature_settings_section_about), Modifier.padding(top = YallSpacing.md)) }
        item {
            YallCard(Modifier.fillMaxWidth()) {
                RowText(
                    icon = YallIcons.Info,
                    title = stringResource(R.string.feature_settings_version, state.versionName, state.versionCode),
                    subtitle = stringResource(R.string.feature_settings_about_message),
                )
            }
        }
    }

    AppearanceDialog(picker, state, actions, isTv = false) { picker = null }

    if (confirmClear) {
        YallConfirmDialog(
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
}

@Composable
private fun RowText(@DrawableRes icon: Int, title: String, subtitle: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Top) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = YallTheme.colors.accent,
            modifier = Modifier.padding(top = 2.dp).size(22.dp),
        )
        Spacer(Modifier.width(YallSpacing.sm))
        Column {
            Text(title, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
            Text(subtitle, style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun AppearanceRow(title: String, value: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    YallCard(Modifier.fillMaxWidth(), onClick = onClick) {
        RowText(icon = icon, title = title, subtitle = value)
    }
}
