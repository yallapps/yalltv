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
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.player.AspectMode
import com.yallapps.yalltv.core.player.PlaybackErrorClassifier
import com.yallapps.yalltv.core.player.PlaybackErrorKind
import com.yallapps.yalltv.core.player.RetryPolicy
import com.yallapps.yalltv.core.player.TrackOption
import com.yallapps.yalltv.core.player.TrackSupport
import com.yallapps.yalltv.core.player.YallPlayerFactory
import com.yallapps.yalltv.core.player.preview.PlayerHandoff
import com.yallapps.yalltv.core.player.timeshift.TimeshiftRecorder
import com.yallapps.yalltv.core.player.timeshift.TimeshiftSession
import com.yallapps.yalltv.domain.model.ChannelFilterCodec
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.NowNext
import com.yallapps.yalltv.domain.model.PlaybackSource
import com.yallapps.yalltv.domain.model.PlaybackResolutionError
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.LiveRepository
import com.yallapps.yalltv.domain.model.PinCheck
import com.yallapps.yalltv.domain.model.ProfilePreferences
import com.yallapps.yalltv.domain.repository.ParentalRepository
import com.yallapps.yalltv.domain.repository.PersonalizationRepository
import com.yallapps.yalltv.domain.repository.PlaybackResolver
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PlayerError {
    NETWORK,
    ACCESS_DENIED,
    NOT_FOUND,
    SERVER,
    UNSUPPORTED_FORMAT,
    MISSING_CREDENTIALS,
    PARENTAL_PIN_REQUIRED,
    PARENTAL_BLOCKED,
    UNKNOWN,
}

/** Guide information for the playing channel: what is on now and next, at time [now]. */
data class OnAirInfo(val nowNext: NowNext = NowNext.Empty, val now: Long = 0)

/** Parental PIN request; [attemptsLeft]/[lockedOut] describe the last refused attempt. */
data class PinPrompt(val attemptsLeft: Int? = null, val lockedOut: Boolean = false)

sealed interface PlaybackStatus {
    data object Loading : PlaybackStatus
    data object Playing : PlaybackStatus
    data object Paused : PlaybackStatus
    data class Retrying(val attempt: Int) : PlaybackStatus
    data class Failed(val error: PlayerError, val canRetry: Boolean) : PlaybackStatus
}

data class PlayerUiState(
    val channel: LiveChannel? = null,
    val status: PlaybackStatus = PlaybackStatus.Loading,
    val position: Int? = null,
    val total: Int = 0,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesOff: Boolean = true,
    val aspect: AspectMode = AspectMode.FIT,
)

