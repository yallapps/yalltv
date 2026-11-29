package com.yallapps.yalltv.feature.live.tv

import com.yallapps.yalltv.domain.model.ChannelQuality
import com.yallapps.yalltv.core.designsystem.component.QualityBadges
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.yallapps.yalltv.feature.live.LivePreview
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.Text
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.EmptyState
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.tv.TvButton
import com.yallapps.yalltv.core.designsystem.component.tv.TvButtonStyle
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.component.tv.TvIcon
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.feature.live.LiveCallbacks
import com.yallapps.yalltv.feature.live.NowNextLines
import com.yallapps.yalltv.feature.live.OnAir
import com.yallapps.yalltv.feature.live.LiveUiState
import com.yallapps.yalltv.feature.live.R
import com.yallapps.yalltv.feature.live.emptyListMessage
import com.yallapps.yalltv.feature.live.filterEntries

/** Two-pane TV layout: categories on the left, channels on the right; Left/Right moves between panes. */
@Composable
internal fun LiveTvScreen(state: LiveUiState, channels: LazyPagingItems<LiveChannel>, callbacks: LiveCallbacks, preview: LivePreview? = null) {
    Column(Modifier.fillMaxSize().tvSafePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenHeader(title = stringResource(R.string.feature_live_title), subtitle = stringResource(R.string.feature_live_tv_hint), modifier = Modifier.weight(1f))
            if (state.hasSources) TvButton(stringResource(R.string.feature_guide_open), callbacks.onOpenGuide, icon = YallIcons.Guide, style = TvButtonStyle.Secondary)
        }
        Spacer(Modifier.height(YallSpacing.lg))
        when {
            state.loading -> Centered { LoadingIndicator() }
            !state.hasSources -> NoSource(callbacks.onAddSource)
            else -> Row(Modifier.fillMaxSize()) {
                CategoryPane(state, callbacks)
                Spacer(Modifier.width(YallSpacing.lg))
                Box(Modifier.weight(1f)) { ChannelPane(state, channels, callbacks) }
                if (preview != null) {
                    Spacer(Modifier.width(YallSpacing.lg))
                    PreviewPane(preview)
                }
            }
        }
    }
}

@Composable
private fun CategoryPane(state: LiveUiState, callbacks: LiveCallbacks) {
    val entries = filterEntries(state.categories)
    LazyColumn(
        modifier = Modifier.width(300.dp).fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.xs),
        contentPadding = PaddingValues(vertical = YallSpacing.xs),
    ) {
        items(entries, key = { it.filter.toString() }) { entry ->
            val selected = entry.filter == state.selected
            TvFocusCard(
                onClick = { callbacks.onSelect(entry.filter) },
                shape = YallShapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = YallSpacing.md, vertical = YallSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.label,
                        style = YallTheme.typography.label,
                        color = if (selected) YallTheme.colors.accent else YallTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (entry.locked) TvIcon(YallIcons.Lock, Modifier.size(18.dp), tint = YallTheme.colors.textTertiary)
                    entry.count?.let { Text(it.toString(), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary) }
                }
            }
        }
    }
}

@Composable
private fun ChannelPane(state: LiveUiState, channels: LazyPagingItems<LiveChannel>, callbacks: LiveCallbacks) {
    val refresh = channels.loadState.refresh
    when {
        refresh is LoadState.Loading && channels.itemCount == 0 -> Centered { LoadingIndicator() }
        channels.itemCount == 0 -> Centered {
            if (state.importing) {
                LoadingIndicator(label = stringResource(R.string.feature_live_importing))
            } else {
                val (title, message) = emptyListMessage(state.selected)
                EmptyState(title = title, message = message, icon = YallIcons.Live)
            }
        }
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("live_channels"),
            verticalArrangement = Arrangement.spacedBy(YallSpacing.xs),
            contentPadding = PaddingValues(vertical = YallSpacing.xs),
        ) {
            items(count = channels.itemCount, key = channels.itemKey { it.id }) { index ->
                val channel = channels[index] ?: return@items
                val onAir by remember(channel.id) { callbacks.onAir(channel.id) }.collectAsStateWithLifecycle(OnAir.Empty)
                TvChannelRow(
                    channel,
                    onAir,
                    onPlay = { callbacks.onPlay(channel) },
                    onLongPress = { callbacks.onToggleFavorite(channel) },
                    onFocused = { callbacks.onChannelFocused(channel.id) },
                )
            }
        }
    }
}

@Composable
private fun TvChannelRow(channel: LiveChannel, onAir: OnAir, onPlay: () -> Unit, onLongPress: () -> Unit, onFocused: () -> Unit = {}) {
    TvFocusCard(
        onClick = onPlay,
        onLongClick = onLongPress,
        shape = YallShapes.medium,
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocused() }.testTag("channel_${channel.id}"),
    ) {
        Row(Modifier.padding(horizontal = YallSpacing.md, vertical = YallSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            channel.number?.let {
                Text(it.toString(), style = YallTheme.typography.label, color = YallTheme.colors.textTertiary, modifier = Modifier.width(56.dp))
            }
            ChannelLogo(name = channel.name, logoUrl = channel.logoUrl, size = 52.dp)
            Spacer(Modifier.width(YallSpacing.md))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = channel.name,
                        style = YallTheme.typography.title,
                        color = YallTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val badges = remember(channel.name) { ChannelQuality.badges(channel.name) }
                    if (badges.isNotEmpty()) {
                        Spacer(Modifier.width(YallSpacing.xs))
                        QualityBadges(badges)
                    }
                }
                NowNextLines(onAir.nowNext, onAir.at)
            }
            if (channel.isFavorite) TvIcon(YallIcons.Star, Modifier.size(22.dp), tint = YallTheme.colors.accent)
        }
    }
}

/** Video of the focused channel; OK on the row continues it full screen without reconnecting. */
@OptIn(UnstableApi::class)
@Composable
private fun PreviewPane(preview: LivePreview) {
    Column(Modifier.width(PREVIEW_WIDTH).testTag("live_preview")) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black, YallShapes.medium),
            contentAlignment = Alignment.Center,
        ) {
            val player = preview.player
            if (player != null && !preview.failed) {
                AndroidView(
                    factory = { context ->
                        PlayerView(context).apply {
                            useController = false
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                        }
                    },
                    update = { it.player = player },
                    onRelease = { it.player = null },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            when {
                preview.failed -> Text(
                    stringResource(R.string.feature_live_preview_unavailable),
                    style = YallTheme.typography.caption,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(YallSpacing.md),
                )
                preview.loading -> LoadingIndicator()
                player == null -> TvIcon(YallIcons.Live, Modifier.size(40.dp), tint = Color.White.copy(alpha = 0.4f))
            }
        }
        Spacer(Modifier.height(YallSpacing.sm))
        Text(stringResource(R.string.feature_live_preview_hint), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
    }
}

private val PREVIEW_WIDTH = 440.dp

@Composable
private fun NoSource(onAddSource: () -> Unit) {
    val focus = remember { FocusRequester() }
    Centered {
        EmptyState(
            title = stringResource(R.string.feature_live_empty_title),
            message = stringResource(R.string.feature_live_empty_message),
            icon = YallIcons.Live,
            action = { TvButton(stringResource(R.string.feature_live_add_source), onAddSource, Modifier.focusRequester(focus), icon = YallIcons.Add) },
        )
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
