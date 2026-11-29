package com.yallapps.yalltv.feature.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.paging.compose.collectAsLazyPagingItems
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.feature.live.mobile.LiveMobileScreen
import com.yallapps.yalltv.feature.live.tv.LiveTvScreen
import kotlinx.serialization.Serializable

/** Live TV, optionally opened on a category (e.g. from search). */
@Serializable
data class LiveRoute(val categoryId: Long? = null)

fun NavGraphBuilder.liveScreen(
    formFactor: FormFactor,
    onPlay: (channelId: Long, filter: ChannelFilter) -> Unit,
    onAddSource: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    composable<LiveRoute> {
        val viewModel: LiveViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val channels = viewModel.channels.collectAsLazyPagingItems()
        val callbacks = LiveCallbacks(
            onSelect = viewModel::select,
            onPlay = {
                viewModel.handOff(it.id)
                onPlay(it.id, state.selected)
            },
            onToggleFavorite = viewModel::toggleFavorite,
            onAddSource = onAddSource,
            onOpenGuide = onOpenGuide,
            onAir = viewModel::onAir,
            onChannelFocused = viewModel::onChannelFocused,
        )
        when (formFactor) {
            FormFactor.TV -> {
                val preview by viewModel.preview.collectAsStateWithLifecycle()
                if (viewModel.previewEnabled) PreviewLifecycle(viewModel::setPreviewActive)
                LiveTvScreen(state, channels, callbacks, preview.takeIf { viewModel.previewEnabled })
            }
            FormFactor.MOBILE -> LiveMobileScreen(state, channels, callbacks)
        }
    }
}

internal class LiveCallbacks(
    val onSelect: (ChannelFilter) -> Unit,
    val onPlay: (com.yallapps.yalltv.domain.model.LiveChannel) -> Unit,
    val onToggleFavorite: (com.yallapps.yalltv.domain.model.LiveChannel) -> Unit,
    val onAddSource: () -> Unit,
    val onOpenGuide: () -> Unit,
    val onAir: (channelId: Long) -> kotlinx.coroutines.flow.Flow<OnAir>,
    val onChannelFocused: (channelId: Long) -> Unit = {},
)

/** Previews run only while the list is on screen and the app in the foreground. */
@Composable
private fun PreviewLifecycle(setActive: (Boolean) -> Unit) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> setActive(true)
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> setActive(false)
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            setActive(false)
        }
    }
}

/** Fixed entries shown before the provider's categories. */
internal data class FilterEntry(val filter: ChannelFilter, val label: String, val count: Int?, val locked: Boolean = false)

@Composable
internal fun filterEntries(categories: List<LiveCategory>): List<FilterEntry> = buildList {
    add(FilterEntry(ChannelFilter.Favorites, stringResource(R.string.feature_live_favorites), null))
    add(FilterEntry(ChannelFilter.Recent, stringResource(R.string.feature_live_recent), null))
    add(FilterEntry(ChannelFilter.All, stringResource(R.string.feature_live_all), categories.sumOf { it.channelCount }.takeIf { it > 0 }))
    categories.forEach { add(FilterEntry(ChannelFilter.Category(it.id), it.name, it.channelCount, it.locked)) }
}

@Composable
internal fun emptyListMessage(filter: ChannelFilter): Pair<String, String> = when (filter) {
    ChannelFilter.Favorites -> stringResource(R.string.feature_live_favorites_empty_title) to stringResource(R.string.feature_live_favorites_empty_message)
    ChannelFilter.Recent -> stringResource(R.string.feature_live_recent_empty_title) to stringResource(R.string.feature_live_recent_empty_message)
    else -> stringResource(R.string.feature_live_category_empty_title) to stringResource(R.string.feature_live_category_empty_message)
}