/**
 * Owns the ExoPlayer instance for the player screen; it is released in [onCleared], so leaving
 * the screen never leaves a player (or a network stream) running.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val liveRepository: LiveRepository,
    private val playbackResolver: PlaybackResolver,
    private val playerFactory: YallPlayerFactory,
    private val parentalRepository: ParentalRepository,
    private val personalization: PersonalizationRepository,
    private val epgRepository: EpgRepository,
    private val clock: Clock,
    private val timeshiftRecorder: TimeshiftRecorder,
    private val userPreferences: UserPreferencesRepository,
    handoff: PlayerHandoff,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<PlayerRoute>()
    private val filter = ChannelFilterCodec.decode(route.filter)

    /** The channel list's preview player, already playing this channel (OK on a previewed row). */
    private var adopted: PlayerHandoff.Handed? = handoff.take(route.channelId)

    val player: ExoPlayer = adopted?.player ?: playerFactory.create()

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

    private var navigator = ChannelNavigator(emptyList())
    private val currentId = MutableStateFlow(savedStateHandle.get<Long>(KEY_CURRENT) ?: route.channelId)
    private val status = MutableStateFlow<PlaybackStatus>(PlaybackStatus.Loading)
    private val tracks = MutableStateFlow(Tracks.EMPTY)
    private val aspect = MutableStateFlow(AspectMode.FIT)
    private val listSize = MutableStateFlow(0)
    private var loadJob: Job? = null
    private var retryJob: Job? = null
    private var attempts = 0
    private var markedWatched = false
    private var inBackground = false
    private var previousChannelId: Long? = null

    private val zap = MutableStateFlow("")

    /** Digits typed with the remote for number zapping (empty when none). */
    val zapInput: StateFlow<String> = zap
    private var zapJob: Job? = null

    private val sleep = MutableStateFlow<Int?>(null)

    /** Minutes left before the sleep timer pauses playback; null when it is off. */
    val sleepMinutesLeft: StateFlow<Int?> = sleep
    private val sleepEndedState = MutableStateFlow(false)

    /** True once the sleep timer has paused playback, until the user resumes. */
    val sleepEnded: StateFlow<Boolean> = sleepEndedState
    private var sleepJob: Job? = null

    /** Source of the channel playing, kept for live pause. */
    private var currentSource: PlaybackSource? = null
    private var timeshift: TimeshiftSession? = null
    private var timeshiftTicker: Job? = null
    private val behindLiveState = MutableStateFlow<Long?>(null)

    /** How far behind live playback is after a live pause; null while watching live. */
    val behindLive: StateFlow<Long?> = behindLiveState

    val uiState: StateFlow<PlayerUiState> = combine(
        currentId.flatMapLatest { liveRepository.observeChannel(it) },
        status,
        tracks,
        aspect,
        listSize,
    ) { channel, status, tracks, aspect, _ ->
        PlayerUiState(
            channel = channel,
            status = status,
            position = channel?.let { navigator.positionOf(it.id) },
            total = navigator.size,
            audioTracks = TrackSupport.options(tracks, C.TRACK_TYPE_AUDIO),
            subtitleTracks = TrackSupport.options(tracks, C.TRACK_TYPE_TEXT),
            subtitlesOff = TrackSupport.isDisabled(player, C.TRACK_TYPE_TEXT) ||
                TrackSupport.options(tracks, C.TRACK_TYPE_TEXT).none { it.selected },
            aspect = aspect,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerUiState())

    private val ticker: Flow<Long> = flow {
        while (true) {
            emit(clock.nowEpochMillis())
            delay(ON_AIR_TICK_MS)
        }
    }

    /** Now/next programmes of the current channel from the stored guide (empty without a guide). */
    val onAir: StateFlow<OnAirInfo> = currentId.flatMapLatest { id ->
        ticker.flatMapLatest { now ->
            epgRepository.observeSchedule(id, now, now + ON_AIR_WINDOW_MS).map { OnAirInfo(NowNext.from(it, now), now) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnAirInfo())

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            // The recording ran out (stream ended or lost): back to live.
            if (playbackState == Player.STATE_ENDED && timeshift != null) goLive() else updateStatus()
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) = updateStatus()
        override fun onTracksChanged(newTracks: Tracks) {
            tracks.value = newTracks
        }
        override fun onPlayerError(error: PlaybackException) = handleError(error)
    }

    init {
        player.addListener(listener)
        // Subtitles stay off unless the user asks for them.
        TrackSupport.disable(player, C.TRACK_TYPE_TEXT)
        // Profile defaults: preferred audio / subtitle languages and picture format.
        viewModelScope.launch { applyPreferences(personalization.observePreferences().first()) }
        viewModelScope.launch {
            navigator = ChannelNavigator(liveRepository.channelIds(filter))
            listSize.value = navigator.size
        }
        play(currentId.value)
    }

    fun play(channelId: Long) {
        stopTimeshift()
        retryJob?.cancel()
        loadJob?.cancel()
        attempts = 0
        markedWatched = false
        if (channelId != currentId.value) previousChannelId = currentId.value
        currentId.value = channelId
        savedStateHandle[KEY_CURRENT] = channelId
        load(channelId)
    }

    fun next() = navigator.next(currentId.value)?.let(::play)

    fun previous() = navigator.previous(currentId.value)?.let(::play)

    fun retry() = play(currentId.value)

    /** Number zapping: digits add up, and the channel opens after a short pause (or with OK). */
    fun typeDigit(digit: Int) {
        if (digit !in 0..9 || zap.value.length >= MAX_ZAP_DIGITS) return
        zap.value += digit
        zapJob?.cancel()
        zapJob = viewModelScope.launch {
            delay(ZAP_DELAY_MS)
            commitZap()
        }
    }

    fun commitZap() {
        zapJob?.cancel()
        val position = zap.value.toIntOrNull()
        zap.value = ""
        position?.let(navigator::at)?.let(::play)
    }

    /** Back to the channel watched just before (the remote's "last channel" key). */
    fun lastChannel() {
        previousChannelId?.takeIf { it != currentId.value }?.let(::play)
    }

    /** Off -> 30 -> 60 -> 90 min -> off; while running, jumps to the next step above the time left. */
    fun cycleSleepTimer() {
        val left = sleep.value
        val next = if (left == null) SLEEP_STEPS.first() else SLEEP_STEPS.firstOrNull { it > left }
        sleepJob?.cancel()
        sleepEndedState.value = false
        sleep.value = next
        if (next == null) return
        sleepJob = viewModelScope.launch {
            var minutes = next
            while (minutes > 0) {
                delay(60_000)
                minutes--
                sleep.value = minutes
            }
            player.pause()
            sleep.value = null
            sleepEndedState.value = true
        }
    }

    fun resumeAfterSleep() {
        sleepEndedState.value = false
        player.play()
    }

    /**
     * Pausing a live MPEG-TS channel stops the player's connection and records the stream to disk
     * (most providers allow one connection); playing again resumes from the recording, behind live.
     * HLS channels and live pause turned off simply pause the player.
     */
    fun togglePlayPause() {
        val session = timeshift
        when {
            player.isPlaying -> pauseLive()
            session != null && player.playbackState == Player.STATE_IDLE -> {
                player.setMediaSource(session.mediaSource())
                player.prepare()
                player.playWhenReady = true
            }
            else -> player.play()
        }
    }

    private fun pauseLive() {
        val source = currentSource
        if (timeshift != null || source == null || !timeshiftRecorder.supports(source)) {
            player.pause()
            return
        }
        viewModelScope.launch {
            val requested = userPreferences.preferences.first().livePause.megabytes * MEGABYTE
            val capacity = timeshiftRecorder.capacityFor(requested)
            if (capacity <= 0 || !player.isPlaying) {
                player.pause()
                return@launch
            }
            player.stop() // frees the provider connection; the last picture stays on screen
            val session = timeshiftRecorder.start(source, capacity, viewModelScope)
            timeshift = session
            status.value = PlaybackStatus.Paused
            timeshiftTicker = launch {
                while (true) {
                    behindLiveState.value = session.delayMillis
                    delay(1_000)
                }
            }
        }
    }

    /** Leaves live pause: drops the recording and plays the channel live again. */
    fun goLive() {
        if (timeshift == null) return
        stopTimeshift()
        load(currentId.value)
    }

    private fun stopTimeshift() {
        timeshiftTicker?.cancel()
        timeshiftTicker = null
        timeshift?.stop()
        timeshift = null
        behindLiveState.value = null
    }

    fun selectAudio(option: TrackOption) = TrackSupport.select(player, player.currentTracks, option, C.TRACK_TYPE_AUDIO)

    fun selectSubtitles(option: TrackOption?) {
        if (option == null) TrackSupport.disable(player, C.TRACK_TYPE_TEXT) else TrackSupport.select(player, player.currentTracks, option, C.TRACK_TYPE_TEXT)
        tracks.value = player.currentTracks
    }

    fun cycleAspect() {
        aspect.value = aspect.value.next()
    }

    fun toggleFavorite() {
        val channel = uiState.value.channel ?: return
        viewModelScope.launch { liveRepository.setFavorite(channel.id, !channel.isFavorite) }
    }

    /** Live streams are stopped (not just paused) in background to free bandwidth and decoders. */
    fun onBackground() {
        inBackground = true
        stopTimeshift()
        retryJob?.cancel()
        player.stop()
    }

    fun onForeground() {
        if (!inBackground) return
        inBackground = false
        load(currentId.value)
    }

    private fun load(channelId: Long) {
        status.value = PlaybackStatus.Loading
        val handed = adopted
        adopted = null
        if (handed != null && handed.channelId == channelId) {
            // Continues the preview full screen: same connection, no reload.
            currentSource = handed.source
            player.playWhenReady = true
            updateStatus()
            return
        }
        loadJob = viewModelScope.launch {
            try {
                val source = playbackResolver.resolve(channelId)
                currentSource = source
                player.setMediaSource(playerFactory.mediaSource(source))
                player.prepare()
                player.playWhenReady = true
            } catch (e: PlaybackResolutionException) {
                status.value = PlaybackStatus.Failed(
                    when (e.error) {
                        PlaybackResolutionError.MISSING_CREDENTIALS -> PlayerError.MISSING_CREDENTIALS
                        PlaybackResolutionError.CHANNEL_NOT_FOUND, PlaybackResolutionError.CONTENT_NOT_FOUND, PlaybackResolutionError.CATCHUP_UNAVAILABLE -> PlayerError.NOT_FOUND
                        PlaybackResolutionError.PARENTAL_PIN_REQUIRED -> PlayerError.PARENTAL_PIN_REQUIRED.also { pinPromptState.value = PinPrompt() }
                        PlaybackResolutionError.PARENTAL_BLOCKED -> PlayerError.PARENTAL_BLOCKED
                    },
                    canRetry = false,
                )
            }
        }
    }

    private fun updateStatus() {
        if (status.value is PlaybackStatus.Failed || status.value is PlaybackStatus.Retrying) {
            if (player.playbackState != Player.STATE_READY) return
        }
        status.value = when {
            player.playbackState == Player.STATE_READY && player.isPlaying -> {
                attempts = 0
                if (!markedWatched) {
                    markedWatched = true
                    val id = currentId.value
                    viewModelScope.launch { liveRepository.markWatched(id) }
                }
                PlaybackStatus.Playing
            }
            player.playbackState == Player.STATE_READY -> PlaybackStatus.Paused
            player.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.Loading
            player.playbackState == Player.STATE_IDLE && timeshift != null -> PlaybackStatus.Paused
            else -> status.value
        }
    }

    private fun handleError(error: PlaybackException) {
        val kind = PlaybackErrorClassifier.classify(error)
        if (kind == PlaybackErrorKind.BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition()
            player.prepare()
            return
        }
        if (kind.retryable && attempts < RetryPolicy.MAX_AUTOMATIC_RETRIES && !inBackground) {
            attempts++
            status.value = PlaybackStatus.Retrying(attempts)
            retryJob = viewModelScope.launch {
                delay(RetryPolicy.delayMillis(attempts))
                player.prepare()
                player.playWhenReady = true
            }
            return
        }
        status.value = PlaybackStatus.Failed(kind.toPlayerError(), canRetry = kind != PlaybackErrorKind.UNSUPPORTED_FORMAT)
    }

    private fun applyPreferences(prefs: ProfilePreferences) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(prefs.audioLanguage)
            .setPreferredTextLanguage(prefs.subtitleLanguage)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !prefs.subtitlesEnabled)
            .build()
        tracks.value = player.currentTracks
        aspect.value = AspectMode.valueOf(prefs.aspect.name)
    }

    override fun onCleared() {
        stopTimeshift()
        player.removeListener(listener)
        player.release()
    }

    private companion object {
        const val KEY_CURRENT = "current_channel"
        const val ON_AIR_TICK_MS = 30_000L
        const val ON_AIR_WINDOW_MS = 12L * 60 * 60 * 1000
        const val ZAP_DELAY_MS = 1_500L
        const val MAX_ZAP_DIGITS = 4
        const val MEGABYTE = 1024L * 1024
        val SLEEP_STEPS = listOf(30, 60, 90)
    }
}

private fun PlaybackErrorKind.toPlayerError(): PlayerError = when (this) {
    PlaybackErrorKind.NETWORK -> PlayerError.NETWORK
    PlaybackErrorKind.ACCESS_DENIED -> PlayerError.ACCESS_DENIED
    PlaybackErrorKind.NOT_FOUND -> PlayerError.NOT_FOUND
    PlaybackErrorKind.SERVER -> PlayerError.SERVER
    PlaybackErrorKind.UNSUPPORTED_FORMAT -> PlayerError.UNSUPPORTED_FORMAT
    PlaybackErrorKind.BEHIND_LIVE_WINDOW, PlaybackErrorKind.UNKNOWN -> PlayerError.UNKNOWN
}
