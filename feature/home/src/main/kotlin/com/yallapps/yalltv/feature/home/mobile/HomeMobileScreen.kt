package com.yallapps.yalltv.feature.home.mobile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.component.YallLogo
import com.yallapps.yalltv.core.designsystem.component.mobile.YallCard
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.feature.home.ContinueWatchingRow
import com.yallapps.yalltv.feature.home.HomeShortcut
import com.yallapps.yalltv.feature.home.HomeUiState
import com.yallapps.yalltv.feature.home.R
import com.yallapps.yalltv.feature.home.ProfileChip
import com.yallapps.yalltv.feature.home.homeShortcuts
import com.yallapps.yalltv.feature.home.statusText

/** Responsive grid: 2 columns on phones, more on large phones and tablets. */
@Composable
internal fun HomeMobileScreen(
    state: HomeUiState,
    onShortcut: (HomeShortcut) -> Unit,
    onPlayRecent: (Long) -> Unit,
    onResume: (ContinueWatchingItem) -> Unit,
) {
    val recent = (state as? HomeUiState.Ready)?.recent.orEmpty()
    val continueWatching = (state as? HomeUiState.Ready)?.continueWatching.orEmpty()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(YallSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.sm),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                YallLogo(markSize = 32.dp)
                Spacer(Modifier.weight(1f))
                ProfileChip(state, isTv = false, onSwitch = { onShortcut(HomeShortcut.PROFILES) })
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            YallCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_home_tagline), style = YallTheme.typography.headline, color = YallTheme.colors.textPrimary)
                Spacer(Modifier.height(YallSpacing.xs))
                Text(state.statusText(), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
                if ((state as? HomeUiState.Ready)?.sourceCount == 0) {
                    Spacer(Modifier.height(YallSpacing.md))
                    AdaptiveButton(
                        text = stringResource(R.string.feature_home_add_source),
                        onClick = { onShortcut(HomeShortcut.SOURCES) },
                        isTv = false,
                        icon = YallIcons.Add,
                        modifier = Modifier.testTag("home_add_source"),
                    )
                }
            }
        }
        if (continueWatching.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel(stringResource(R.string.feature_home_continue)) }
            item(span = { GridItemSpan(maxLineSpan) }) { ContinueWatchingRow(continueWatching, isTv = false, onResume = onResume) }
        }
        if (recent.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel(stringResource(R.string.feature_home_recent)) }
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    items(recent, key = { it.id }) { channel ->
                        Column(
                            modifier = Modifier.width(96.dp).clickable { onPlayRecent(channel.id) }.padding(vertical = YallSpacing.xs),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ChannelLogo(channel.name, channel.logoUrl, size = 64.dp)
                            Spacer(Modifier.height(YallSpacing.xxs))
                            Text(
                                channel.name,
                                style = YallTheme.typography.caption,
                                color = YallTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel(stringResource(R.string.feature_home_browse)) }
        items(homeShortcuts, key = { it.shortcut }) { item ->
            YallCard(
                onClick = { onShortcut(item.shortcut) },
                modifier = Modifier.fillMaxWidth().testTag("home_shortcut_${item.shortcut.name}"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    Icon(painterResource(item.icon), contentDescription = null, tint = YallTheme.colors.accent, modifier = Modifier.size(28.dp))
                    Text(stringResource(item.label), style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
                }
            }
        }
    }
}
