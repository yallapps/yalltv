package com.yallapps.yalltv.feature.series

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.CatalogueFilter
import com.yallapps.yalltv.core.designsystem.component.CatalogueScreen
import com.yallapps.yalltv.core.designsystem.component.CatalogueStatus
import com.yallapps.yalltv.core.designsystem.component.CatalogueTexts
import com.yallapps.yalltv.core.designsystem.component.DetailsHeader
import com.yallapps.yalltv.core.designsystem.component.EmptyState
import com.yallapps.yalltv.core.designsystem.component.HeroBackdrop
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.PosterItem
import com.yallapps.yalltv.core.designsystem.component.ProgressLine
import com.yallapps.yalltv.core.designsystem.component.formatDuration
import com.yallapps.yalltv.core.designsystem.component.formatRating
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.DownloadItem
import com.yallapps.yalltv.domain.model.DownloadStatus
import com.yallapps.yalltv.domain.model.Episode
import com.yallapps.yalltv.domain.model.Series
import kotlinx.serialization.Serializable

@Serializable
data object SeriesRoute

@Serializable
data class SeriesDetailsRoute(val seriesId: Long)

/** [onPlayEpisode] receives the episode id; playback resumes from the saved point when there is one. */
fun NavGraphBuilder.seriesScreens(
    formFactor: FormFactor,
    onOpenSeries: (seriesId: Long) -> Unit,
    onPlayEpisode: (episodeId: Long) -> Unit,
    onAddSource: () -> Unit,
) {
    val isTv = formFactor == FormFactor.TV
    composable<SeriesRoute> {
        val viewModel: SeriesViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val series = viewModel.series.collectAsLazyPagingItems()
        CatalogueScreen(
            texts = CatalogueTexts(
                title = stringResource(R.string.feature_series_title),
                hint = stringResource(R.string.feature_series_tv_hint),
                noSourceTitle = stringResource(R.string.feature_series_empty_title),
                noSourceMessage = stringResource(R.string.feature_series_empty_message),
                emptyTitle = if (state.filter.narrows) {
                    stringResource(com.yallapps.yalltv.core.designsystem.R.string.yall_filter_empty_title)
                } else {
                    stringResource(R.string.feature_series_category_empty_title)
                },
                emptyMessage = if (state.filter.narrows) {
                    stringResource(com.yallapps.yalltv.core.designsystem.R.string.yall_filter_empty_message)
                } else {
                    stringResource(R.string.feature_series_category_empty_message)
                },
                importing = stringResource(R.string.feature_series_importing),
                addSource = stringResource(R.string.feature_series_add_source),
            ),
            status = CatalogueStatus(
                loading = state.loading,
                hasSources = state.hasSources,
                importing = state.importing,
                pageLoading = series.loadState.refresh is LoadState.Loading,
                itemCount = series.itemCount,
            ),
            isTv = isTv,
            icon = YallIcons.Series,
            filters = listOf(CatalogueFilter(null, stringResource(R.string.feature_series_all), state.categories.sumOf { it.itemCount }.takeIf { it > 0 })) +
                state.categories.map { CatalogueFilter(it.id, it.name, it.itemCount, it.locked) },
            selected = state.selected,
            onSelect = viewModel::select,
            key = { index -> series.peek(index)?.id ?: "placeholder_$index" },
            item = { index -> series[index]?.toPosterItem() },
            onOpen = { onOpenSeries(it.id) },
            onAddSource = onAddSource,
            toolbar = {
                val filter = state.filter
                com.yallapps.yalltv.core.designsystem.component.CatalogueSortBar(
                    sort = filter.sort.ordinal,
                    decade = filter.decade,
                    minRating = filter.minRating,
                    decades = com.yallapps.yalltv.domain.model.VodFilter.DECADES,
                    ratings = com.yallapps.yalltv.domain.model.VodFilter.MIN_RATINGS,
                    onSort = { viewModel.setFilter(filter.copy(sort = com.yallapps.yalltv.domain.model.VodSort.entries[it])) },
                    onDecade = { viewModel.setFilter(filter.copy(decade = it)) },
                    onMinRating = { viewModel.setFilter(filter.copy(minRating = it)) },
                    isTv = isTv,
                )
            },
        )
    }
    composable<SeriesDetailsRoute> {
        val viewModel: SeriesDetailsViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SeriesDetailsScreen(
            state,
            isTv,
            onSelectSeason = viewModel::selectSeason,
            onRetry = viewModel::retry,
            onPlayEpisode = onPlayEpisode,
            onDownloadEpisode = viewModel::onEpisodeDownload,
            onDownloadSeason = viewModel::onSeasonDownload,
        )
    }
}

