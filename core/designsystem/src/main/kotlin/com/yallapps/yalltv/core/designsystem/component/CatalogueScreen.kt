package com.yallapps.yalltv.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing

/** User-facing texts of a catalogue screen (Movies, Series). */
data class CatalogueTexts(
    val title: String,
    val hint: String?,
    val noSourceTitle: String,
    val noSourceMessage: String,
    val emptyTitle: String,
    val emptyMessage: String,
    val importing: String,
    val addSource: String,
)

/** Where the catalogue currently is; [itemCount] comes from the paged list. */
data class CatalogueStatus(
    val loading: Boolean,
    val hasSources: Boolean,
    val importing: Boolean,
    val pageLoading: Boolean,
    val itemCount: Int,
)

/**
 * Shared Movies/Series browsing layout. TV: filters on the left, poster grid on the right
 * (Left/Right moves between panes). Mobile: filter chips above the grid.
 */
@Composable
fun CatalogueScreen(
    texts: CatalogueTexts,
    status: CatalogueStatus,
    isTv: Boolean,
    @DrawableRes icon: Int,
    filters: List<CatalogueFilter>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    key: (Int) -> Any,
    item: (Int) -> PosterItem?,
    onOpen: (PosterItem) -> Unit,
    onAddSource: () -> Unit,
    /** Shown above the grid (sort and filters). */
    toolbar: (@Composable () -> Unit)? = null,
) {
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    Column(Modifier.fillMaxSize().then(padding)) {
        ScreenHeader(title = texts.title, subtitle = if (isTv) texts.hint else null)
        Spacer(Modifier.height(if (isTv) YallSpacing.lg else YallSpacing.sm))
        when {
            status.loading -> Centered { LoadingIndicator() }
            !status.hasSources -> {
                val focus = remember { FocusRequester() }
                Centered {
                    EmptyState(
                        title = texts.noSourceTitle,
                        message = texts.noSourceMessage,
                        icon = icon,
                        action = { AdaptiveButton(texts.addSource, onAddSource, isTv, Modifier.focusRequester(focus), icon = YallIcons.Add) },
                    )
                }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            }
            isTv -> Row(Modifier.fillMaxSize()) {
                CatalogueFilters(filters, selected, onSelect, isTv = true)
                Spacer(Modifier.width(YallSpacing.lg))
                Column(Modifier.weight(1f)) {
                    if (toolbar != null) {
                        toolbar()
                        Spacer(Modifier.height(YallSpacing.sm))
                    }
                    Content(texts, status, isTv, icon, key, item, onOpen)
                }
            }
            else -> {
                CatalogueFilters(filters, selected, onSelect, isTv = false)
                Spacer(Modifier.height(YallSpacing.sm))
                if (toolbar != null) {
                    toolbar()
                    Spacer(Modifier.height(YallSpacing.sm))
                }
                Content(texts, status, isTv, icon, key, item, onOpen)
            }
        }
    }
}

@Composable
private fun Content(
    texts: CatalogueTexts,
    status: CatalogueStatus,
    isTv: Boolean,
    @DrawableRes icon: Int,
    key: (Int) -> Any,
    item: (Int) -> PosterItem?,
    onOpen: (PosterItem) -> Unit,
) {
    when {
        status.pageLoading && status.itemCount == 0 -> Centered { LoadingIndicator() }
        status.itemCount == 0 -> Centered {
            if (status.importing) LoadingIndicator(label = texts.importing) else EmptyState(texts.emptyTitle, texts.emptyMessage, icon = icon)
        }
        else -> PosterGrid(count = status.itemCount, key = key, item = item, onOpen = onOpen, isTv = isTv)
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
