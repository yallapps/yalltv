package com.yallapps.yalltv.feature.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.AdaptiveToggleRow
import com.yallapps.yalltv.core.designsystem.component.ChoiceDialog
import com.yallapps.yalltv.core.designsystem.component.ChoiceOption
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.AspectPreference
import com.yallapps.yalltv.domain.model.CatalogueKind
import com.yallapps.yalltv.domain.model.HomeRow
import com.yallapps.yalltv.domain.model.ProfilePreferences
import com.yallapps.yalltv.domain.model.StartScreen
import java.util.Locale

private enum class LanguagePicker { AUDIO, SUBTITLES }

@Composable
internal fun PersonalizationScreen(state: PersonalizationUiState, isTv: Boolean, viewModel: PersonalizationViewModel) {
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        return
    }
    var picker by rememberSaveable { mutableStateOf<LanguagePicker?>(null) }
    val prefs = state.preferences
    val padding = if (isTv) Modifier.padding(horizontal = 48.dp, vertical = 27.dp) else Modifier.padding(YallSpacing.md)
    LazyColumn(
        Modifier.fillMaxSize().then(padding).testTag("personalization_screen"),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.sm),
        contentPadding = PaddingValues(bottom = YallSpacing.xl),
    ) {
        item { ScreenHeader(stringResource(R.string.personal_title), subtitle = stringResource(R.string.personal_subtitle)) }

        item {
            AdaptiveToggleRow(
                title = stringResource(R.string.personal_simple_mode),
                subtitle = stringResource(R.string.personal_simple_mode_help),
                checked = state.simpleMode,
                onCheckedChange = viewModel::setSimpleMode,
                isTv = isTv,
            )
        }

        if (!state.simpleMode) {
            item { SectionLabel(stringResource(R.string.personal_home_rows)) }
            item { Text(stringResource(R.string.personal_home_rows_help), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary) }
            val order = state.homeLayout.order
            itemsIndexed(order, key = { _, row -> "home_row_${row.name}" }) { index, row ->
                val visible = state.homeLayout.isVisible(row)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1000.dp)
                        .padding(vertical = YallSpacing.xxs)
                        .testTag("personal_home_row_${row.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        homeRowLabel(row),
                        style = YallTheme.typography.body,
                        color = if (visible) YallTheme.colors.textPrimary else YallTheme.colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.xs)) {
                        AdaptiveButton(
                            stringResource(if (visible) R.string.personal_hide else R.string.personal_show),
                            { viewModel.toggleHomeRow(row) },
                            isTv,
                            Modifier.testTag("personal_home_toggle_${row.name}"),
                            style = ActionStyle.Secondary,
                        )
                        AdaptiveButton(stringResource(R.string.personal_up), { viewModel.moveHomeRow(row, -1) }, isTv, style = ActionStyle.Secondary, enabled = index > 0, icon = YallIcons.ChevronUp)
                        AdaptiveButton(
                            stringResource(R.string.personal_down),
                            { viewModel.moveHomeRow(row, +1) },
                            isTv,
                            style = ActionStyle.Secondary,
                            enabled = index < order.lastIndex,
                            icon = YallIcons.ChevronDown,
                        )
                    }
                }
            }
            item { AdaptiveButton(stringResource(R.string.personal_home_reset), viewModel::resetHomeRows, isTv, style = ActionStyle.Secondary, icon = YallIcons.Refresh) }
        }

        item { SectionLabel(stringResource(R.string.personal_start_screen)) }
        item {
            Choices(StartScreen.entries.map { startLabel(it) }, StartScreen.entries.indexOf(prefs.startScreen), isTv) { index ->
                viewModel.update { it.copy(startScreen = StartScreen.entries[index]) }
            }
        }

        item { SectionLabel(stringResource(R.string.personal_player)) }
        item {
            Column(Modifier.widthIn(max = 880.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.xs)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    AdaptiveButton(
                        stringResource(R.string.personal_audio_language, languageName(prefs.audioLanguage)),
                        { picker = LanguagePicker.AUDIO },
                        isTv,
                        Modifier.testTag("personal_audio"),
                        style = ActionStyle.Secondary,
                        icon = YallIcons.Audio,
                    )
                    AdaptiveButton(
                        stringResource(R.string.personal_subtitle_language, languageName(prefs.subtitleLanguage)),
                        { picker = LanguagePicker.SUBTITLES },
                        isTv,
                        style = ActionStyle.Secondary,
                        icon = YallIcons.Subtitles,
                    )
                }
                AdaptiveToggleRow(
                    title = stringResource(R.string.personal_subtitles_on),
                    subtitle = stringResource(R.string.personal_subtitles_on_help),
                    checked = prefs.subtitlesEnabled,
                    onCheckedChange = { value -> viewModel.update { it.copy(subtitlesEnabled = value) } },
                    isTv = isTv,
                )
                Text(stringResource(R.string.personal_aspect), style = YallTheme.typography.label, color = YallTheme.colors.textSecondary)
                Choices(AspectPreference.entries.map { aspectLabel(it) }, AspectPreference.entries.indexOf(prefs.aspect), isTv) { index ->
                    viewModel.update { it.copy(aspect = AspectPreference.entries[index]) }
                }
            }
        }

        item { SectionLabel(stringResource(R.string.personal_categories)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(YallSpacing.xs)) {
                Text(stringResource(R.string.personal_categories_help), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
                Choices(CatalogueKind.entries.map { kindLabel(it) }, CatalogueKind.entries.indexOf(state.kind), isTv) { viewModel.selectKind(CatalogueKind.entries[it]) }
            }
        }
        if (state.categories.isEmpty()) {
            item { Text(stringResource(R.string.personal_no_categories), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary) }
        }
        itemsIndexed(state.categories, key = { _, it -> it.id }) { index, category ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1000.dp)
                    .padding(vertical = YallSpacing.xxs)
                    .testTag("managed_category_${category.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        category.name,
                        style = YallTheme.typography.body,
                        color = if (category.hidden) YallTheme.colors.textTertiary else YallTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (category.loaded) category.sourceName else stringResource(R.string.personal_not_loaded, category.sourceName),
                        style = YallTheme.typography.caption,
                        color = YallTheme.colors.textTertiary,
                        maxLines = 2,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.xs)) {
                    AdaptiveButton(
                        stringResource(if (category.hidden) R.string.personal_show else R.string.personal_hide),
                        { viewModel.setHidden(category.id, !category.hidden) },
                        isTv,
                        style = ActionStyle.Secondary,
                    )
                    AdaptiveButton(stringResource(R.string.personal_up), { viewModel.move(category.id, -1) }, isTv, style = ActionStyle.Secondary, enabled = index > 0, icon = YallIcons.ChevronUp)
                    AdaptiveButton(
                        stringResource(R.string.personal_down),
                        { viewModel.move(category.id, +1) },
                        isTv,
                        style = ActionStyle.Secondary,
                        enabled = index < state.categories.lastIndex,
                        icon = YallIcons.ChevronDown,
                    )
                }
            }
        }
        if (state.categories.isNotEmpty()) {
            item { AdaptiveButton(stringResource(R.string.personal_reset), viewModel::reset, isTv, style = ActionStyle.Secondary, icon = YallIcons.Refresh) }
        }
    }

    picker?.let { which ->
        val current = if (which == LanguagePicker.AUDIO) prefs.audioLanguage else prefs.subtitleLanguage
        val codes = listOf<String?>(null) + ProfilePreferences.LANGUAGES
        ChoiceDialog(
            title = stringResource(if (which == LanguagePicker.AUDIO) R.string.personal_audio_title else R.string.personal_subtitle_title),
            options = codes.map { ChoiceOption(languageName(it), it == current) },
            onSelect = { index ->
                val code = codes[index]
                viewModel.update { if (which == LanguagePicker.AUDIO) it.copy(audioLanguage = code) else it.copy(subtitleLanguage = code) }
                picker = null
            },
            onDismiss = { picker = null },
            isTv = isTv,
        )
    }
}