private fun Series.toPosterItem() = PosterItem(id = id, title = name, posterUrl = posterUrl, subtitle = year?.toString())

@Composable
internal fun SeriesDetailsScreen(
    state: SeriesDetailsUiState,
    isTv: Boolean,
    onSelectSeason: (Int) -> Unit,
    onRetry: () -> Unit,
    onPlayEpisode: (Long) -> Unit,
    onDownloadEpisode: (Episode) -> Unit = {},
    onDownloadSeason: () -> Unit = {},
) {
    val series = state.series
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        return
    }
    if (series == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(stringResource(R.string.feature_series_missing_title), stringResource(R.string.feature_series_missing_message), icon = YallIcons.Series)
        }
        return
    }
    val focus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize()) {
    // TV: the series artwork fills the stage behind its details.
    if (isTv) HeroBackdrop(series.posterUrl, Modifier.fillMaxWidth().height(540.dp))
    LazyColumn(
        modifier = Modifier.fillMaxSize().then(padding).testTag("series_details"),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.xs),
        contentPadding = PaddingValues(bottom = YallSpacing.xl),
    ) {
        item(key = "header") {
            Column {
                DetailsHeader(
                    title = series.name,
                    posterUrl = series.posterUrl,
                    meta = listOfNotNull(
                        series.year?.toString(),
                        state.seasons.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.feature_series_season_count, it, it) },
                        formatRating(series.rating),
                    ),
                    plot = series.plot,
                    isTv = isTv,
                ) {
                    val next = state.continueWith
                    if (next != null) {
                        val label = if (next.progress?.resumable == true) R.string.feature_series_resume else R.string.feature_series_play
                        AdaptiveButton(
                            stringResource(label, next.season, next.episode),
                            { onPlayEpisode(next.id) },
                            isTv,
                            Modifier.focusRequester(focus).testTag("series_continue"),
                            icon = YallIcons.Play,
                        )
                    }
                    if (state.episodes.isNotEmpty()) {
                        AdaptiveButton(
                            seasonDownloadLabel(state),
                            onDownloadSeason,
                            isTv,
                            Modifier.testTag("season_download"),
                            style = ActionStyle.Secondary,
                            icon = YallIcons.Download,
                        )
                    }
                }
                Spacer(Modifier.height(YallSpacing.lg))
            }
        }
        if (state.seasons.size > 1) {
            item(key = "seasons") {
                SeasonSelector(state.seasons, state.selectedSeason, isTv, onSelectSeason)
                Spacer(Modifier.height(YallSpacing.sm))
            }
        }
        when (val status = state.status) {
            EpisodesStatus.Loading -> item(key = "loading") { LoadingIndicator(label = stringResource(R.string.feature_series_loading_episodes)) }
            is EpisodesStatus.Failed -> item(key = "error") {
                Column {
                    Text(stringResource(R.string.feature_series_episodes_failed), style = YallTheme.typography.body, color = YallTheme.colors.error)
                    Spacer(Modifier.height(YallSpacing.sm))
                    AdaptiveButton(
                        stringResource(R.string.feature_series_retry),
                        onRetry,
                        isTv,
                        if (state.continueWith == null) Modifier.focusRequester(focus) else Modifier,
                        style = ActionStyle.Secondary,
                        icon = YallIcons.Refresh,
                    )
                }
            }
            EpisodesStatus.Ready -> if (state.episodes.isEmpty()) {
                item(key = "empty") { Text(stringResource(R.string.feature_series_no_episodes), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary) }
            }
        }
        items(state.episodes, key = { it.id }) { episode ->
            EpisodeRow(
                episode,
                isTv,
                download = state.downloads[episode.id],
                downloadFailed = episode.id in state.downloadFailed,
                onPlay = { onPlayEpisode(episode.id) },
                onDownload = { onDownloadEpisode(episode) },
            )
        }
    }
    }
    LaunchedEffect(series.id, state.continueWith != null, state.status is EpisodesStatus.Failed) { runCatching { focus.requestFocus() } }
}

