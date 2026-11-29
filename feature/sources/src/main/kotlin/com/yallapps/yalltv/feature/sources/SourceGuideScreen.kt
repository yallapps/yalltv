package com.yallapps.yalltv.feature.sources

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.EmptyState
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.component.mobile.YallTextField
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.EpgOverrideError
import com.yallapps.yalltv.domain.model.SourceType

@Composable
internal fun SourceGuideScreen(
    state: SourceGuideUiState,
    isTv: Boolean,
    onUrlChange: (String) -> Unit,
    onSaveUrl: () -> Unit,
    onFilePicked: (String) -> Unit,
    onUseAutomatic: () -> Unit,
    onRefresh: () -> Unit,
    onExtraUrlChange: (String) -> Unit = {},
    onSaveExtra: () -> Unit = {},
    onRemoveExtra: () -> Unit = {},
) {
    val source = state.source
    var pickerUnavailable by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onFilePicked(uri.toString())
    }
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        return
    }
    if (source == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(stringResource(R.string.guide_settings_missing_title), stringResource(R.string.guide_settings_missing_message), icon = YallIcons.Guide)
        }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(padding)) {
        ScreenHeader(title = stringResource(R.string.guide_settings_title, source.name), subtitle = stringResource(R.string.guide_settings_subtitle))
        Spacer(Modifier.height(YallSpacing.lg))

        Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
            SectionLabel(stringResource(R.string.guide_settings_current))
            val custom = source.customEpgUrl
            Text(
                when {
                    custom != null && custom.startsWith("content://") -> stringResource(R.string.guide_settings_custom_file)
                    custom != null -> stringResource(R.string.guide_settings_custom_url, custom)
                    source.type == SourceType.XTREAM -> stringResource(R.string.guide_settings_auto_xtream)
                    source.epgUrl != null -> stringResource(R.string.guide_settings_auto_playlist)
                    else -> stringResource(R.string.guide_settings_none)
                },
                style = YallTheme.typography.body,
                color = YallTheme.colors.textPrimary,
            )
            GuideStatusLine(source, state.sync)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                AdaptiveButton(stringResource(R.string.guide_settings_refresh), onRefresh, isTv, Modifier.testTag("guide_refresh"), style = ActionStyle.Secondary, icon = YallIcons.Refresh)
                if (custom != null) {
                    AdaptiveButton(stringResource(R.string.guide_settings_use_automatic), onUseAutomatic, isTv, style = ActionStyle.Secondary)
                }
            }

            Spacer(Modifier.height(YallSpacing.md))
            SectionLabel(stringResource(R.string.guide_settings_custom))
            YallTextField(
                value = state.url,
                onValueChange = onUrlChange,
                label = stringResource(R.string.guide_settings_url_label),
                supportingText = when (state.error) {
                    EpgOverrideError.INVALID_URL -> stringResource(R.string.guide_settings_error_invalid)
                    EpgOverrideError.UNSUPPORTED_URL -> stringResource(R.string.guide_settings_error_unsupported)
                    null -> stringResource(R.string.guide_settings_url_help)
                },
                isError = state.error != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().testTag("guide_url"),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                AdaptiveButton(stringResource(R.string.guide_settings_save), onSaveUrl, isTv, Modifier.testTag("guide_save"), enabled = !state.saving)
                AdaptiveButton(
                    stringResource(R.string.guide_settings_pick_file),
                    {
                        try {
                            pickerUnavailable = false
                            picker.launch(arrayOf("*/*"))
                        } catch (_: ActivityNotFoundException) {
                            pickerUnavailable = true
                        }
                    },
                    isTv,
                    style = ActionStyle.Secondary,
                    icon = YallIcons.File,
                    enabled = !state.saving,
                )
            }
            if (pickerUnavailable) {
                Text(stringResource(R.string.sources_picker_unavailable), style = YallTheme.typography.caption, color = YallTheme.colors.warning)
            }

            Spacer(Modifier.height(YallSpacing.md))
            SectionLabel(stringResource(R.string.guide_settings_extra))
            Text(
                state.extraGuide?.let { stringResource(R.string.guide_settings_extra_current, it) } ?: stringResource(R.string.guide_settings_extra_none),
                style = YallTheme.typography.body,
                color = YallTheme.colors.textPrimary,
                modifier = Modifier.testTag("guide_extra_current"),
            )
            YallTextField(
                value = state.extraUrl,
                onValueChange = onExtraUrlChange,
                label = stringResource(R.string.guide_settings_url_label),
                supportingText = when (state.extraError) {
                    EpgOverrideError.INVALID_URL -> stringResource(R.string.guide_settings_error_invalid)
                    EpgOverrideError.UNSUPPORTED_URL -> stringResource(R.string.guide_settings_error_unsupported)
                    null -> stringResource(R.string.guide_settings_extra_help)
                },
                isError = state.extraError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().testTag("guide_extra_url"),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                AdaptiveButton(stringResource(R.string.guide_settings_save), onSaveExtra, isTv, Modifier.testTag("guide_extra_save"), enabled = !state.saving)
                if (state.extraGuide != null) {
                    AdaptiveButton(stringResource(R.string.guide_settings_extra_remove), onRemoveExtra, isTv, style = ActionStyle.Secondary, enabled = !state.saving)
                }
            }
            Text(stringResource(R.string.guide_settings_privacy), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
        }
    }
}
