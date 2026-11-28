package com.yallapps.yalltv.feature.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.mobile.YallCard
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.component.tv.TvIcon
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

private class SimpleTile(val shortcut: HomeShortcut, @DrawableRes val icon: Int, @StringRes val label: Int)

private val SIMPLE_TILES = listOf(
    SimpleTile(HomeShortcut.LIVE, YallIcons.Live, R.string.feature_home_shortcut_live),
    SimpleTile(HomeShortcut.GUIDE, YallIcons.Guide, R.string.feature_home_shortcut_guide),
    SimpleTile(HomeShortcut.MOVIES, YallIcons.Movies, R.string.feature_home_shortcut_movies),
    SimpleTile(HomeShortcut.SERIES, YallIcons.Series, R.string.feature_home_shortcut_series),
    SimpleTile(HomeShortcut.SEARCH, YallIcons.Search, R.string.feature_home_shortcut_search),
    SimpleTile(HomeShortcut.SETTINGS, YallIcons.Settings, R.string.feature_home_shortcut_settings),
)

/** Simple mode (per profile): six large tiles and nothing else, for children or anyone who wants it plain. */
@Composable
internal fun SimpleHomeScreen(isTv: Boolean, onShortcut: (HomeShortcut) -> Unit) {
    val first = remember { FocusRequester() }
    if (isTv) LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Column(
        Modifier
            .fillMaxSize()
            .then(if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md))
            .testTag("simple_home"),
        verticalArrangement = Arrangement.spacedBy(if (isTv) YallSpacing.lg else YallSpacing.md),
    ) {
        val columns = if (isTv) 3 else 2
        SIMPLE_TILES.chunked(columns).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(if (isTv) YallSpacing.lg else YallSpacing.md)) {
                row.forEachIndexed { index, tile ->
                    val tileModifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .testTag("simple_${tile.shortcut.name}")
                        .then(if (rowIndex == 0 && index == 0) Modifier.focusRequester(first) else Modifier)
                    if (isTv) {
                        TvFocusCard(onClick = { onShortcut(tile.shortcut) }, modifier = tileModifier) {
                            TileContent(tile, isTv = true, modifier = Modifier.align(Alignment.Center))
                        }
                    } else {
                        YallCard(tileModifier, onClick = { onShortcut(tile.shortcut) }) {
                            TileContent(tile, isTv = false, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileContent(tile: SimpleTile, isTv: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val iconSize = if (isTv) 72.dp else 48.dp
        if (isTv) {
            TvIcon(tile.icon, Modifier.size(iconSize), tint = YallTheme.colors.accent)
        } else {
            Icon(painterResource(tile.icon), contentDescription = null, tint = YallTheme.colors.accent, modifier = Modifier.size(iconSize))
        }
        Spacer(Modifier.height(YallSpacing.md))
        Text(
            stringResource(tile.label),
            style = YallTheme.typography.headline,
            color = YallTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
}
