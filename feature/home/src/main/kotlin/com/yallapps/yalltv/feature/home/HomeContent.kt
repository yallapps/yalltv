package com.yallapps.yalltv.feature.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.ProfileAvatar
import com.yallapps.yalltv.core.designsystem.component.Poster
import com.yallapps.yalltv.core.designsystem.component.ProgressLine
import com.yallapps.yalltv.core.designsystem.component.profileDisplayName
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ContinueWatchingItem

/** Presentation data shared by the TV and mobile Home screens. */
internal data class ShortcutItem(val shortcut: HomeShortcut, @StringRes val label: Int, @DrawableRes val icon: Int)

internal val homeShortcuts = listOf(
    ShortcutItem(HomeShortcut.LIVE, R.string.feature_home_shortcut_live, YallIcons.Live),
    ShortcutItem(HomeShortcut.GUIDE, R.string.feature_home_shortcut_guide, YallIcons.Guide),
    ShortcutItem(HomeShortcut.MOVIES, R.string.feature_home_shortcut_movies, YallIcons.Movies),
    ShortcutItem(HomeShortcut.SERIES, R.string.feature_home_shortcut_series, YallIcons.Series),
    ShortcutItem(HomeShortcut.SOURCES, R.string.feature_home_shortcut_sources, YallIcons.Playlist),
    ShortcutItem(HomeShortcut.SUPPORT, R.string.feature_home_shortcut_support, YallIcons.Star),
)

@Composable
internal fun HomeUiState.statusText(): String = when (this) {
    HomeUiState.Loading -> stringResource(R.string.feature_home_status_loading)
    is HomeUiState.Ready -> if (sourceCount == 0) {
        stringResource(R.string.feature_home_status_no_source)
    } else {
        pluralStringResource(R.plurals.feature_home_status_sources, sourceCount, sourceCount)
    }
}

/** "Continue watching": unfinished movies and episodes, most recent first. */
@Composable
internal fun ContinueWatchingRow(
    items: List<ContinueWatchingItem>,
    isTv: Boolean,
    onResume: (ContinueWatchingItem) -> Unit,
    firstItemFocus: FocusRequester? = null,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(if (isTv) YallSpacing.md else YallSpacing.sm),
        contentPadding = PaddingValues(vertical = YallSpacing.xs),
        modifier = Modifier.testTag("home_continue_watching"),
    ) {
        items(items.size, key = { "${items[it].type}_${items[it].contentId}" }) { index ->
            val item = items[index]
            val focus = if (index == 0 && firstItemFocus != null) Modifier.focusRequester(firstItemFocus) else Modifier
            val modifier = focus.width(if (isTv) 150.dp else 112.dp)
            val content: @Composable () -> Unit = {
                Column {
                    Box {
                        Poster(item.title, item.posterUrl, Modifier.fillMaxWidth())
                        ProgressLine(item.progress.fraction, Modifier.align(Alignment.BottomCenter).padding(YallSpacing.xs))
                    }
                    Text(
                        item.title,
                        style = YallTheme.typography.label,
                        color = YallTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = YallSpacing.xs, vertical = YallSpacing.xxs),
                    )
                    Text(
                        item.subtitle.orEmpty(),
                        style = YallTheme.typography.caption,
                        color = YallTheme.colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = YallSpacing.xs, end = YallSpacing.xs, bottom = YallSpacing.xs),
                    )
                }
            }
            if (isTv) {
                TvFocusCard(onClick = { onResume(item) }, shape = YallShapes.medium, modifier = modifier) { content() }
            } else {
                Box(modifier.clip(YallShapes.medium).clickable { onResume(item) }) { content() }
            }
        }
    }
}

/** Active profile with a "switch" action (opens the profile picker). */
@Composable
internal fun ProfileChip(state: HomeUiState, isTv: Boolean, onSwitch: () -> Unit) {
    val profile = (state as? HomeUiState.Ready)?.profile ?: return
    val content: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = YallSpacing.sm, vertical = YallSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(profile.name, profile.colorIndex, size = 32.dp)
            Spacer(Modifier.width(YallSpacing.xs))
            Text(profileDisplayName(profile.name), style = YallTheme.typography.label, color = YallTheme.colors.textPrimary, maxLines = 1)
        }
    }
    val modifier = Modifier.testTag("home_profile")
    if (isTv) {
        TvFocusCard(onClick = onSwitch, shape = YallShapes.pill, modifier = modifier) { content() }
    } else {
        Box(modifier.clip(YallShapes.pill).clickable(onClick = onSwitch)) { content() }
    }
}
