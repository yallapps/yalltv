package com.yallapps.yalltv.feature.movies

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.stringResource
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
import com.yallapps.yalltv.core.designsystem.component.formatClock
import com.yallapps.yalltv.core.designsystem.component.formatDuration
import com.yallapps.yalltv.core.designsystem.component.formatRating
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.Movie
import com.yallapps.yalltv.domain.model.DownloadItem
import com.yallapps.yalltv.domain.model.DownloadStatus
import kotlinx.serialization.Serializable

@Serializable
data object MoviesRoute

@Serializable
data class MovieDetailsRoute(val movieId: Long)

/** [onPlay] receives the movie id and whether to ignore the saved resume point. */
fun NavGraphBuilder.moviesScreens(
    formFactor: FormFactor,
    onOpenMovie: (movieId: Long) -> Unit,
    onPlay: (movieId: Long, fromStart: Boolean) -> Unit,
    onAddSource: () -> Unit,
) {
    val isTv = formFactor == FormFactor.TV
    composable<MoviesRoute> {
        val viewModel: MoviesViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val movies = viewModel.movies.collectAsLazyPagingItems()
        CatalogueScreen(
            texts = CatalogueTexts(
                title = stringResource(R.string.feature_movies_title),
                hint = stringResource(R.string.feature_movies_tv_hint),
                noSourceTitle = stringResource(R.string.feature_movies_empty_title),
                noSourceMessage = stringResource(R.string.feature_movies_empty_message),
                emptyTitle = if (state.filter.narrows) {
                    stringResource(com.yallapps.yalltv.core.designsystem.R.string.yall_filter_empty_title)
                } else {
                    stringResource(R.string.feature_movies_category_empty_title)
                },
                emptyMessage = if (state.filter.narrows) {
                    stringResource(com.yallapps.yalltv.core.designsystem.R.string.yall_filter_empty_message)
                } else {
                    stringResource(R.string.feature_movies_category_empty_message)
                },
                importing = stringResource(R.string.feature_movies_importing),
                addSource = stringResource(R.string.feature_movies_add_source),
            ),
            status = CatalogueStatus(
                loading = state.loading,
                hasSources = state.hasSources,
                importing = state.importing,
                pageLoading = movies.loadState.refresh is LoadState.Loading,
                itemCount = movies.itemCount,
            ),
            isTv = isTv,
            icon = YallIcons.Movies,
            filters = listOf(CatalogueFilter(null, stringResource(R.string.feature_movies_all), state.categories.sumOf { it.itemCount }.takeIf { it > 0 })) +
                state.categories.map { CatalogueFilter(it.id, it.name, it.itemCount, it.locked) },
            selected = state.selected,
            onSelect = viewModel::select,
            key = { index -> movies.peek(index)?.id ?: "placeholder_$index" },
            item = { index -> movies[index]?.toPosterItem() },
            onOpen = { onOpenMovie(it.id) },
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
    composable<MovieDetailsRoute> {
        val viewModel: MovieDetailsViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        MovieDetailsScreen(state, isTv, onPlay = { fromStart -> state.movie?.let { onPlay(it.id, fromStart) } }, onDownload = viewModel::onDownload)
    }
}

private fun Movie.toPosterItem() = PosterItem(
    id = id,
    title = name,
    posterUrl = posterUrl,
    subtitle = year?.toString(),
    progress = progress?.takeIf { it.resumable }?.fraction,
)

@Composable
internal fun MovieDetailsScreen(state: MovieDetailsUiState, isTv: Boolean, onPlay: (fromStart: Boolean) -> Unit, onDownload: () -> Unit = {}) {
    val movie = state.movie
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    when {
        state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        movie == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(stringResource(R.string.feature_movies_missing_title), stringResource(R.string.feature_movies_missing_message), icon = YallIcons.Movies)
        }
        else -> Box(Modifier.fillMaxSize()) {
            // TV: the title's artwork fills the stage behind its details.
            if (isTv) HeroBackdrop(movie.posterUrl, Modifier.fillMaxWidth().height(540.dp))
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(padding)) {
            val focus = remember { FocusRequester() }
            val progress = movie.progress?.takeIf { it.resumable }
            DetailsHeader(
                title = movie.name,
                posterUrl = movie.posterUrl,
                meta = listOfNotNull(movie.year?.toString(), formatDuration(movie.durationSeconds), formatRating(movie.rating)),
                plot = movie.plot,
                isTv = isTv,
                extra = progress?.let {
                    {
                        Column(Modifier.widthIn(max = 360.dp)) {
                            ProgressLine(it.fraction)
                            Spacer(Modifier.height(YallSpacing.xxs))
                            Text(
                                stringResource(R.string.feature_movies_progress, formatClock(it.positionMillis), formatClock(it.durationMillis)),
                                style = YallTheme.typography.caption,
                                color = YallTheme.colors.textTertiary,
                            )
                        }
                    }
                },
            ) {
                if (progress != null) {
                    AdaptiveButton(
                        stringResource(R.string.feature_movies_resume),
                        { onPlay(false) },
                        isTv,
                        Modifier.focusRequester(focus).testTag("movie_resume"),
                        icon = YallIcons.Play,
                    )
                    AdaptiveButton(stringResource(R.string.feature_movies_restart), { onPlay(true) }, isTv, style = ActionStyle.Secondary, icon = YallIcons.Refresh)
                } else {
                    AdaptiveButton(
                        stringResource(R.string.feature_movies_play),
                        { onPlay(true) },
                        isTv,
                        Modifier.focusRequester(focus).testTag("movie_play"),
                        icon = YallIcons.Play,
                    )
                }
                AdaptiveButton(
                    downloadLabel(state.download, state.downloadFailed),
                    onDownload,
                    isTv,
                    Modifier.testTag("movie_download"),
                    style = ActionStyle.Secondary,
                    icon = YallIcons.Download,
                )
            }
            LaunchedEffect(movie.id) { runCatching { focus.requestFocus() } }
            }
        }
    }
}

/** Label of the download button, which also says where the download stands. */
@Composable
internal fun downloadLabel(download: DownloadItem?, failed: Boolean = false): String = when (download?.status) {
    null -> stringResource(if (failed) R.string.downloads_unavailable else R.string.downloads_download)
    DownloadStatus.QUEUED -> stringResource(R.string.downloads_queued)
    DownloadStatus.DOWNLOADING -> stringResource(R.string.downloads_progress, (download.progress * 100).toInt())
    DownloadStatus.PAUSED -> stringResource(R.string.downloads_paused)
    DownloadStatus.COMPLETED -> stringResource(R.string.downloads_delete)
    DownloadStatus.FAILED -> stringResource(R.string.downloads_retry)
}
