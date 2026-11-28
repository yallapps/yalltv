package com.yallapps.yalltv.feature.live

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yallapps.yalltv.core.designsystem.component.mobile.YallTextField
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/** Lets the user pick which guide channel a playlist channel uses, or go back to automatic matching. */
@Composable
internal fun GuideMappingDialog(state: GuideMappingUiState, isTv: Boolean, actions: GuideMappingActions) {
    Dialog(onDismissRequest = actions.close) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .background(YallTheme.colors.surfaceElevated, YallShapes.large)
                .padding(YallSpacing.lg)
                .testTag("guide_mapping_dialog"),
        ) {
            Text(stringResource(R.string.feature_guide_map_title), style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
            Spacer(Modifier.height(YallSpacing.xs))
            Text(stringResource(R.string.feature_guide_map_help), style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
            Spacer(Modifier.height(YallSpacing.sm))
            YallTextField(
                value = state.query,
                onValueChange = actions.query,
                label = stringResource(R.string.feature_guide_map_search),
                modifier = Modifier.fillMaxWidth().testTag("guide_map_query"),
            )
            Spacer(Modifier.height(YallSpacing.sm))
            LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.xxs)) {
                item(key = "auto") {
                    Option(stringResource(R.string.feature_guide_map_automatic), null, selected = state.current == null, isTv) { actions.choose(null) }
                }
                if (state.candidates.isEmpty()) {
                    item(key = "none") {
                        Text(stringResource(R.string.feature_guide_map_none), style = YallTheme.typography.body, color = YallTheme.colors.textTertiary)
                    }
                }
                items(state.candidates, key = { it.id }) { candidate ->
                    Option(candidate.name, candidate.id, selected = candidate.id == state.current, isTv) { actions.choose(candidate.id) }
                }
            }
        }
    }
}

@Composable
private fun Option(title: String, id: String?, selected: Boolean, isTv: Boolean, onClick: () -> Unit) {
    val content: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = YallSpacing.md, vertical = YallSpacing.xs)) {
            Text(
                title,
                style = YallTheme.typography.label,
                color = if (selected) YallTheme.colors.accent else YallTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            id?.let { Text(it, style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary, maxLines = 1) }
        }
    }
    val modifier = Modifier.fillMaxWidth().testTag("guide_map_option_${id ?: "auto"}")
    if (isTv) {
        TvFocusCard(onClick = onClick, shape = YallShapes.medium, modifier = modifier) { content() }
    } else {
        Box(modifier.clickable(onClick = onClick)) { content() }
    }
}