@Composable
private fun SeasonSelector(seasons: List<Int>, selected: Int?, isTv: Boolean, onSelect: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.xs), contentPadding = PaddingValues(vertical = YallSpacing.xxs)) {
        items(seasons, key = { it }) { season ->
            val label = stringResource(R.string.feature_series_season, season)
            if (isTv) {
                TvFocusCard(onClick = { onSelect(season) }, shape = YallShapes.pill, modifier = Modifier.testTag("season_$season")) {
                    Text(
                        label,
                        style = YallTheme.typography.label,
                        color = if (season == selected) YallTheme.colors.accent else YallTheme.colors.textPrimary,
                        modifier = Modifier.padding(horizontal = YallSpacing.lg, vertical = YallSpacing.xs),
                    )
                }
            } else {
                FilterChip(
                    selected = season == selected,
                    onClick = { onSelect(season) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = YallTheme.colors.accentMuted,
                        selectedLabelColor = YallTheme.colors.accent,
                        labelColor = YallTheme.colors.textSecondary,
                    ),
                    modifier = Modifier.testTag("season_$season"),
                )
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    isTv: Boolean,
    download: DownloadItem?,
    downloadFailed: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
) {
    val content: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = YallSpacing.md, vertical = YallSpacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${episode.episode}",
                    style = YallTheme.typography.title,
                    color = YallTheme.colors.textTertiary,
                    modifier = Modifier.width(48.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(episode.title, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val meta = listOfNotNull(
                        formatDuration(episode.durationSeconds),
                        if (episode.progress?.completed == true) stringResource(R.string.feature_series_watched) else null,
                        if (download?.status == DownloadStatus.COMPLETED) stringResource(R.string.feature_series_downloaded) else null,
                    )
                    if (meta.isNotEmpty()) Text(meta.joinToString("  ·  "), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
                    if (!episode.plot.isNullOrBlank()) {
                        Text(episode.plot!!, style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            episode.progress?.takeIf { it.resumable }?.let {
                Spacer(Modifier.height(YallSpacing.xs))
                ProgressLine(it.fraction, Modifier.padding(start = 48.dp))
            }
        }
    }
    // The download button sits beside the row: on TV, D-pad right reaches it from the episode.
    Row(Modifier.fillMaxWidth().widthIn(max = 1100.dp), verticalAlignment = Alignment.CenterVertically) {
        val modifier = Modifier.weight(1f).testTag("episode_${episode.id}")
        if (isTv) {
            TvFocusCard(onClick = onPlay, shape = YallShapes.medium, modifier = modifier) { content() }
        } else {
            Box(modifier.heightIn(min = 56.dp).clickable(onClick = onPlay)) { content() }
        }
        Spacer(Modifier.width(YallSpacing.sm))
        AdaptiveButton(
            episodeDownloadLabel(download, downloadFailed),
            onDownload,
            isTv,
            Modifier.testTag("episode_download_${episode.id}"),
            style = ActionStyle.Secondary,
            icon = YallIcons.Download,
        )
    }
}

/** Short label of an episode's download button, which also says where the download stands. */
@Composable
private fun episodeDownloadLabel(download: DownloadItem?, failed: Boolean): String = when (download?.status) {
    null -> stringResource(if (failed) R.string.feature_series_download_unavailable else R.string.feature_series_download)
    DownloadStatus.QUEUED -> stringResource(R.string.feature_series_download_queued)
    DownloadStatus.DOWNLOADING -> stringResource(R.string.feature_series_download_progress, (download.progress * 100).toInt())
    DownloadStatus.PAUSED -> stringResource(R.string.feature_series_download_paused)
    DownloadStatus.COMPLETED -> stringResource(R.string.feature_series_download_delete)
    DownloadStatus.FAILED -> stringResource(R.string.feature_series_download_retry)
}

@Composable
private fun seasonDownloadLabel(state: SeriesDetailsUiState): String = when (val season = state.seasonDownload) {
    SeasonDownload.None -> stringResource(R.string.feature_series_download_season, state.selectedSeason ?: 1)
    is SeasonDownload.Partial -> stringResource(R.string.feature_series_season_downloading, season.completed, season.total)
    SeasonDownload.Completed -> stringResource(R.string.feature_series_season_downloaded)
}
