package com.yallapps.yalltv.feature.sources

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.mobile.YallTextField
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

@Composable
internal fun AddSourceScreen(
    state: AddSourceUiState,
    isTv: Boolean,
    onFormChange: ((AddSourceForm) -> AddSourceForm) -> Unit,
    onFilePicked: (uri: String, name: String?) -> Unit,
    onSubmit: () -> Unit,
    onAdded: () -> Unit,
    onSendFromPhone: () -> Unit,
) {
    val context = LocalContext.current
    var pickerUnavailable by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onFilePicked(uri.toString(), displayName(context, uri))
    }
    LaunchedEffect(state.addedSourceId) { if (state.addedSourceId != null) onAdded() }

    val form = state.form
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .then(padding),
    ) {
        ScreenHeader(title = stringResource(R.string.sources_add_title), subtitle = stringResource(R.string.sources_add_subtitle))
        Spacer(Modifier.height(YallSpacing.lg))

        if (isTv) {
            // Typing a long link with the remote is painful: offer the phone first.
            AdaptiveButton(
                text = stringResource(R.string.sources_phone_open),
                onClick = onSendFromPhone,
                isTv = true,
                modifier = Modifier.testTag("add_from_phone"),
            )
            Text(
                stringResource(R.string.sources_phone_open_help),
                style = YallTheme.typography.caption,
                color = YallTheme.colors.textSecondary,
                modifier = Modifier.padding(top = YallSpacing.xs),
            )
            Spacer(Modifier.height(YallSpacing.lg))
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
            SourceKind.entries.forEach { kind ->
                AdaptiveButton(
                    text = kind.label(),
                    onClick = { onFormChange { it.copy(kind = kind) } },
                    isTv = isTv,
                    style = if (form.kind == kind) ActionStyle.Primary else ActionStyle.Secondary,
                    modifier = Modifier.testTag("kind_${kind.name}"),
                )
            }
        }
        Spacer(Modifier.height(YallSpacing.lg))

        Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
            YallTextField(
                value = form.name,
                onValueChange = { v -> onFormChange { it.copy(name = v) } },
                label = stringResource(R.string.sources_field_name),
                modifier = Modifier.fillMaxWidth().testTag("field_name"),
            )
            when (form.kind) {
                SourceKind.M3U_URL -> YallTextField(
                    value = form.url,
                    onValueChange = { v -> onFormChange { it.copy(url = v.trim()) } },
                    label = stringResource(R.string.sources_field_url),
                    supportingText = stringResource(R.string.sources_field_url_help),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().testTag("field_url"),
                )
                SourceKind.M3U_FILE -> {
                    AdaptiveButton(
                        text = stringResource(R.string.sources_pick_file),
                        onClick = {
                            try {
                                pickerUnavailable = false
                                picker.launch(arrayOf("*/*"))
                            } catch (_: ActivityNotFoundException) {
                                pickerUnavailable = true
                            }
                        },
                        isTv = isTv,
                        style = ActionStyle.Secondary,
                        icon = YallIcons.File,
                    )
                    Text(
                        text = when {
                            pickerUnavailable -> stringResource(R.string.sources_picker_unavailable)
                            form.fileName != null -> stringResource(R.string.sources_file_selected, form.fileName)
                            state.fileMissing -> stringResource(R.string.sources_file_required)
                            else -> stringResource(R.string.sources_file_help)
                        },
                        style = YallTheme.typography.caption,
                        color = if (pickerUnavailable || state.fileMissing) YallTheme.colors.error else YallTheme.colors.textSecondary,
                    )
                }
                SourceKind.XTREAM, SourceKind.JELLYFIN, SourceKind.SMB -> {
                    YallTextField(
                        value = form.serverUrl,
                        onValueChange = { v -> onFormChange { it.copy(serverUrl = v.trim()) } },
                        label = stringResource(if (form.kind == SourceKind.SMB) R.string.sources_field_share else R.string.sources_field_server),
                        supportingText = stringResource(
                            when (form.kind) {
                                SourceKind.JELLYFIN -> R.string.sources_field_media_server_help
                                SourceKind.SMB -> R.string.sources_field_share_help
                                else -> R.string.sources_field_server_help
                            },
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("field_server"),
                    )
                    YallTextField(
                        value = form.username,
                        onValueChange = { v -> onFormChange { it.copy(username = v) } },
                        label = stringResource(R.string.sources_field_username),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("field_username"),
                    )
                    YallTextField(
                        value = form.password,
                        onValueChange = { v -> onFormChange { it.copy(password = v) } },
                        label = stringResource(R.string.sources_field_password),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().testTag("field_password"),
                    )
                }
                SourceKind.STALKER -> {
                    YallTextField(
                        value = form.portalUrl,
                        onValueChange = { v -> onFormChange { it.copy(portalUrl = v.trim()) } },
                        label = stringResource(R.string.sources_field_portal),
                        supportingText = stringResource(R.string.sources_field_portal_help),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("field_portal"),
                    )
                    YallTextField(
                        value = form.mac,
                        onValueChange = { v -> onFormChange { it.copy(mac = v.trim().take(MAC_INPUT_LENGTH)) } },
                        label = stringResource(R.string.sources_field_mac),
                        supportingText = stringResource(R.string.sources_field_mac_help),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().testTag("field_mac"),
                    )
                }
            }

            state.error?.let { Text(it.message(), style = YallTheme.typography.body, color = YallTheme.colors.error, modifier = Modifier.testTag("add_error")) }
            Text(stringResource(R.string.sources_legal_notice), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)

            Spacer(Modifier.height(YallSpacing.sm))
            AdaptiveButton(
                text = stringResource(if (state.submitting) R.string.sources_checking else R.string.sources_add_submit),
                onClick = onSubmit,
                isTv = isTv,
                enabled = !state.submitting,
                modifier = Modifier.testTag("add_submit"),
            )
        }
    }
}

private const val MAC_INPUT_LENGTH = 17

private fun displayName(context: android.content.Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()
