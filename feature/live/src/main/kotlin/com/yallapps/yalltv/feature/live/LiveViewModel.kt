package com.yallapps.yalltv.feature.live

import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.yallapps.yalltv.core.player.YallPlayerFactory
import com.yallapps.yalltv.core.player.preview.PlayerHandoff
import com.yallapps.yalltv.core.player.preview.PreviewSupport
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.domain.model.PlaybackSource
import com.yallapps.yalltv.domain.repository.PlaybackResolver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.ChannelFilterCodec
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.domain.model.NowNext
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.LiveRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.SourceSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiveUiState(
    val loading: Boolean = true,
    val hasSources: Boolean = false,
    val importing: Boolean = false,
    val categories: List<LiveCategory> = emptyList(),
    val selected: ChannelFilter = ChannelFilter.All,
)

/** Video preview of the focused channel (TV); [player] is null while nothing is previewed. */
data class LivePreview(
    val channelId: Long? = null,
    val player: ExoPlayer? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@HiltViewModel
class LiveViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val liveRepository: LiveRepository,
    sourceRepository: SourceRepository,
    syncManager: SourceSyncManager,
    private val epgRepository: EpgRepository,
    clock: Clock,
    private val playbackResolver: PlaybackResolver,
    private val playerFactory: YallPlayerFactory,
    private val handoff: PlayerHandoff,
    previewSupport: PreviewSupport,
) : ViewModel() {

    /** Previews are off on low-memory devices: a second stream and decoder would hurt playback. */
    val previewEnabled: Boolean = previewSupport.enabled
    private val previewTarget = MutableStateFlow<Long?>(null)
    private val previewState = MutableStateFlow(LivePreview())
    val preview: StateFlow<LivePreview> = previewState
    private var previewActive = false
    private var lastFocused: Long? = null
    private var previewSource: PlaybackSource? = null

    private val previewListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) previewState.value = previewState.value.copy(loading = false)
        }

        override fun onPlayerError(error: PlaybackException) {
            previewState.value = previewState.value.copy(loading = false, failed = true)
        }
    }

    init {
        if (previewEnabled) {
            viewModelScope.launch {
                previewTarget.collectLatest { id ->
                    if (id == null) return@collectLatest
                    delay(PREVIEW_DELAY_MILLIS) // only once the user settles on a channel
                    startPreview(id)
                }
            }
        }
    }

    /** A channel row got focus (TV). */
    fun onChannelFocused(channelId: Long) {
        lastFocused = channelId
        if (previewEnabled && previewActive) previewTarget.value = channelId
    }

    /** The list is on screen (true) or hidden / in background (false, which stops the preview). */
    fun setPreviewActive(active: Boolean) {
        previewActive = active
        if (active) {
            previewTarget.value = lastFocused
        } else {
            previewTarget.value = null
            releasePreview()
        }
    }

    /** Hands the preview player to the full-screen player when it already plays [channelId]. */
    fun handOff(channelId: Long) {
        val current = previewState.value
        val player = current.player ?: return
        val source = previewSource ?: return
        if (current.channelId != channelId || current.failed || player.playerError != null) return
        player.removeListener(previewListener)
        handoff.put(PlayerHandoff.Handed(channelId, player, source))
        previewSource = null
        previewTarget.value = null
        previewState.value = LivePreview()
    }

    private suspend fun startPreview(channelId: Long) {
        if (previewState.value.channelId == channelId && previewState.value.player != null) return
        val player = previewState.value.player ?: playerFactory.create().also { it.addListener(previewListener) }
        previewState.value = LivePreview(channelId, player, loading = true)
        val source = try {
            playbackResolver.resolve(channelId)
        } catch (_: PlaybackResolutionException) {
            // Parental lock, missing credentials…: no preview, the row still opens the player.
            player.stop()
            previewState.value = LivePreview(channelId, player, failed = true)
            return
        }
        if (previewState.value.player !== player) return // released or replaced while resolving
        previewSource = source
        player.setMediaSource(playerFactory.mediaSource(source))
        player.prepare()
        player.playWhenReady = true
    }

    private fun releasePreview() {
        previewState.value.player?.let {
            it.removeListener(previewListener)
            it.release()
        }
        previewSource = null
        previewState.value = LivePreview()
    }

    override fun onCleared() = releasePreview()

    private val ticker = minuteTicker(clock).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** Programme on air and the next one for a channel row; refreshed every 30 s. */
    internal fun onAir(channelId: Long): Flow<OnAir> = ticker.flatMapLatest { now ->
        epgRepository.observeSchedule(channelId, now, now + NOW_NEXT_WINDOW_MILLIS).map { OnAir(NowNext.from(it, now), now) }
    }.distinctUntilChanged()

    private val initialFilter: ChannelFilter = runCatching { savedStateHandle.toRoute<LiveRoute>() }.getOrNull()
        ?.categoryId?.let { ChannelFilter.Category(it) } ?: ChannelFilter.All

    private val selectedFilter: StateFlow<ChannelFilter> = savedStateHandle
        .getStateFlow(KEY_FILTER, ChannelFilterCodec.encode(initialFilter))
        .map { ChannelFilterCodec.decode(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialFilter)

    val uiState: StateFlow<LiveUiState> = combine(
        sourceRepository.observeSources(),
        syncManager.observe(),
        liveRepository.observeCategories(),
        selectedFilter,
    ) { sources, sync, categories, selected ->
        LiveUiState(
            loading = false,
            hasSources = sources.isNotEmpty(),
            importing = sync.values.any { it is ImportState.Running },
            categories = categories,
            selected = selected,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveUiState())

    val channels: Flow<PagingData<LiveChannel>> = selectedFilter
        .flatMapLatest { liveRepository.pagedChannels(it) }
        .cachedIn(viewModelScope)

    fun select(filter: ChannelFilter) {
        savedStateHandle[KEY_FILTER] = ChannelFilterCodec.encode(filter)
    }

    fun toggleFavorite(channel: LiveChannel) {
        viewModelScope.launch { liveRepository.setFavorite(channel.id, !channel.isFavorite) }
    }

    private companion object {
        const val KEY_FILTER = "filter"
        const val NOW_NEXT_WINDOW_MILLIS = 12L * 60 * 60 * 1000
        const val PREVIEW_DELAY_MILLIS = 800L
    }
}
