package com.yallapps.yalltv.feature.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.AdaptiveToggleRow
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ParentalPinDialog
import com.yallapps.yalltv.core.designsystem.component.PinDialog
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.PinError

/** PIN, adult-content filter and locked categories. Changes need the PIN once it is set. */
@Composable
internal fun ParentalScreen(state: ParentalUiState, isTv: Boolean, viewModel: ParentalViewModel) {
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        return
    }
    val padding = if (isTv) Modifier.padding(horizontal = 48.dp, vertical = 27.dp) else Modifier.padding(YallSpacing.md)
    LazyColumn(
        Modifier.fillMaxSize().then(padding).testTag("parental_screen"),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.sm),
        contentPadding = PaddingValues(bottom = YallSpacing.xl),
    ) {
        item { ScreenHeader(stringResource(R.string.parental_title), subtitle = stringResource(R.string.parental_subtitle)) }
        item {
            Column(Modifier.widthIn(max = 880.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                SectionLabel(stringResource(R.string.parental_pin_section))
                Text(
                    stringResource(
                        when {
                            !state.settings.pinSet -> R.string.parental_pin_none
                            state.unlocked -> R.string.parental_pin_unlocked
                            else -> R.string.parental_pin_locked
                        },
                    ),
                    style = YallTheme.typography.body,
                    color = YallTheme.colors.textSecondary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    if (state.settings.pinSet && !state.unlocked) {
                        AdaptiveButton(stringResource(R.string.parental_unlock), viewModel::startUnlock, isTv, Modifier.testTag("parental_unlock"), icon = YallIcons.Shield)
                    }
                    AdaptiveButton(
                        stringResource(if (state.settings.pinSet) R.string.parental_change_pin else R.string.parental_set_pin),
                        viewModel::startChangePin,
                        isTv,
                        Modifier.testTag("parental_set_pin"),
                        style = if (state.settings.pinSet) ActionStyle.Secondary else ActionStyle.Primary,
                    )
                    if (state.settings.pinSet && state.unlocked) {
                        AdaptiveButton(stringResource(R.string.parental_remove_pin), viewModel::removePin, isTv, style = ActionStyle.Destructive)
                        AdaptiveButton(stringResource(R.string.parental_lock_now), viewModel::lock, isTv, style = ActionStyle.Secondary)
                    }
                }
                state.error?.let { Text(errorText(it), style = YallTheme.typography.caption, color = YallTheme.colors.error) }
                if (!state.settings.pinSet) {
                    Text(stringResource(R.string.parental_no_pin_warning), style = YallTheme.typography.caption, color = YallTheme.colors.warning)
                }
            }
        }
        item {
            Column(Modifier.widthIn(max = 880.dp)) {
                SectionLabel(stringResource(R.string.parental_filters_section))
                AdaptiveToggleRow(
                    title = stringResource(R.string.parental_hide_adult),
                    subtitle = stringResource(R.string.parental_hide_adult_help),
                    checked = state.settings.hideAdult,
                    onCheckedChange = { if (state.editable) viewModel.setHideAdult(it) else viewModel.startUnlock() },
                    isTv = isTv,
                    modifier = Modifier.testTag("parental_hide_adult"),
                )
            }
        }
        item { SectionLabel(stringResource(R.string.parental_categories_section)) }
        if (state.categories.isEmpty()) {
            item { Text(stringResource(R.string.parental_no_categories), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary) }
        }
        items(state.categories, key = { it.id }) { category ->
            AdaptiveToggleRow(
                title = category.name,
                subtitle = listOfNotNull(
                    typeLabel(category.contentType),
                    category.sourceName,
                    if (category.looksAdult) stringResource(R.string.parental_adult_detected) else null,
                ).joinToString(" · "),
                checked = category.locked,
                onCheckedChange = { if (state.editable) viewModel.setCategoryLocked(category.id, it) else viewModel.startUnlock() },
                isTv = isTv,
                modifier = Modifier.widthIn(max = 880.dp).testTag("lock_category_${category.id}"),
            )
        }
    }

    when (val step = state.pinStep) {
        is PinStep.Unlock -> ParentalPinDialog(isTv, viewModel::onPinEntered, viewModel::cancelPin, step.attemptsLeft, step.lockedOut)
        PinStep.Choose -> PinDialog(
            title = stringResource(R.string.parental_choose_pin),
            message = stringResource(R.string.parental_choose_pin_help),
            isTv = isTv,
            onSubmit = viewModel::onPinEntered,
            onDismiss = viewModel::cancelPin,
        )
        is PinStep.Confirm -> PinDialog(
            title = stringResource(R.string.parental_confirm_pin),
            error = if (step.mismatch) stringResource(R.string.parental_pin_mismatch) else null,
            isTv = isTv,
            onSubmit = viewModel::onPinEntered,
            onDismiss = viewModel::cancelPin,
        )
        null -> Unit
    }
}

@Composable
private fun typeLabel(type: ContentType): String = stringResource(
    when (type) {
        ContentType.LIVE -> R.string.parental_type_live
        ContentType.MOVIE -> R.string.parental_type_movies
        ContentType.EPISODE -> R.string.parental_type_series
    },
)

@Composable
private fun errorText(error: PinError): String = stringResource(
    when (error) {
        PinError.INVALID_FORMAT -> R.string.parental_error_format
        PinError.WRONG_PIN, PinError.LOCKED_OUT -> R.string.parental_error_locked
        PinError.NOT_SET -> R.string.parental_error_not_set
    },
)
