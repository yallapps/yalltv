package com.yallapps.yalltv.feature.live.mobile

import com.yallapps.yalltv.domain.model.ChannelQuality
import com.yallapps.yalltv.core.designsystem.component.QualityBadges
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.EmptyState
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.mobile.YallButton
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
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

@Composable
internal fun LiveMobileScreen(state: LiveUiState, channels: LazyPagingItems<LiveChannel>, callbacks: LiveCallbacks) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(YallSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            ScreenHeader(title = stringResource(R.string.feature_live_title), modifier = Modifier.weight(1f))
            if (state.hasSources) {
                IconButton(onClick = callbacks.onOpenGuide, modifier = Modifier.testTag("live_open_guide")) {
                    Icon(painterResource(YallIcons.Guide), contentDescription = stringResource(R.string.feature_guide_open), tint = YallTheme.colors.textSecondary)
                }
            }
        }
        when {
            state.loading -> Centered { LoadingIndicator() }
            !state.hasSources -> Centered {
                EmptyState(
                    title = stringResource(R.string.feature_live_empty_title),
                    message = stringResource(R.string.feature_live_empty_message),
                    icon = YallIcons.Live,
                    action = { YallButton(stringResource(R.string.feature_live_add_source), callbacks.onAddSource, icon = YallIcons.Add) },
                )
            }
            else -> {
                val entries = filterEntries(state.categories)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = YallSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(YallSpacing.xs),
                ) {
                    items(entries, key = { it.filter.toString() }) { entry ->
                        FilterChip(
                            selected = entry.filter == state.selected,
                            onClick = { callbacks.onSelect(entry.filter) },
                            label = { Text(entry.label, maxLines = 1) },
                            leadingIcon = if (entry.locked) {
                                { Icon(painterResource(YallIcons.Lock), contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = YallTheme.colors.accentMuted,
                                selectedLabelColor = YallTheme.colors.accent,
                                labelColor = YallTheme.colors.textSecondary,
                            ),
                        )
                    }
                }
                ChannelList(state, channels, callbacks)
            }
        }
    }
}

@Composable
private fun ChannelList(state: LiveUiState, channels: LazyPagingItems<LiveChannel>, callbacks: LiveCallbacks) {
    when {
        channels.loadState.refresh is LoadState.Loading && channels.itemCount == 0 -> Centered { LoadingIndicator() }
        channels.itemCount == 0 -> Centered {
            if (state.importing) {
                LoadingIndicator(label = stringResource(R.string.feature_live_importing))
            } else {
                val (title, message) = emptyListMessage(state.selected)
                EmptyState(title = title, message = message, icon = YallIcons.Live)
            }
        }
        else -> LazyColumn(Modifier.fillMaxSize().testTag("live_channels"), contentPadding = PaddingValues(vertical = YallSpacing.xs)) {
            items(count = channels.itemCount, key = channels.itemKey { it.id }) { index ->
                val channel = channels[index] ?: return@items
                val onAir by remember(channel.id) { callbacks.onAir(channel.id) }.collectAsStateWithLifecycle(OnAir.Empty)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clickable { callbacks.onPlay(channel) }
                        .padding(start = YallSpacing.md, end = YallSpacing.xxs)
                        .testTag("channel_${channel.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChannelLogo(name = channel.name, logoUrl = channel.logoUrl, size = 44.dp)
                    Spacer(Modifier.width(YallSpacing.sm))
                    Column(Modifier.weight(1f).padding(vertical = YallSpacing.xs)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = listOfNotNull(channel.number?.toString(), channel.name).joinToString("  "),
                                style = YallTheme.typography.body,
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
                    IconButton(onClick = { callbacks.onToggleFavorite(channel) }) {
                        Icon(
                            painter = painterResource(if (channel.isFavorite) YallIcons.Star else YallIcons.StarOutline),
                            contentDescription = stringResource(
                                if (channel.isFavorite) R.string.feature_live_remove_favorite else R.string.feature_live_add_favorite,
                            ),
                            tint = if (channel.isFavorite) YallTheme.colors.accent else YallTheme.colors.textTertiary,
                        )
                    }
                }
                HorizontalDivider(color = YallTheme.colors.outline.copy(alpha = 0.4f), modifier = Modifier.padding(start = 72.dp))
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
