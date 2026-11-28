package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import java.util.Locale

/** Poster, title, metadata, plot and actions of a movie or series. */
@Composable
fun DetailsHeader(
    title: String,
    posterUrl: String?,
    meta: List<String>,
    plot: String?,
    isTv: Boolean,
    modifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit,
) {
    Row(modifier) {
        Poster(title, posterUrl, Modifier.width(if (isTv) 220.dp else 120.dp))
        Spacer(Modifier.width(if (isTv) YallSpacing.xl else YallSpacing.md))
        Column(Modifier.widthIn(max = 720.dp)) {
            Text(title, style = if (isTv) YallTheme.typography.display else YallTheme.typography.headline, color = YallTheme.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(YallSpacing.xs))
                Text(meta.joinToString("  ·  "), style = YallTheme.typography.label, color = YallTheme.colors.textSecondary)
            }
            if (!plot.isNullOrBlank()) {
                Spacer(Modifier.height(YallSpacing.sm))
                Text(plot, style = YallTheme.typography.body, color = YallTheme.colors.textSecondary, maxLines = if (isTv) 5 else 6, overflow = TextOverflow.Ellipsis)
            }
            extra?.let {
                Spacer(Modifier.height(YallSpacing.sm))
                it()
            }
            if (isTv) {
                Spacer(Modifier.height(YallSpacing.lg))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) { actions() }
            }
        }
    }
    if (!isTv) {
        Spacer(Modifier.height(YallSpacing.md))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) { actions() }
    }
}

/** "★ 7.5" from a 0-10 rating. */
fun formatRating(rating: Double?): String? = rating?.takeIf { it > 0 }?.let { "★ " + String.format(Locale.ROOT, "%.1f", it) }
