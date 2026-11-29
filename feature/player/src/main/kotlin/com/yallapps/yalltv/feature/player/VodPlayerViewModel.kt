package com.yallapps.yalltv.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation.toRoute
import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.core.player.AspectMode
import com.yallapps.yalltv.core.player.PlaybackErrorClassifier
import com.yallapps.yalltv.core.player.PlaybackErrorKind
import com.yallapps.yalltv.core.player.RetryPolicy
import com.yallapps.yalltv.core.player.TrackOption
import com.yallapps.yalltv.core.player.TrackSupport
import com.yallapps.yalltv.core.player.YallPlayerFactory
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.Episode
import com.yallapps.yalltv.domain.model.PlayableInfo
import com.yallapps.yalltv.domain.model.PlaybackResolutionError
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.domain.model.PinCheck
import com.yallapps.yalltv.domain.model.ProfilePreferences
import com.yallapps.yalltv.domain.repository.ParentalRepository
import com.yallapps.yalltv.domain.repository.PersonalizationRepository
import com.yallapps.yalltv.domain.repository.PlaybackResolver
import com.yallapps.yalltv.domain.repository.VodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject
import com.yallapps.yalltv.core.player.offline.OfflineMedia

/**
 * Full-screen player for a movie, an episode or a replay. [type] is a [ContentType] name, or [REPLAY]:
 * then [contentId] is the channel and [replayStart]/[replayStop] bound the programme to replay.
 */
@Serializable
data class VodPlayerRoute(
    val type: String,
    val contentId: Long,
    val fromStart: Boolean = false,
    val replayStart: Long = 0,
    val replayStop: Long = 0,
    val replayTitle: String? = null,
    val replaySubtitle: String? = null,
) {
    constructor(type: ContentType, contentId: Long, fromStart: Boolean = false) : this(type.name, contentId, fromStart)

    companion object {
        const val REPLAY = "REPLAY"

        /** Replay of a past (or on-air) programme of [channelId]. */
        fun replay(channelId: Long, startMillis: Long, stopMillis: Long, title: String, subtitle: String?) =
            VodPlayerRoute(REPLAY, channelId, fromStart = true, replayStart = startMillis, replayStop = stopMillis, replayTitle = title, replaySubtitle = subtitle)
    }
}

data class VodPlayerUiState(
    val contentId: Long = 0,
    val info: PlayableInfo? = null,
    val status: PlaybackStatus = PlaybackStatus.Loading,
    val positionMillis: Long = 0,
    val durationMillis: Long = 0,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesOff: Boolean = true,
    val aspect: AspectMode = AspectMode.FIT,
    val nextEpisode: Episode? = null,
    val ended: Boolean = false,
    /** Seconds before the next episode starts by itself; null when no countdown runs. */
    val autoNextIn: Int? = null,
)

