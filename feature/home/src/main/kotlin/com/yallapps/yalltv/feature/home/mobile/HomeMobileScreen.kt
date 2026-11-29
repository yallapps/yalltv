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
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.Poster
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.component.YallLogo
import com.yallapps.yalltv.core.designsystem.component.mobile.YallCard
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.domain.model.HomeLayout
import com.yallapps.yalltv.domain.model.HomeRow
import com.yallapps.yalltv.feature.home.ContinueWatchingRow
import com.yallapps.yalltv.feature.home.HomeShortcut
import com.yallapps.yalltv.feature.home.HomeTitle
import com.yallapps.yalltv.feature.home.HomeUiState
import com.yallapps.yalltv.feature.home.ProfileChip
import com.yallapps.yalltv.feature.home.R
import com.yallapps.yalltv.feature.home.TitleRow
import com.yallapps.yalltv.feature.home.homeShortcuts
import com.yallapps.yalltv.feature.home.label
import com.yallapps.yalltv.feature.home.meta
import com.yallapps.yalltv.feature.home.statusText
import kotlinx.coroutines.delay

/** Responsive grid: 2 columns on phones, more on large phones and tablets; rows follow the profile's order. */
@Composable
internal fun HomeMobileScreen(
    state: HomeUiState,
    onShortcut: (HomeShortcut) -> Unit,
    onPlayRecent: (Long) -> Unit,
    onResume: (ContinueWatchingItem) -> Unit,
    onOpenTitle: (HomeTitle) -> Unit = {},
) {
    val ready = state as? HomeUiState.Ready
    // While loading, the default rows: shortcuts are usable at once.
    val rows = ready?.rows ?: HomeLayout().visible
    val featured = ready?.discovery?.featured.orEmpty()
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
        if (featured.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "featured") { FeaturedCard(featured, onOpenTitle) }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                YallCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.feature_home_tagline), style = YallTheme.typography.headline, color = YallTheme.colors.textPrimary)
                    Spacer(Modifier.height(YallSpacing.xs))
                    Text(state.statusText(), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
                    if (ready?.sourceCount == 0) {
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
        }
        rows.forEach { row -> homeRow(row, state, onShortcut, onPlayRecent, onResume, onOpenTitle) }
    }
}

private fun LazyGridScope.homeRow(
    row: HomeRow,
    state: HomeUiState,
    onShortcut: (HomeShortcut) -> Unit,
    onPlayRecent: (Long) -> Unit,
    onResume: (ContinueWatchingItem) -> Unit,
    onOpenTitle: (HomeTitle) -> Unit,
) {
    val ready = state as? HomeUiState.Ready ?: HomeUiState.Ready(sourceCount = 0)
    val discovery = ready.discovery
    fun titled(key: String, title: @Composable () -> String, content: @Composable () -> Unit) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "${key}_label") { SectionLabel(title()) }
        item(span = { GridItemSpan(maxLineSpan) }, key = key) { content() }
    }
    when (row) {
        HomeRow.FEATURED -> Unit // the card at the top
        HomeRow.CONTINUE -> if (ready.continueWatching.isNotEmpty()) {
            titled("continue", { stringResource(R.string.feature_home_continue) }) { ContinueWatchingRow(ready.continueWatching, isTv = false, onResume = onResume) }
        }
        HomeRow.RECENT_CHANNELS -> if (ready.recent.isNotEmpty()) {
            titled("recent", { stringResource(R.string.feature_home_recent) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    items(ready.recent, key = { it.id }) { channel ->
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
        HomeRow.NEW_MOVIES, HomeRow.TOP_MOVIES, HomeRow.TOP_SERIES -> {
            val titles = when (row) {
                HomeRow.NEW_MOVIES -> discovery.newMovies
                HomeRow.TOP_MOVIES -> discovery.topMovies
                else -> discovery.topSeries
            }
            if (titles.isNotEmpty()) {
                titled(row.name, { row.label() }) { TitleRow(titles, isTv = false, onOpen = onOpenTitle, tag = "home_row_${row.name}") }
            }
        }
        HomeRow.GENRES -> discovery.genres.forEach { genreRow ->
            titled("genre_${genreRow.genre.name}", { genreRow.genre.label() }) {
                TitleRow(genreRow.titles, isTv = false, onOpen = onOpenTitle, tag = "home_genre_${genreRow.genre.name}")
            }
        }
        HomeRow.BROWSE -> {
            item(span = { GridItemSpan(maxLineSpan) }, key = "browse_label") { SectionLabel(stringResource(R.string.feature_home_browse)) }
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
}

/** Featured titles taking turns; a tap opens the one shown. */
@Composable
private fun FeaturedCard(titles: List<HomeTitle>, onOpen: (HomeTitle) -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    val title = titles[index % titles.size]
    LaunchedEffect(titles.size) {
        if (titles.size > 1) {
            while (true) {
                delay(FEATURED_ROTATION_MS)
                index = (index + 1) % titles.size
            }
        }
    }
    YallCard(Modifier.fillMaxWidth().testTag("home_featured"), onClick = { onOpen(title) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.md)) {
            Poster(title.name, title.posterUrl, Modifier.width(96.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.feature_home_overline_featured), style = YallTheme.typography.overline, color = YallTheme.colors.accent)
                Spacer(Modifier.height(YallSpacing.xxs))
                Text(title.name, style = YallTheme.typography.headline, color = YallTheme.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = title.meta()
                if (meta.isNotEmpty()) Text(meta, style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
                title.plot?.let {
                    Spacer(Modifier.height(YallSpacing.xs))
                    Text(it, style = YallTheme.typography.body, color = YallTheme.colors.textTertiary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private const val FEATURED_ROTATION_MS = 8_000L
