package com.yallapps.yalltv.feature.home.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.HeroArtwork
import com.yallapps.yalltv.core.designsystem.component.tv.TvButton
import com.yallapps.yalltv.core.designsystem.component.tv.TvButtonStyle
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.component.tv.TvIcon
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.TvLayout
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.domain.model.HomeLayout
import com.yallapps.yalltv.domain.model.HomeRow
import com.yallapps.yalltv.domain.model.LiveChannel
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

/** What the TV stage shows: the title to resume, or a featured title (they rotate). */
private sealed interface HeroItem {
    data class Resume(val item: ContinueWatchingItem) : HeroItem
    data class Feature(val title: HomeTitle) : HeroItem
}

/**
 * TV home: a stage (the title to resume and featured titles, rotating, or a welcome) with its artwork framed on the
 * right and its main action focused first, then the profile's rows in its order. Focus starts at the top, so the
 * stage is never scrolled away on entry.
 */
@Composable
internal fun HomeTvScreen(
    state: HomeUiState,
    onShortcut: (HomeShortcut) -> Unit,
    onPlayRecent: (Long) -> Unit,
    onResume: (ContinueWatchingItem) -> Unit,
    onOpenTitle: (HomeTitle) -> Unit = {},
) {
    val ready = state as? HomeUiState.Ready
    // While loading, the default rows: shortcuts are usable at once.
    val rows = ready?.rows ?: HomeLayout().visible
    val recent = ready?.recent.orEmpty()
    val continueWatching = if (HomeRow.CONTINUE in rows) ready?.continueWatching.orEmpty() else emptyList()
    val discovery = ready?.discovery
    val heroItems = buildList {
        continueWatching.firstOrNull()?.let { add(HeroItem.Resume(it)) }
        discovery?.featured.orEmpty().forEach { add(HeroItem.Feature(it)) }
    }
    var heroIndex by remember { mutableIntStateOf(0) }
    val hero = heroItems.getOrNull(heroIndex % heroItems.size.coerceAtLeast(1))
    val primaryAction = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val colors = YallTheme.colors
    val profile: @Composable () -> Unit = { ProfileChip(state, isTv = true, onSwitch = { onShortcut(HomeShortcut.PROFILES) }) }
    val rowPadding = PaddingValues(horizontal = TvLayout.safeHorizontal, vertical = YallSpacing.sm)

    Box(Modifier.fillMaxSize().background(colors.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = YallSpacing.lg, bottom = TvLayout.safeVertical),
        ) {
            // Stage: text and actions on the left, the artwork in a rounded frame on the right.
            Row(
                Modifier.padding(horizontal = TvLayout.safeHorizontal),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1.2f).padding(end = YallSpacing.xl)) {
                    if (hero != null) {
                        HeroStage(
                            item = hero,
                            focus = primaryAction,
                            page = heroIndex % heroItems.size,
                            pages = heroItems.size,
                            onPrimary = {
                                when (hero) {
                                    is HeroItem.Resume -> onResume(hero.item)
                                    is HeroItem.Feature -> onOpenTitle(hero.title)
                                }
                            },
                            onBrowse = { onShortcut(if (hero.isSeries()) HomeShortcut.SERIES else HomeShortcut.MOVIES) },
                            trailing = profile,
                        )
                    } else {
                        WelcomeStage(
                            status = state.statusText(),
                            hasSources = (ready?.sourceCount ?: 0) > 0,
                            primaryAction = primaryAction,
                            onWatchLive = { onShortcut(HomeShortcut.LIVE) },
                            onGuide = { onShortcut(HomeShortcut.GUIDE) },
                            onAddSource = { onShortcut(HomeShortcut.SOURCES) },
                            trailing = profile,
                        )
                    }
                }
                Box(Modifier.weight(0.8f)) {
                    HeroArtwork(imageUrl = hero?.posterUrl(), modifier = Modifier.fillMaxWidth())
                }
            }

            rows.forEach { row ->
                key(row) {
                    when (row) {
                        HomeRow.FEATURED -> Unit // the stage
                        HomeRow.CONTINUE -> if (continueWatching.size > 1) {
                            Section(stringResource(R.string.feature_home_continue)) {
                                Box(Modifier.padding(start = TvLayout.safeHorizontal)) {
                                    ContinueWatchingRow(continueWatching.drop(1), isTv = true, onResume = onResume)
                                }
                            }
                        }
                        HomeRow.RECENT_CHANNELS -> if (recent.isNotEmpty()) {
                            Section(stringResource(R.string.feature_home_recent)) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.md), contentPadding = rowPadding) {
                                    items(recent, key = { it.id }) { channel -> ChannelTile(channel, onClick = { onPlayRecent(channel.id) }) }
                                }
                            }
                        }
                        HomeRow.NEW_MOVIES, HomeRow.TOP_MOVIES, HomeRow.TOP_SERIES -> {
                            val titles = when (row) {
                                HomeRow.NEW_MOVIES -> discovery?.newMovies
                                HomeRow.TOP_MOVIES -> discovery?.topMovies
                                else -> discovery?.topSeries
                            }.orEmpty()
                            if (titles.isNotEmpty()) {
                                Section(row.label()) { TitleRow(titles, isTv = true, onOpen = onOpenTitle, tag = "home_row_${row.name}", contentPadding = rowPadding) }
                            }
                        }
                        HomeRow.GENRES -> discovery?.genres.orEmpty().forEach { genreRow ->
                            Section(genreRow.genre.label()) {
                                TitleRow(genreRow.titles, isTv = true, onOpen = onOpenTitle, tag = "home_genre_${genreRow.genre.name}", contentPadding = rowPadding)
                            }
                        }
                        HomeRow.BROWSE -> Section(stringResource(R.string.feature_home_browse)) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.md), contentPadding = rowPadding) {
                                items(homeShortcuts, key = { it.shortcut }) { item ->
                                    TvFocusCard(
                                        onClick = { onShortcut(item.shortcut) },
                                        shape = CardShape,
                                        modifier = Modifier.size(width = CARD_WIDTH, height = CARD_HEIGHT).testTag("home_shortcut_${item.shortcut.name}"),
                                    ) {
                                        Column(
                                            Modifier.fillMaxSize().background(colors.surfaceElevated).padding(YallSpacing.md),
                                            verticalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Box(
                                                Modifier.size(40.dp).clip(YallShapes.pill).background(colors.accentMuted),
                                                contentAlignment = Alignment.Center,
                                            ) { TvIcon(item.icon, Modifier.size(20.dp), tint = colors.accentBright) }
                                            Text(stringResource(item.label), style = YallTheme.typography.label, color = colors.textPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(YallSpacing.lg))
        }
    }
    // Featured titles take turns on the stage; the focused button stays in place and acts on the current one.
    LaunchedEffect(heroItems.size) {
        if (heroItems.size > 1) {
            while (true) {
                delay(HERO_ROTATION_MS)
                heroIndex = (heroIndex + 1) % heroItems.size
            }
        }
    }
    // Land D-pad focus on the stage's main action instead of leaving it undefined.
    LaunchedEffect(ready != null) {
        if (ready != null) {
            runCatching { primaryAction.requestFocus() }
            // Focus changes may have scrolled the page while rows appeared: show the stage from the top.
            delay(STAGE_SETTLE_MS)
            scroll.scrollTo(0)
        }
    }
}

private fun HeroItem.isSeries(): Boolean = when (this) {
    is HeroItem.Resume -> item.type == ContentType.EPISODE
    is HeroItem.Feature -> title.isSeries
}

private fun HeroItem.posterUrl(): String? = when (this) {
    is HeroItem.Resume -> item.posterUrl
    is HeroItem.Feature -> title.posterUrl
}

/**
 * One layout for every stage item, so the focused buttons keep their place (and D-pad focus) when titles rotate.
 */
@Composable
private fun HeroStage(
    item: HeroItem,
    focus: FocusRequester,
    page: Int,
    pages: Int,
    onPrimary: () -> Unit,
    onBrowse: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val colors = YallTheme.colors
    val resume = (item as? HeroItem.Resume)?.item
    val feature = (item as? HeroItem.Feature)?.title
    Text(
        stringResource(if (resume != null) R.string.feature_home_overline_continue else R.string.feature_home_overline_featured),
        style = YallTheme.typography.overline,
        color = colors.accentBright,
    )
    Spacer(Modifier.height(YallSpacing.sm))
    Text(resume?.title ?: feature?.name.orEmpty(), style = YallTheme.typography.display, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    val subtitle = resume?.subtitle ?: feature?.meta()?.takeIf { it.isNotEmpty() }
    if (subtitle != null) {
        Spacer(Modifier.height(YallSpacing.xs))
        Text(subtitle, style = YallTheme.typography.body, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (feature?.plot != null) {
        Spacer(Modifier.height(YallSpacing.xs))
        Text(feature.plot, style = YallTheme.typography.body, color = colors.textTertiary, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
    if (resume != null) {
        Spacer(Modifier.height(YallSpacing.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(260.dp).height(5.dp).clip(YallShapes.pill).background(colors.textPrimary.copy(alpha = 0.16f))) {
                Box(Modifier.fillMaxWidth(resume.progress.fraction).height(5.dp).clip(YallShapes.pill).background(colors.accent))
            }
            Spacer(Modifier.width(YallSpacing.sm))
            val remainingMinutes = ((resume.progress.durationMillis - resume.progress.positionMillis) / 60_000).coerceAtLeast(1)
            Text(pluralStringResource(R.plurals.feature_home_remaining, remainingMinutes.toInt(), remainingMinutes.toInt()), style = YallTheme.typography.caption, color = colors.textTertiary)
        }
    }
    Spacer(Modifier.height(YallSpacing.lg))
    Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.md), verticalAlignment = Alignment.CenterVertically) {
        TvButton(
            stringResource(if (resume != null) R.string.feature_home_resume else R.string.feature_home_details),
            onPrimary,
            Modifier.focusRequester(focus).testTag("home_hero_primary"),
            icon = if (resume != null) YallIcons.Play else YallIcons.Info,
        )
        TvButton(
            stringResource(if (item.isSeries()) R.string.feature_home_shortcut_series else R.string.feature_home_shortcut_movies),
            onBrowse,
            style = TvButtonStyle.Secondary,
        )
        trailing()
    }
    if (pages > 1) {
        Spacer(Modifier.height(YallSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("home_hero_pages")) {
            repeat(pages) { index ->
                Box(
                    Modifier
                        .size(width = if (index == page) 18.dp else 6.dp, height = 6.dp)
                        .clip(YallShapes.pill)
                        .background(if (index == page) colors.accent else colors.textPrimary.copy(alpha = 0.25f)),
                )
            }
        }
    }
}

@Composable
private fun WelcomeStage(
    status: String,
    hasSources: Boolean,
    primaryAction: FocusRequester,
    onWatchLive: () -> Unit,
    onGuide: () -> Unit,
    onAddSource: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val colors = YallTheme.colors
    Text(stringResource(R.string.feature_home_overline_welcome), style = YallTheme.typography.overline, color = colors.accentBright)
    Spacer(Modifier.height(YallSpacing.sm))
    Text(stringResource(R.string.feature_home_tagline), style = YallTheme.typography.display, color = colors.textPrimary)
    Spacer(Modifier.height(YallSpacing.sm))
    Text(status, style = YallTheme.typography.body, color = colors.textSecondary)
    Spacer(Modifier.height(YallSpacing.lg))
    Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.md)) {
        if (hasSources) {
            TvButton(stringResource(R.string.feature_home_watch_live), onWatchLive, Modifier.focusRequester(primaryAction), icon = YallIcons.Live)
            TvButton(stringResource(R.string.feature_home_shortcut_guide), onGuide, style = TvButtonStyle.Secondary, icon = YallIcons.Guide)
        } else {
            TvButton(stringResource(R.string.feature_home_add_source), onAddSource, Modifier.focusRequester(primaryAction).testTag("home_hero_add_source"), icon = YallIcons.Add)
        }
        trailing()
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(YallSpacing.xl))
    Text(
        title,
        style = YallTheme.typography.title,
        color = YallTheme.colors.textPrimary,
        modifier = Modifier.padding(horizontal = TvLayout.safeHorizontal),
    )
    Spacer(Modifier.height(YallSpacing.xs))
    content()
}

@Composable
private fun ChannelTile(channel: LiveChannel, onClick: () -> Unit) {
    val colors = YallTheme.colors
    TvFocusCard(onClick = onClick, shape = CardShape, modifier = Modifier.size(width = CARD_WIDTH, height = CARD_HEIGHT)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.surfaceElevated)
                .padding(YallSpacing.md),
        ) {
            ChannelLogo(channel.name, channel.logoUrl, size = 48.dp, modifier = Modifier.align(Alignment.Center))
            Text(
                stringResource(R.string.feature_home_live_badge),
                style = YallTheme.typography.overline,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clip(YallShapes.small)
                    .background(colors.live)
                    .padding(horizontal = YallSpacing.xs, vertical = 2.dp),
            )
            Text(
                channel.name,
                style = YallTheme.typography.label,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

private const val STAGE_SETTLE_MS = 300L
private const val HERO_ROTATION_MS = 8_000L
private val CARD_WIDTH = 184.dp
private val CARD_HEIGHT = 104.dp
private val CardShape = RoundedCornerShape(14.dp)
