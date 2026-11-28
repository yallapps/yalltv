package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.component.tv.TvIcon
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.LexendFamily
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import java.util.Locale

/** One entry of a catalogue filter list ("All", then the provider's categories). */
data class CatalogueFilter(val id: Long?, val label: String, val count: Int?, val locked: Boolean = false)

/** What a poster tile shows; [progress] draws a resume bar when the item was started. */
data class PosterItem(val id: Long, val title: String, val posterUrl: String?, val subtitle: String? = null, val progress: Float? = null)

/** 2:3 poster from the user's source with a title fallback while loading or when missing. */
@Composable
fun Poster(title: String, posterUrl: String?, modifier: Modifier = Modifier) {
    var loaded by remember(posterUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .clip(YallShapes.medium)
            .background(YallTheme.colors.surfaceHighlight),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) PosterPlaceholder(title)
        if (posterUrl != null) {
            AsyncImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                onError = { loaded = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Deterministic dark tints for artwork-less titles: the same title always gets the same colour. */
private val PlaceholderTints = listOf(
    Color(0xFF1C2A4D), Color(0xFF2A1F52), Color(0xFF12324A), Color(0xFF0F3A3A), Color(0xFF3A2A4D), Color(0xFF223047),
)

/** Artwork stand-in: tinted gradient, a large initial and a soft accent edge. The caption shows the title. */
@Composable
private fun PosterPlaceholder(title: String) {
    val tint = PlaceholderTints[(title.hashCode() and Int.MAX_VALUE) % PlaceholderTints.size]
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(tint, YallTheme.colors.surface))),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.7f to Color.Transparent, 1f to YallTheme.colors.accent.copy(alpha = 0.22f))),
        )
        Text(
            text = title.trim().take(1).uppercase(),
            color = YallTheme.colors.textPrimary.copy(alpha = 0.45f),
            fontFamily = LexendFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 44.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** Thin watch-progress bar (resume points, programme progress). */
@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(YallShapes.pill)
            .background(YallTheme.colors.surfaceHighlight),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(YallTheme.colors.accent),
        )
    }
}

@Composable
private fun PosterTile(item: PosterItem, isTv: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val content: @Composable () -> Unit = {
        Column {
            Box {
                Poster(item.title, item.posterUrl, Modifier.fillMaxWidth())
                item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(YallSpacing.xs)) }
            }
            Text(
                item.title,
                style = YallTheme.typography.label,
                color = YallTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = YallSpacing.xs, end = YallSpacing.xs, top = YallSpacing.xs),
            )
            Text(
                item.subtitle.orEmpty(),
                style = YallTheme.typography.caption,
                color = YallTheme.colors.textTertiary,
                maxLines = 1,
                modifier = Modifier.padding(start = YallSpacing.xs, end = YallSpacing.xs, bottom = YallSpacing.xs),
            )
        }
    }
    if (isTv) {
        TvFocusCard(onClick = onOpen, shape = YallShapes.medium, modifier = modifier) { content() }
    } else {
        Box(modifier.clip(YallShapes.medium).clickable(onClick = onOpen)) { content() }
    }
}

/**
 * Poster grid backed by any paged source: [item] may return null for a placeholder.
 * Used by Movies and Series on TV and mobile.
 */
@Composable
fun PosterGrid(
    count: Int,
    key: (Int) -> Any,
    item: (Int) -> PosterItem?,
    onOpen: (PosterItem) -> Unit,
    isTv: Boolean,
    modifier: Modifier = Modifier,
    testTag: String = "poster_grid",
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (isTv) 112.dp else 104.dp),
        modifier = modifier.fillMaxSize().testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(if (isTv) YallSpacing.md else YallSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(if (isTv) YallSpacing.md else YallSpacing.sm),
        contentPadding = PaddingValues(if (isTv) YallSpacing.xs else 0.dp),
    ) {
        items(count = count, key = key) { index ->
            val poster = item(index) ?: return@items
            PosterTile(poster, isTv, onOpen = { onOpen(poster) }, modifier = Modifier.testTag("poster_${poster.id}"))
        }
    }
}

/** TV: vertical list of filters (left pane). Mobile: horizontal chips. */
@Composable
fun CatalogueFilters(
    filters: List<CatalogueFilter>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    if (isTv) {
        LazyColumn(
            modifier = modifier.width(220.dp).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(YallSpacing.xs),
            contentPadding = PaddingValues(vertical = YallSpacing.xs),
        ) {
            items(filters, key = { it.id ?: -1L }) { filter ->
                TvFocusCard(onClick = { onSelect(filter.id) }, shape = YallShapes.medium, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = YallSpacing.md, vertical = YallSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            filter.label,
                            style = YallTheme.typography.label,
                            color = if (filter.id == selected) YallTheme.colors.accent else YallTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (filter.locked) TvIcon(YallIcons.Lock, Modifier.size(18.dp), tint = YallTheme.colors.textTertiary)
                        filter.count?.let { Text(it.toString(), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary) }
                    }
                }
            }
        }
    } else {
        LazyRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(YallSpacing.xs),
        ) {
            items(filters, key = { it.id ?: -1L }) { filter ->
                FilterChip(
                    selected = filter.id == selected,
                    onClick = { onSelect(filter.id) },
                    label = { Text(filter.label, maxLines = 1) },
                    leadingIcon = if (filter.locked) {
                        { Icon(painterResource(YallIcons.Lock), contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else {
                        null
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = YallTheme.colors.accentMuted,
                        selectedLabelColor = YallTheme.colors.accent,
                        labelColor = YallTheme.colors.textSecondary,
                    ),
                )
            }
        }
    }
}

/** "1 h 32 min" style duration; null when unknown. */
fun formatDuration(seconds: Long?): String? {
    if (seconds == null || seconds <= 0) return null
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return when {
        hours > 0 && minutes > 0 -> "$hours h $minutes min"
        hours > 0 -> "$hours h"
        else -> "${minutes.coerceAtLeast(1)} min"
    }
}

/** "1:02:03" / "2:03" playback clock. */
fun formatClock(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
}
