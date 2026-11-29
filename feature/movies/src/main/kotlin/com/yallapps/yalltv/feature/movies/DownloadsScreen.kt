package com.yallapps.yalltv.feature.movies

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
import com.yallapps.yalltv.core.designsystem.component.EmptyState
import com.yallapps.yalltv.core.designsystem.component.Poster
import com.yallapps.yalltv.core.designsystem.component.ProgressLine
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.DownloadItem
import com.yallapps.yalltv.domain.model.DownloadStatus
import com.yallapps.yalltv.domain.repository.DownloadRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
data object DownloadsRoute

@HiltViewModel
class DownloadsViewModel @Inject constructor(private val repository: DownloadRepository) : ViewModel() {
    val downloads: StateFlow<List<DownloadItem>?> = repository.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pause, resume or retry, depending on where the download stands. */
    fun toggle(item: DownloadItem) {
        when (item.status) {
            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> repository.pause(item.type, item.contentId)
            DownloadStatus.PAUSED, DownloadStatus.FAILED -> repository.resume(item.type, item.contentId)
            DownloadStatus.COMPLETED -> Unit
        }
    }

    fun remove(item: DownloadItem) = repository.remove(item.type, item.contentId)
}

fun NavGraphBuilder.downloadsScreen(formFactor: FormFactor, onPlay: (type: ContentType, contentId: Long) -> Unit) {
    composable<DownloadsRoute> {
        val viewModel: DownloadsViewModel = hiltViewModel()
        val downloads by viewModel.downloads.collectAsStateWithLifecycle()
        DownloadsScreen(downloads, formFactor == FormFactor.TV, onPlay, viewModel::toggle, viewModel::remove)
    }
}

@Composable
internal fun DownloadsScreen(
    downloads: List<DownloadItem>?,
    isTv: Boolean,
    onPlay: (ContentType, Long) -> Unit,
    onToggle: (DownloadItem) -> Unit,
    onRemove: (DownloadItem) -> Unit,
) {
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    Column(Modifier.fillMaxSize().then(padding).testTag("downloads_screen")) {
        ScreenHeader(stringResource(R.string.downloads_title), subtitle = stringResource(R.string.downloads_subtitle))
        Spacer(Modifier.height(YallSpacing.lg))
        when {
            downloads == null -> Unit
            downloads.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(stringResource(R.string.downloads_empty_title), stringResource(R.string.downloads_empty_message), icon = YallIcons.Download)
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(YallSpacing.sm), contentPadding = PaddingValues(bottom = YallSpacing.xl)) {
                items(downloads, key = { "${it.type}:${it.contentId}" }) { item -> DownloadRow(item, isTv, onPlay, onToggle, onRemove) }
            }
        }
    }
}

@Composable
private fun DownloadRow(item: DownloadItem, isTv: Boolean, onPlay: (ContentType, Long) -> Unit, onToggle: (DownloadItem) -> Unit, onRemove: (DownloadItem) -> Unit) {
    Row(
        Modifier
            .widthIn(max = 960.dp)
            .fillMaxWidth()
            .background(YallTheme.colors.surfaceElevated, YallShapes.medium)
            .padding(YallSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Poster(item.title, item.posterUrl, Modifier.width(if (isTv) 72.dp else 56.dp))
        Spacer(Modifier.width(YallSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            item.subtitle?.let { Text(it, style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary, maxLines = 1) }
            Spacer(Modifier.height(YallSpacing.xxs))
            Text(downloadLabel(item), style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
            if (item.status != DownloadStatus.COMPLETED) {
                Spacer(Modifier.height(YallSpacing.xxs))
                Box(Modifier.widthIn(max = 360.dp)) { ProgressLine(item.progress) }
            }
            Spacer(Modifier.height(YallSpacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.xs)) {
                if (item.status == DownloadStatus.COMPLETED) {
                    AdaptiveButton(stringResource(R.string.downloads_play), { onPlay(item.type, item.contentId) }, isTv, icon = YallIcons.Play)
                } else {
                    AdaptiveButton(downloadLabel(item), { onToggle(item) }, isTv, style = ActionStyle.Secondary)
                }
                AdaptiveButton(stringResource(R.string.downloads_remove), { onRemove(item) }, isTv, style = ActionStyle.Secondary, icon = YallIcons.Delete)
            }
        }
    }
}
