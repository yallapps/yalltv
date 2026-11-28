package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yallapps.yalltv.core.designsystem.component.tv.TvListRow
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/** One option of a single-choice dialog (audio track, subtitles, aspect ratio...). */
data class ChoiceOption(val label: String, val selected: Boolean, val supporting: String? = null)

/**
 * Single-choice list in a dialog. On TV each option is a focusable row and focus starts on the
 * current selection; on mobile options are radio rows.
 */
@Composable
fun ChoiceDialog(
    title: String,
    options: List<ChoiceOption>,
    onSelect: (index: Int) -> Unit,
    onDismiss: () -> Unit,
    isTv: Boolean,
) {
    val selectedFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = if (isTv) 560.dp else 420.dp)
                .background(YallTheme.colors.surfaceElevated, YallShapes.large)
                .padding(vertical = YallSpacing.lg),
        ) {
            Text(
                text = title,
                style = YallTheme.typography.title,
                color = YallTheme.colors.textPrimary,
                modifier = Modifier.padding(horizontal = YallSpacing.lg),
            )
            Spacer(Modifier.width(YallSpacing.sm))
            LazyColumn(
                modifier = Modifier
                    .heightIn(max = if (isTv) 420.dp else 480.dp)
                    .padding(top = YallSpacing.sm)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(if (isTv) YallSpacing.xs else 0.dp),
            ) {
                itemsIndexed(options) { index, option ->
                    if (isTv) {
                        TvListRow(
                            title = option.label,
                            subtitle = option.supporting,
                            onClick = { onSelect(index) },
                            trailing = { RadioButton(selected = option.selected, onClick = null, colors = radioColors()) },
                            modifier = Modifier
                                .padding(horizontal = YallSpacing.md)
                                .then(if (option.selected) Modifier.focusRequester(selectedFocus) else Modifier),
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable(role = Role.RadioButton) { onSelect(index) }
                                .padding(horizontal = YallSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = option.selected, onClick = null, colors = radioColors())
                            Spacer(Modifier.width(YallSpacing.sm))
                            Column {
                                Text(option.label, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary)
                                option.supporting?.let {
                                    Text(it, style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (isTv && options.any { it.selected }) {
        LaunchedEffect(Unit) { runCatching { selectedFocus.requestFocus() } }
    }
}

@Composable
private fun radioColors() = RadioButtonDefaults.colors(
    selectedColor = YallTheme.colors.accent,
    unselectedColor = YallTheme.colors.textSecondary,
)
