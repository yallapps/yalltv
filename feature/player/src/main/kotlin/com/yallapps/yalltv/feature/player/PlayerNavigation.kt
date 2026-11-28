package com.yallapps.yalltv.feature.player

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.ChannelFilterCodec
import kotlinx.serialization.Serializable

/** Full-screen player for [channelId]; channel up/down follows the list encoded in [filter]. */
@Serializable
data class PlayerRoute(val channelId: Long, val filter: String) {
    constructor(channelId: Long, filter: ChannelFilter) : this(channelId, ChannelFilterCodec.encode(filter))
}

fun NavGraphBuilder.playerScreen(formFactor: FormFactor, onExit: () -> Unit) {
    composable<PlayerRoute> {
        val viewModel: PlayerViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        PlayerScreen(viewModel = viewModel, state = state, isTv = formFactor == FormFactor.TV, onExit = onExit)
    }
}
