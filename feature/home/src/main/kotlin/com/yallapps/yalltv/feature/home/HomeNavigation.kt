package com.yallapps.yalltv.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.feature.home.mobile.HomeMobileScreen
import com.yallapps.yalltv.feature.home.tv.HomeTvScreen
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

/** [onPlayRecent] receives a channel id to play within the "recently watched" list. */
fun NavGraphBuilder.homeScreen(
    formFactor: FormFactor,
    onShortcut: (HomeShortcut) -> Unit,
    onPlayRecent: (channelId: Long) -> Unit,
    onResume: (ContinueWatchingItem) -> Unit,
    onOpenMovie: (movieId: Long) -> Unit = {},
    onOpenSeries: (seriesId: Long) -> Unit = {},
) {
    composable<HomeRoute> {
        HomeEntry(
            formFactor = formFactor,
            onShortcut = onShortcut,
            onPlayRecent = onPlayRecent,
            onResume = onResume,
            onOpenTitle = { title -> if (title.isSeries) onOpenSeries(title.id) else onOpenMovie(title.id) },
        )
    }
}

@Composable
internal fun HomeEntry(
    formFactor: FormFactor,
    onShortcut: (HomeShortcut) -> Unit,
    onPlayRecent: (Long) -> Unit,
    onResume: (ContinueWatchingItem) -> Unit,
    onOpenTitle: (HomeTitle) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if ((state as? HomeUiState.Ready)?.simpleMode == true) {
        SimpleHomeScreen(isTv = formFactor == FormFactor.TV, onShortcut = onShortcut)
        return
    }
    when (formFactor) {
        FormFactor.TV -> HomeTvScreen(state = state, onShortcut = onShortcut, onPlayRecent = onPlayRecent, onResume = onResume, onOpenTitle = onOpenTitle)
        FormFactor.MOBILE -> HomeMobileScreen(state = state, onShortcut = onShortcut, onPlayRecent = onPlayRecent, onResume = onResume, onOpenTitle = onOpenTitle)
    }
}
