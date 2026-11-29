package com.yallapps.yalltv.feature.search

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.EmptyState
import com.yallapps.yalltv.core.designsystem.component.Poster
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.component.mobile.YallTextField
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.ProgrammeMatch
import kotlinx.serialization.Serializable
import java.text.DateFormat
import java.util.Date

@Serializable
data object SearchRoute

fun NavGraphBuilder.searchScreen(
    formFactor: FormFactor,
    onPlay: (channelId: Long) -> Unit,
    onOpenCategory: (categoryId: Long) -> Unit,
    onOpenMovie: (movieId: Long) -> Unit,
    onOpenSeries: (seriesId: Long) -> Unit,
) {
    composable<SearchRoute> {
        val viewModel: SearchViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SearchScreen(state, formFactor == FormFactor.TV, viewModel::onQueryChange, SearchActions(onPlay, onOpenCategory, onOpenMovie, onOpenSeries))
    }
}

@Composable
internal fun SearchScreen(
    state: SearchUiState,
    isTv: Boolean,
    onQueryChange: (String) -> Unit,
    actions: SearchActions,
) {
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    Column(Modifier.fillMaxSize().then(padding)) {
        ScreenHeader(title = stringResource(R.string.feature_search_title))
        Spacer(Modifier.heightIn(min = YallSpacing.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            YallTextField(
                value = state.query,
                onValueChange = onQueryChange,
                label = stringResource(R.string.feature_search_hint),
                modifier = Modifier.weight(1f, fill = false).widthIn(max = 720.dp).testTag("search_field"),
            )
            VoiceSearchButton(isTv = isTv, onResult = onQueryChange)
        }
        Spacer(Modifier.heightIn(min = YallSpacing.md))
        val results = state.results
        when {
            !state.hasSources -> Centered {
                EmptyState(stringResource(R.string.feature_search_empty_title), stringResource(R.string.feature_search_empty_message), icon = YallIcons.Search)
            }
            results == null -> Centered {
                EmptyState(stringResource(R.string.feature_search_prompt_title), stringResource(R.string.feature_search_prompt_message), icon = YallIcons.Search)
            }
            results.isEmpty -> Centered {
                EmptyState(stringResource(R.string.feature_search_no_result_title, results.query), stringResource(R.string.feature_search_no_result_message), icon = YallIcons.Search)
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(YallSpacing.xs), contentPadding = PaddingValues(bottom = YallSpacing.xl)) {
                if (results.categories.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.feature_search_categories), Modifier.padding(vertical = YallSpacing.xs)) }
                    items(results.categories, key = { "c${it.id}" }) { ResultRow(isTv, onClick = { actions.onOpenCategory(it.id) }) { CategoryContent(it) } }
                }
                if (results.channels.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.feature_search_channels), Modifier.padding(vertical = YallSpacing.xs)) }
                    items(results.channels, key = { "l${it.id}" }) { ResultRow(isTv, onClick = { actions.onPlay(it.id) }) { ChannelContent(it) } }
                }
                if (results.movies.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.feature_search_movies), Modifier.padding(vertical = YallSpacing.xs)) }
                    items(results.movies, key = { "m${it.id}" }) { ResultRow(isTv, onClick = { actions.onOpenMovie(it.id) }) { PosterContent(it.name, it.posterUrl, it.year?.toString()) } }
                }
                if (results.series.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.feature_search_series), Modifier.padding(vertical = YallSpacing.xs)) }
                    items(results.series, key = { "s${it.id}" }) { ResultRow(isTv, onClick = { actions.onOpenSeries(it.id) }) { PosterContent(it.name, it.posterUrl, it.year?.toString()) } }
                }
                if (results.programmes.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.feature_search_programmes), Modifier.padding(vertical = YallSpacing.xs)) }
                    items(results.programmes, key = { "p${it.programme.id}" }) { ResultRow(isTv, onClick = { actions.onPlay(it.channelId) }) { ProgrammeContent(it) } }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(isTv: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    if (isTv) {
        TvFocusCard(onClick = onClick, shape = YallShapes.medium, modifier = Modifier.fillMaxWidth().widthIn(max = 960.dp)) {
            Box(Modifier.padding(horizontal = YallSpacing.md, vertical = YallSpacing.sm)) { content() }
        }
    } else {
        Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(vertical = YallSpacing.xs), contentAlignment = Alignment.CenterStart) {
            content()
        }
    }
}

@Composable
private fun ChannelContent(channel: LiveChannel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChannelLogo(channel.name, channel.logoUrl, size = 44.dp)
        Spacer(Modifier.width(YallSpacing.sm))
        Text(channel.name, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CategoryContent(category: LiveCategory) {
    Column {
        Text(category.name, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary, maxLines = 1)
        Text(
            pluralStringResource(R.plurals.feature_search_category_count, category.channelCount, category.channelCount),
            style = YallTheme.typography.caption,
            color = YallTheme.colors.textTertiary,
        )
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

internal class SearchActions(
    val onPlay: (channelId: Long) -> Unit,
    val onOpenCategory: (categoryId: Long) -> Unit,
    val onOpenMovie: (movieId: Long) -> Unit,
    val onOpenSeries: (seriesId: Long) -> Unit,
)

@Composable
private fun PosterContent(title: String, posterUrl: String?, subtitle: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Poster(title, posterUrl, Modifier.width(36.dp))
        Spacer(Modifier.width(YallSpacing.sm))
        Column {
            Text(title, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary) }
        }
    }
}

@Composable
private fun ProgrammeContent(match: ProgrammeMatch) {
    val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    Column {
        Text(match.programme.title, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "${match.channelName} · ${format.format(Date(match.programme.startMillis))}",
            style = YallTheme.typography.caption,
            color = YallTheme.colors.textTertiary,
            maxLines = 1,
        )
    }
}

/**
 * Mic button: opens the system speech recognizer (Google TV / phone) and fills the search with what was said.
 * Hidden when the device has no recognizer. Audio is handled by the system, never by YallTV.
 */
@Composable
private fun VoiceSearchButton(isTv: Boolean, onResult: (String) -> Unit) {
    val context = LocalContext.current
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }
    val available = remember { intent.resolveActivity(context.packageManager) != null }
    if (!available) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onResult)
    }
    Spacer(Modifier.width(YallSpacing.sm))
    AdaptiveButton(
        text = stringResource(R.string.feature_search_voice),
        onClick = { runCatching { launcher.launch(intent) } },
        isTv = isTv,
        style = ActionStyle.Secondary,
        icon = YallIcons.Mic,
        modifier = Modifier.testTag("search_voice"),
    )
}
