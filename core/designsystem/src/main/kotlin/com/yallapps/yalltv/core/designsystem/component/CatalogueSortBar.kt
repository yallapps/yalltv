package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.yallapps.yalltv.core.designsystem.R
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing

private enum class SortBarPicker { SORT, DECADE, RATING }

/**
 * Sort, decade and minimum rating of a Movies / Series grid, each a button opening a choice dialog.
 * [sort] indexes the sort labels, in this order: provider order, name, year, rating. [decades] holds first years
 * of decades, 0 standing for "older"; a null [decade] or [minRating] means no filter.
 */
@Composable
fun CatalogueSortBar(
    sort: Int,
    decade: Int?,
    minRating: Int?,
    decades: List<Int>,
    ratings: List<Int>,
    onSort: (Int) -> Unit,
    onDecade: (Int?) -> Unit,
    onMinRating: (Int?) -> Unit,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    var picker by rememberSaveable { mutableStateOf<SortBarPicker?>(null) }
    val sortLabels = listOf(
        stringResource(R.string.yall_sort_provider),
        stringResource(R.string.yall_sort_name),
        stringResource(R.string.yall_sort_year),
        stringResource(R.string.yall_sort_rating),
    )
    val decadeLabels = listOf(stringResource(R.string.yall_filter_any_decade)) + decades.map { decadeLabel(it) }
    val ratingLabels = listOf(stringResource(R.string.yall_filter_any_rating)) + ratings.map { stringResource(R.string.yall_filter_rating_min, it) }

    FlowRow(
        modifier.testTag("catalogue_sort_bar"),
        horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.xs),
    ) {
        AdaptiveButton(
            stringResource(R.string.yall_sort_label, sortLabels[sort.coerceIn(0, sortLabels.lastIndex)]),
            { picker = SortBarPicker.SORT },
            isTv,
            Modifier.testTag("catalogue_sort"),
            style = if (sort != 0) ActionStyle.Primary else ActionStyle.Secondary,
        )
        AdaptiveButton(
            decadeLabels[decade?.let { decades.indexOf(it) + 1 } ?: 0],
            { picker = SortBarPicker.DECADE },
            isTv,
            Modifier.testTag("catalogue_decade"),
            style = if (decade != null) ActionStyle.Primary else ActionStyle.Secondary,
        )
        AdaptiveButton(
            ratingLabels[minRating?.let { ratings.indexOf(it) + 1 } ?: 0],
            { picker = SortBarPicker.RATING },
            isTv,
            Modifier.testTag("catalogue_rating"),
            style = if (minRating != null) ActionStyle.Primary else ActionStyle.Secondary,
        )
    }

    when (picker) {
        SortBarPicker.SORT -> ChoiceDialog(
            title = stringResource(R.string.yall_sort_title),
            options = sortLabels.mapIndexed { index, label -> ChoiceOption(label, index == sort) },
            onSelect = { onSort(it); picker = null },
            onDismiss = { picker = null },
            isTv = isTv,
        )
        SortBarPicker.DECADE -> ChoiceDialog(
            title = stringResource(R.string.yall_filter_decade_title),
            options = decadeLabels.mapIndexed { index, label -> ChoiceOption(label, index == (decade?.let { decades.indexOf(it) + 1 } ?: 0)) },
            onSelect = { onDecade(if (it == 0) null else decades[it - 1]); picker = null },
            onDismiss = { picker = null },
            isTv = isTv,
        )
        SortBarPicker.RATING -> ChoiceDialog(
            title = stringResource(R.string.yall_filter_rating_title),
            options = ratingLabels.mapIndexed { index, label -> ChoiceOption(label, index == (minRating?.let { ratings.indexOf(it) + 1 } ?: 0)) },
            onSelect = { onMinRating(if (it == 0) null else ratings[it - 1]); picker = null },
            onDismiss = { picker = null },
            isTv = isTv,
        )
        null -> Unit
    }
}

@Composable
private fun decadeLabel(start: Int): String =
    if (start == 0) stringResource(R.string.yall_filter_older) else stringResource(R.string.yall_filter_decade, start)
