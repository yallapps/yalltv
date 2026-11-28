package com.yallapps.yalltv.feature.sources

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.EmptyState
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.mobile.YallConfirmDialog
import com.yallapps.yalltv.core.designsystem.component.tv.TvConfirmDialog
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ImportStage
import com.yallapps.yalltv.domain.model.ImportState
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SourcesScreen(
    state: SourcesUiState,
    isTv: Boolean,
    onAddSource: () -> Unit,
    onRefresh: (Long) -> Unit,
    onCancelImport: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenGuide: (Long) -> Unit,
    onOpenDiagnostics: (Long) -> Unit,
) {
    var pendingDelete by rememberSaveable { mutableStateOf<Long?>(null) }
    val firstAction = remember { FocusRequester() }
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)

    Column(Modifier.fillMaxSize().then(padding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenHeader(
                title = stringResource(R.string.sources_title),
                subtitle = stringResource(R.string.sources_subtitle),
                modifier = Modifier.weight(1f),
            )
            if (state.items.isNotEmpty()) {
                AdaptiveButton(
                    text = stringResource(R.string.sources_add),
                    onClick = onAddSource,
                    isTv = isTv,
                    icon = YallIcons.Add,
                    modifier = Modifier.testTag("sources_add"),
                )
            }
        }
        Spacer(Modifier.height(YallSpacing.lg))

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
            state.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    title = stringResource(R.string.sources_empty_title),
                    message = stringResource(R.string.sources_empty_message),
                    action = {
                        AdaptiveButton(
                            text = stringResource(R.string.sources_add),
                            onClick = onAddSource,
                            isTv = isTv,
                            icon = YallIcons.Add,
                            modifier = Modifier.focusRequester(firstAction).testTag("sources_add"),
                        )
                    },
                )
                LaunchedEffect(Unit) { runCatching { firstAction.requestFocus() } }
            }
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(YallSpacing.md),
                contentPadding = PaddingValues(bottom = YallSpacing.xl),
            ) {
                items(state.items, key = { it.source.id }) { item ->
                    SourceCard(
                        item = item,
                        isTv = isTv,
                        onRefresh = { onRefresh(item.source.id) },
                        onCancel = { onCancelImport(item.source.id) },
                        onDelete = { pendingDelete = item.source.id },
                        onOpenGuide = { onOpenGuide(item.source.id) },
                        onOpenDiagnostics = { onOpenDiagnostics(item.source.id) },
                    )
                }
            }
        }
    }

    pendingDelete?.let { id ->
        val name = state.items.firstOrNull { it.source.id == id }?.source?.name.orEmpty()
        val title = stringResource(R.string.sources_delete_title, name)
        val message = stringResource(R.string.sources_delete_message)
        val confirm = stringResource(R.string.sources_delete)
        val cancel = stringResource(R.string.sources_cancel)
        val onConfirm = {
            pendingDelete = null
            onDelete(id)
        }
        if (isTv) {
            TvConfirmDialog(title, message, confirm, cancel, onConfirm, { pendingDelete = null }, destructive = true)
        } else {
            YallConfirmDialog(title, message, confirm, cancel, onConfirm, { pendingDelete = null }, destructive = true)
        }
    }
}

@Composable
private fun SourceCard(
    item: SourceItem,
    isTv: Boolean,
    onRefresh: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val source = item.source
    val colors = YallTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 960.dp)
            .background(colors.surfaceElevated, YallShapes.large)
            .padding(YallSpacing.lg),
    ) {
        Text(source.name, style = YallTheme.typography.title, color = colors.textPrimary)
        Text(
            text = "${source.type.label()} · ${source.displayLocation}",
            style = YallTheme.typography.caption,
            color = colors.textTertiary,
            maxLines = 1,
        )
        Spacer(Modifier.height(YallSpacing.sm))

        when (val state = item.importState) {
            is ImportState.Running -> {
                val stage = when (state.stage) {
                    ImportStage.CONNECTING -> stringResource(R.string.import_stage_connecting)
                    ImportStage.DOWNLOADING -> pluralStringResource(R.plurals.import_stage_downloading, state.processedEntries, state.processedEntries)
                    ImportStage.SAVING -> stringResource(R.string.import_stage_saving)
                }
                Text(stage, style = YallTheme.typography.body, color = colors.textSecondary)
                Spacer(Modifier.height(YallSpacing.xs))
                val fraction = state.fraction
                if (fraction != null) {
                    LinearProgressIndicator(progress = { fraction }, color = colors.accent, trackColor = colors.surfaceHighlight, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(color = colors.accent, trackColor = colors.surfaceHighlight, modifier = Modifier.fillMaxWidth())
                }
            }
            is ImportState.Succeeded -> StatusLine(stringResource(R.string.import_done, state.report.summary()), colors.success)
            is ImportState.Failed -> StatusLine(stringResource(R.string.import_failed, state.error.message()), colors.error)
            ImportState.Cancelled -> StatusLine(stringResource(R.string.import_cancelled), colors.warning)
            ImportState.Idle -> {
                val error = source.lastSyncError
                when {
                    error != null -> StatusLine(stringResource(R.string.import_failed, error.message()), colors.error)
                    source.lastSyncAtEpochMillis != null -> StatusLine(
                        stringResource(R.string.sources_last_sync, formatDate(source.lastSyncAtEpochMillis!!)),
                        colors.textSecondary,
                    )
                    else -> StatusLine(stringResource(R.string.sources_never_synced), colors.textSecondary)
                }
            }
        }
        source.accountExpiresAtEpochMillis?.let {
            Text(stringResource(R.string.sources_account_expires, formatDate(it)), style = YallTheme.typography.caption, color = colors.textTertiary)
        }
        GuideStatusLine(source, item.guideState)

        Spacer(Modifier.height(YallSpacing.md))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
            // One button whose role changes (Refresh <-> Cancel), not two: swapping composables would
            // drop the focused node mid-press and Android TV would reset focus to the top bar.
            val running = item.importState is ImportState.Running
            AdaptiveButton(
                text = stringResource(if (running) R.string.sources_cancel_import else R.string.sources_refresh),
                onClick = if (running) onCancel else onRefresh,
                isTv = isTv,
                modifier = Modifier.testTag("source_refresh"),
                style = ActionStyle.Secondary,
                icon = if (running) null else YallIcons.Refresh,
            )
            AdaptiveButton(stringResource(R.string.sources_guide), onOpenGuide, isTv, Modifier.testTag("source_guide"), style = ActionStyle.Secondary, icon = YallIcons.Guide)
            AdaptiveButton(stringResource(R.string.sources_diagnostics), onOpenDiagnostics, isTv, Modifier.testTag("source_diagnostics"), style = ActionStyle.Secondary, icon = YallIcons.Info)
            AdaptiveButton(stringResource(R.string.sources_delete), onDelete, isTv, style = ActionStyle.Destructive, icon = YallIcons.Delete)
        }
    }
}

@Composable
private fun StatusLine(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, style = YallTheme.typography.body, color = color)
}

internal fun formatDate(epochMillis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMillis))