@Composable
private fun Choices(labels: List<String>, selected: Int, isTv: Boolean, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
        labels.forEachIndexed { index, label ->
            AdaptiveButton(label, { onSelect(index) }, isTv, style = if (index == selected) ActionStyle.Primary else ActionStyle.Secondary)
        }
    }
}

@Composable
private fun languageName(code: String?): String {
    if (code == null) return stringResource(R.string.personal_language_default)
    val locale = Locale.getDefault()
    return Locale.forLanguageTag(code).getDisplayLanguage(locale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

@Composable
private fun startLabel(screen: StartScreen): String = stringResource(
    when (screen) {
        StartScreen.HOME -> R.string.personal_start_home
        StartScreen.LIVE -> R.string.personal_start_live
        StartScreen.GUIDE -> R.string.personal_start_guide
        StartScreen.MOVIES -> R.string.personal_start_movies
        StartScreen.SERIES -> R.string.personal_start_series
    },
)

@Composable
private fun homeRowLabel(row: HomeRow): String = stringResource(
    when (row) {
        HomeRow.FEATURED -> R.string.personal_row_featured
        HomeRow.CONTINUE -> R.string.personal_row_continue
        HomeRow.RECENT_CHANNELS -> R.string.personal_row_recent
        HomeRow.NEW_MOVIES -> R.string.personal_row_new_movies
        HomeRow.TOP_MOVIES -> R.string.personal_row_top_movies
        HomeRow.TOP_SERIES -> R.string.personal_row_top_series
        HomeRow.GENRES -> R.string.personal_row_genres
        HomeRow.BROWSE -> R.string.personal_row_browse
    },
)

@Composable
private fun aspectLabel(aspect: AspectPreference): String = stringResource(
    when (aspect) {
        AspectPreference.FIT -> R.string.personal_aspect_fit
        AspectPreference.FILL -> R.string.personal_aspect_fill
        AspectPreference.ZOOM -> R.string.personal_aspect_zoom
    },
)

@Composable
private fun kindLabel(kind: CatalogueKind): String = stringResource(
    when (kind) {
        CatalogueKind.LIVE -> R.string.parental_type_live
        CatalogueKind.MOVIES -> R.string.parental_type_movies
        CatalogueKind.SERIES -> R.string.parental_type_series
    },
)