/**
 * Plays movies and episodes with resume points: starts at the saved position (unless asked to
 * start over), saves progress periodically, on pause, in background and when leaving, and offers
 * the next episode at the end. The player is released in [onCleared].
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@HiltViewModel
class VodPlayerViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val vodRepository: VodRepository,
    private val playbackResolver: PlaybackResolver,
    private val playerFactory: YallPlayerFactory,
    private val parentalRepository: ParentalRepository,
    private val personalization: PersonalizationRepository,
    @ApplicationScope private val applicationScope: CoroutineScope,
    private val offline: OfflineMedia,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<VodPlayerRoute>()
    private val type = ContentType.entries.firstOrNull { it.name == route.type && it != ContentType.LIVE } ?: ContentType.MOVIE

    /** Replay of a past programme: no resume point, no next episode, always from its start. */
    private val replay = route.type == VodPlayerRoute.REPLAY

    val player: ExoPlayer = playerFactory.create()

    private val pinPromptState = MutableStateFlow<PinPrompt?>(null)

    /** Non-null while the parental PIN is requested to play restricted content. */
    val pinPrompt: StateFlow<PinPrompt?> = pinPromptState

    fun submitPin(pin: String) {
        viewModelScope.launch {
            when (val check = parentalRepository.verify(pin)) {
                PinCheck.Accepted -> {
                    pinPromptState.value = null
                    retry()
                }
                is PinCheck.Rejected -> pinPromptState.value = PinPrompt(attemptsLeft = check.attemptsLeft)
                is PinCheck.LockedOut -> pinPromptState.value = PinPrompt(lockedOut = true)
            }
        }
    }

    fun dismissPin() {
        pinPromptState.value = null
    }

    private val state = MutableStateFlow(VodPlayerUiState(contentId = savedStateHandle.get<Long>(KEY_CURRENT) ?: route.contentId))
    val uiState: StateFlow<VodPlayerUiState> = state.asStateFlow()

    private var loadJob: Job? = null
    private var retryJob: Job? = null
    private var countdownJob: Job? = null
    private var attempts = 0
    private var lastSavedAt = 0L

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) onEnded()
            updateStatus()
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) saveProgress()
            updateStatus()
        }
        override fun onTracksChanged(tracks: Tracks) = updateTracks(tracks)
        override fun onPlayerError(error: PlaybackException) = handleError(error)
    }

    init {
        player.addListener(listener)
        TrackSupport.disable(player, C.TRACK_TYPE_TEXT)
        // Profile defaults: preferred audio / subtitle languages and picture format.
        viewModelScope.launch { applyPreferences(personalization.observePreferences().first()) }
        // After a process restart the saved resume point is used, never "start over" again.
        val fromStart = route.fromStart && savedStateHandle.get<Boolean>(KEY_STARTED) != true
        load(state.value.contentId, fromStart)
        viewModelScope.launch {
            while (isActive) {
                delay(TICK_MILLIS)
                tick()
            }
        }
    }

    fun togglePlayPause() {
        if (state.value.ended) return restart()
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekBy(deltaMillis: Long) {
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: return
        seekTo((player.currentPosition + deltaMillis).coerceIn(0, duration))
    }

    fun seekTo(positionMillis: Long) {
        player.seekTo(positionMillis.coerceAtLeast(0))
        state.update { it.copy(positionMillis = positionMillis, ended = false) }
    }

    fun restart() {
        cancelAutoNext()
        state.update { it.copy(ended = false) }
        player.seekTo(0)
        player.play()
    }

    fun retry() = load(state.value.contentId, fromStart = false)

    fun playNext() {
        val next = state.value.nextEpisode ?: return
        saveProgress()
        load(next.id, fromStart = false)
    }

    fun cancelAutoNext() {
        countdownJob?.cancel()
        state.update { it.copy(autoNextIn = null) }
    }

    fun selectAudio(option: TrackOption) = TrackSupport.select(player, player.currentTracks, option, C.TRACK_TYPE_AUDIO)

    fun selectSubtitles(option: TrackOption?) {
        if (option == null) TrackSupport.disable(player, C.TRACK_TYPE_TEXT) else TrackSupport.select(player, player.currentTracks, option, C.TRACK_TYPE_TEXT)
        updateTracks(player.currentTracks)
    }

    fun cycleAspect() = state.update { it.copy(aspect = it.aspect.next()) }

    /** Movies are paused (not stopped) in background so they resume exactly where they were. */
    fun onBackground() {
        retryJob?.cancel()
        cancelAutoNext()
        saveProgress()
        player.pause()
    }

    fun onForeground() = Unit

    private fun load(contentId: Long, fromStart: Boolean) {
        retryJob?.cancel()
        loadJob?.cancel()
        cancelAutoNext()
        attempts = 0
        savedStateHandle[KEY_CURRENT] = contentId
        state.update { it.copy(contentId = contentId, status = PlaybackStatus.Loading, ended = false, positionMillis = 0, durationMillis = 0) }
        loadJob = viewModelScope.launch {
            val info = if (replay) {
                PlayableInfo(title = route.replayTitle.orEmpty(), subtitle = route.replaySubtitle, posterUrl = null)
            } else {
                vodRepository.playableInfo(type, contentId)
            }
            val next = if (!replay && type == ContentType.EPISODE) vodRepository.nextEpisode(contentId) else null
            state.update { it.copy(info = info, nextEpisode = next) }
            try {
                val source = when {
                    replay -> playbackResolver.resolveCatchup(contentId, route.replayStart, route.replayStop)
                    type == ContentType.EPISODE -> playbackResolver.resolveEpisode(contentId)
                    else -> playbackResolver.resolveMovie(contentId)
                }
                val start = if (fromStart || replay) 0L else vodRepository.progress(type, contentId)?.takeIf { it.resumable }?.positionMillis ?: 0L
                savedStateHandle[KEY_STARTED] = true
                // A downloaded copy plays from the device (no network); parental rules were checked by the resolver.
                val downloaded = if (replay) null else offline.completed(type, contentId)
                player.setMediaSource(downloaded?.let(offline::mediaSource) ?: playerFactory.mediaSource(source), start)
                player.prepare()
                player.playWhenReady = true
            } catch (e: PlaybackResolutionException) {
                state.update {
                    it.copy(
                        status = PlaybackStatus.Failed(
                            when (e.error) {
                                PlaybackResolutionError.MISSING_CREDENTIALS -> PlayerError.MISSING_CREDENTIALS
                                PlaybackResolutionError.CHANNEL_NOT_FOUND, PlaybackResolutionError.CONTENT_NOT_FOUND, PlaybackResolutionError.CATCHUP_UNAVAILABLE -> PlayerError.NOT_FOUND
                                PlaybackResolutionError.PARENTAL_PIN_REQUIRED -> PlayerError.PARENTAL_PIN_REQUIRED.also { pinPromptState.value = PinPrompt() }
                                PlaybackResolutionError.PARENTAL_BLOCKED -> PlayerError.PARENTAL_BLOCKED
                            },
                            canRetry = false,
                        ),
                    )
                }
            }
        }
    }

    private fun tick() {
        if (player.playbackState == Player.STATE_IDLE) return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        state.update { it.copy(positionMillis = player.currentPosition.coerceAtLeast(0), durationMillis = duration) }
        if (player.isPlaying && System.currentTimeMillis() - lastSavedAt >= SAVE_EVERY_MILLIS) saveProgress()
    }

    private fun saveProgress() {
        if (replay) return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        val position = if (player.playbackState == Player.STATE_ENDED) duration else player.currentPosition
        persist(state.value.contentId, position, duration)
    }

    private fun persist(contentId: Long, position: Long, duration: Long) {
        lastSavedAt = System.currentTimeMillis()
        // Application scope: the write must finish even when the screen is closing.
        applicationScope.launch { vodRepository.saveProgress(type, contentId, position, duration) }
    }

    private fun onEnded() {
        saveProgress()
        state.update { it.copy(ended = true) }
        if (state.value.nextEpisode == null) return
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (remaining in AUTO_NEXT_SECONDS downTo 1) {
                state.update { it.copy(autoNextIn = remaining) }
                delay(1_000)
            }
            state.update { it.copy(autoNextIn = null) }
            playNext()
        }
    }

    private fun updateTracks(tracks: Tracks) = state.update {
        it.copy(
            audioTracks = TrackSupport.options(tracks, C.TRACK_TYPE_AUDIO),
            subtitleTracks = TrackSupport.options(tracks, C.TRACK_TYPE_TEXT),
            subtitlesOff = TrackSupport.isDisabled(player, C.TRACK_TYPE_TEXT) || TrackSupport.options(tracks, C.TRACK_TYPE_TEXT).none { o -> o.selected },
        )
    }

    private fun updateStatus() {
        val current = state.value.status
        if ((current is PlaybackStatus.Failed || current is PlaybackStatus.Retrying) && player.playbackState != Player.STATE_READY) return
        val status = when {
            player.playbackState == Player.STATE_READY && player.isPlaying -> {
                attempts = 0
                PlaybackStatus.Playing
            }
            player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_ENDED -> PlaybackStatus.Paused
            player.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.Loading
            else -> current
        }
        state.update { it.copy(status = status) }
    }

    private fun handleError(error: PlaybackException) {
        val kind = PlaybackErrorClassifier.classify(error)
        if (kind.retryable && attempts < RetryPolicy.MAX_AUTOMATIC_RETRIES) {
            attempts++
            state.update { it.copy(status = PlaybackStatus.Retrying(attempts)) }
            retryJob = viewModelScope.launch {
                delay(RetryPolicy.delayMillis(attempts))
                player.prepare() // keeps the current position
                player.playWhenReady = true
            }
            return
        }
        state.update { it.copy(status = PlaybackStatus.Failed(kind.toVodPlayerError(), canRetry = kind != PlaybackErrorKind.UNSUPPORTED_FORMAT)) }
    }

    private fun applyPreferences(prefs: ProfilePreferences) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(prefs.audioLanguage)
            .setPreferredTextLanguage(prefs.subtitleLanguage)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !prefs.subtitlesEnabled)
            .build()
        updateTracks(player.currentTracks)
        state.update { it.copy(aspect = AspectMode.valueOf(prefs.aspect.name)) }
    }

    override fun onCleared() {
        saveProgress()
        player.removeListener(listener)
        player.release()
    }

    companion object {
        const val SEEK_STEP_MILLIS = 10_000L
        private const val TICK_MILLIS = 500L
        private const val SAVE_EVERY_MILLIS = 10_000L
        private const val AUTO_NEXT_SECONDS = 10
        private const val KEY_CURRENT = "current_content"
        private const val KEY_STARTED = "started"
    }
}

private fun PlaybackErrorKind.toVodPlayerError(): PlayerError = when (this) {
    PlaybackErrorKind.NETWORK -> PlayerError.NETWORK
    PlaybackErrorKind.ACCESS_DENIED -> PlayerError.ACCESS_DENIED
    PlaybackErrorKind.NOT_FOUND -> PlayerError.NOT_FOUND
    PlaybackErrorKind.SERVER -> PlayerError.SERVER
    PlaybackErrorKind.UNSUPPORTED_FORMAT -> PlayerError.UNSUPPORTED_FORMAT
    PlaybackErrorKind.BEHIND_LIVE_WINDOW, PlaybackErrorKind.UNKNOWN -> PlayerError.UNKNOWN
}
