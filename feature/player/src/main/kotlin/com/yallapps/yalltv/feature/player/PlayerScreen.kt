package com.yallapps.yalltv.feature.player

import com.yallapps.yalltv.core.designsystem.component.QualityBadges
import com.yallapps.yalltv.domain.model.ChannelQuality
import android.app.Activity
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.ChoiceDialog
import com.yallapps.yalltv.core.designsystem.component.ChoiceOption
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.formatClock
import com.yallapps.yalltv.core.designsystem.component.ParentalPinDialog
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.core.player.AspectMode
import kotlinx.coroutines.delay

internal enum class PickerDialog { AUDIO, SUBTITLES }

@OptIn(UnstableApi::class)
@Composable
internal fun PlayerScreen(viewModel: PlayerViewModel, state: PlayerUiState, isTv: Boolean, onExit: () -> Unit) {
    var overlayVisible by remember { mutableStateOf(true) }
    var interactions by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<PickerDialog?>(null) }
    val rootFocus = remember { FocusRequester() }
    val firstControl = remember { FocusRequester() }
    fun showOverlay() {
        overlayVisible = true
        interactions++
    }

    val onAir by viewModel.onAir.collectAsStateWithLifecycle()
    val zapInput by viewModel.zapInput.collectAsStateWithLifecycle()
    val sleepLeft by viewModel.sleepMinutesLeft.collectAsStateWithLifecycle()
    val sleepEnded by viewModel.sleepEnded.collectAsStateWithLifecycle()
    val behindLive by viewModel.behindLive.collectAsStateWithLifecycle()
    PlaybackLifecycle(viewModel::onBackground, viewModel::onForeground)
    if (!isTv) ImmersiveMode()

    // Auto-hide controls while playing; keep them while loading, failing or with a dialog open.
    val keepOverlay = state.status !is PlaybackStatus.Playing || dialog != null
    LaunchedEffect(overlayVisible, interactions, keepOverlay) {
        if (overlayVisible && !keepOverlay) {
            delay(OVERLAY_TIMEOUT_MS)
            overlayVisible = false
        }
    }
    LaunchedEffect(overlayVisible) {
        runCatching { if (overlayVisible && isTv) firstControl.requestFocus() else rootFocus.requestFocus() }
    }
    BackHandler(enabled = overlayVisible && state.status is PlaybackStatus.Playing) { overlayVisible = false }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = event.key.nativeKeyCode
                if (code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
                    viewModel.typeDigit(code - KeyEvent.KEYCODE_0)
                    return@onPreviewKeyEvent true
                }
                if (code in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) {
                    viewModel.typeDigit(code - KeyEvent.KEYCODE_NUMPAD_0)
                    return@onPreviewKeyEvent true
                }
                if (zapInput.isNotEmpty() && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) {
                    viewModel.commitZap()
                    return@onPreviewKeyEvent true
                }
                when (code) {
                    KeyEvent.KEYCODE_LAST_CHANNEL -> { viewModel.lastChannel(); showOverlay(); true }
                    KeyEvent.KEYCODE_CHANNEL_UP -> { viewModel.previous(); showOverlay(); true }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> { viewModel.next(); showOverlay(); true }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        viewModel.togglePlayPause(); showOverlay(); true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> if (!overlayVisible) { viewModel.previous(); showOverlay(); true } else { interactions++; false }
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (!overlayVisible) { viewModel.next(); showOverlay(); true } else { interactions++; false }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT ->
                        if (!overlayVisible) { showOverlay(); true } else { interactions++; false }
                    else -> false
                }
            }
            .then(
                if (isTv) Modifier else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (overlayVisible) overlayVisible = false else showOverlay()
                },
            )
            .testTag("player_root"),
    ) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    keepScreenOn = true
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    player = viewModel.player
                }
            },
            update = { it.resizeMode = state.aspect.resizeMode },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )

        when (val status = state.status) {
            PlaybackStatus.Loading -> Box(Modifier.align(Alignment.Center)) { LoadingIndicator() }
            is PlaybackStatus.Retrying -> Box(Modifier.align(Alignment.Center)) {
                LoadingIndicator(label = stringResource(R.string.player_retrying, status.attempt))
            }
            is PlaybackStatus.Failed -> ErrorPanel(status, isTv, onRetry = viewModel::retry, onExit = onExit, modifier = Modifier.align(Alignment.Center))
            else -> Unit
        }

        AnimatedVisibility(visible = overlayVisible && state.status !is PlaybackStatus.Failed, enter = fadeIn(), exit = fadeOut()) {
            Controls(
                state = state,
                onAir = onAir,
                isTv = isTv,
                firstControl = firstControl,
                onPlayPause = { viewModel.togglePlayPause(); interactions++ },
                onPrevious = { viewModel.previous(); interactions++ },
                onNext = { viewModel.next(); interactions++ },
                onFavorite = { viewModel.toggleFavorite(); interactions++ },
                onAudio = { dialog = PickerDialog.AUDIO },
                onSubtitles = { dialog = PickerDialog.SUBTITLES },
                onAspect = { viewModel.cycleAspect(); interactions++ },
                sleepLeft = sleepLeft,
                onSleep = { viewModel.cycleSleepTimer(); interactions++ },
                behindLive = behindLive,
                onGoLive = { viewModel.goLive(); interactions++ },
            )
        }

        if (zapInput.isNotEmpty()) {
            Text(
                text = zapInput,
                style = YallTheme.typography.display,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(top = 96.dp, end = 48.dp)
                    .background(Color.Black.copy(alpha = 0.6f), YallShapes.medium)
                    .padding(horizontal = YallSpacing.lg, vertical = YallSpacing.sm)
                    .testTag("player_zap"),
            )
        }

        if (sleepEnded) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.75f), YallShapes.medium)
                    .padding(YallSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.player_sleep_ended), style = YallTheme.typography.title, color = Color.White)
                Spacer(Modifier.height(YallSpacing.md))
                AdaptiveButton(text = stringResource(R.string.player_resume), onClick = viewModel::resumeAfterSleep, isTv = isTv)
            }
        }
    }

    val pin by viewModel.pinPrompt.collectAsStateWithLifecycle()
    pin?.let { prompt ->
        ParentalPinDialog(
            isTv = isTv,
            onSubmit = viewModel::submitPin,
            onDismiss = viewModel::dismissPin,
            wrongAttemptsLeft = prompt.attemptsLeft,
            lockedOut = prompt.lockedOut,
        )
    }

    when (dialog) {
        PickerDialog.AUDIO -> ChoiceDialog(
            title = stringResource(R.string.player_audio),
            options = state.audioTracks.map { ChoiceOption(it.label, it.selected) },
            onSelect = { index -> viewModel.selectAudio(state.audioTracks[index]); dialog = null },
            onDismiss = { dialog = null },
            isTv = isTv,
        )
        PickerDialog.SUBTITLES -> ChoiceDialog(
            title = stringResource(R.string.player_subtitles),
            options = listOf(ChoiceOption(stringResource(R.string.player_subtitles_off), state.subtitlesOff)) +
                state.subtitleTracks.map { ChoiceOption(it.label, it.selected && !state.subtitlesOff) },
            onSelect = { index -> viewModel.selectSubtitles(state.subtitleTracks.getOrNull(index - 1)); dialog = null },
            onDismiss = { dialog = null },
            isTv = isTv,
        )
        null -> Unit
    }
}

@Composable
private fun Controls(
    state: PlayerUiState,
    onAir: OnAirInfo,
    isTv: Boolean,
    firstControl: FocusRequester,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onFavorite: () -> Unit,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    onAspect: () -> Unit,
    sleepLeft: Int?,
    onSleep: () -> Unit,
    behindLive: Long? = null,
    onGoLive: () -> Unit = {},
) {
    val channel = state.channel
    val horizontal = if (isTv) 48.dp else YallSpacing.md
    val vertical = if (isTv) 27.dp else YallSpacing.md
    val playing = state.status is PlaybackStatus.Playing
    val controls = buildList {
        add(
            PlayerControl(
                label = stringResource(if (playing) R.string.player_pause else R.string.player_play),
                icon = if (playing) YallIcons.Pause else YallIcons.Play,
                onClick = onPlayPause,
                primary = true,
                modifier = Modifier.focusRequester(firstControl).testTag("player_play_pause"),
            ),
        )
        if (behindLive != null) {
            add(PlayerControl(stringResource(R.string.player_go_live), YallIcons.Forward, onGoLive, modifier = Modifier.testTag("player_go_live")))
        }
        if (state.total > 1) {
            add(PlayerControl(stringResource(R.string.player_previous), YallIcons.ChevronUp, onPrevious))
            add(PlayerControl(stringResource(R.string.player_next), YallIcons.ChevronDown, onNext))
        }
        add(
            PlayerControl(
                label = stringResource(if (channel?.isFavorite == true) R.string.player_unfavorite else R.string.player_favorite),
                icon = if (channel?.isFavorite == true) YallIcons.Star else YallIcons.StarOutline,
                onClick = onFavorite,
            ),
        )
        if (state.audioTracks.size > 1) add(PlayerControl(stringResource(R.string.player_audio), YallIcons.Audio, onAudio))
        if (state.subtitleTracks.isNotEmpty()) add(PlayerControl(stringResource(R.string.player_subtitles), YallIcons.Subtitles, onSubtitles))
        add(PlayerControl(aspectLabel(state.aspect), YallIcons.Aspect, onAspect))
        add(
            PlayerControl(
                label = sleepLeft?.let { stringResource(R.string.player_sleep_in, it) } ?: stringResource(R.string.player_sleep_timer),
                icon = YallIcons.History,
                onClick = onSleep,
                modifier = Modifier.testTag("player_sleep"),
            ),
        )
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TopScrim)
                .safeDrawingPadding()
                .padding(horizontal = horizontal, vertical = vertical),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val position = state.position
            if (position != null && state.total > 1) {
                Text(stringResource(R.string.player_position, position, state.total), style = YallTheme.typography.label, color = Color.White.copy(alpha = 0.75f))
            }
            Spacer(Modifier.weight(1f))
            PlayerClock()
        }
        Spacer(Modifier.weight(1f))
        Column(
            Modifier
                .fillMaxWidth()
                .background(BottomScrim)
                .safeDrawingPadding()
                .padding(start = horizontal, end = horizontal, top = 64.dp, bottom = vertical),
        ) {
            if (channel != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelLogo(channel.name, channel.logoUrl, size = if (isTv) 72.dp else 48.dp)
                    Spacer(Modifier.width(YallSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                channel.name,
                                style = YallTheme.typography.headline,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(YallSpacing.sm))
                            if (behindLive == null) {
                                LiveBadge(stringResource(R.string.player_live))
                            } else {
                                // Live pause: how far behind live, instead of the LIVE badge.
                                LiveBadge(stringResource(R.string.player_behind_live, formatClock(behindLive)))
                            }
                            val badges = remember(channel.name) { ChannelQuality.badges(channel.name) }
                            if (badges.isNotEmpty()) {
                                Spacer(Modifier.width(YallSpacing.xs))
                                QualityBadges(badges, color = Color.White)
                            }
                        }
                        OnAirLines(onAir)
                    }
                }
                Spacer(Modifier.height(YallSpacing.md))
            }
            PlayerControlBar(controls, isTv)
        }
    }
}

/** What is on now (title, times, progress) and next, when the channel has a guide. */
@Composable
private fun OnAirLines(onAir: OnAirInfo) {
    val current = onAir.nowNext.now
    val next = onAir.nowNext.next
    if (current != null) {
        Spacer(Modifier.height(YallSpacing.xxs))
        Text(current.title, style = YallTheme.typography.title, color = Color.White.copy(alpha = 0.92f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(YallSpacing.xs))
        Row(Modifier.widthIn(max = 560.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatTimeOfDay(current.startMillis), style = YallTheme.typography.caption, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.width(YallSpacing.sm))
            PlayerProgress(current.progressAt(onAir.now), Modifier.weight(1f))
            Spacer(Modifier.width(YallSpacing.sm))
            Text(formatTimeOfDay(current.stopMillis), style = YallTheme.typography.caption, color = Color.White.copy(alpha = 0.7f))
        }
    }
    if (next != null) {
        Spacer(Modifier.height(YallSpacing.xxs))
        Text(
            stringResource(R.string.player_on_next, formatTimeOfDay(next.startMillis), next.title),
            style = YallTheme.typography.caption,
            color = Color.White.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun aspectLabel(mode: AspectMode): String = stringResource(
    when (mode) {
        AspectMode.FIT -> R.string.player_aspect_fit
        AspectMode.FILL -> R.string.player_aspect_fill
        AspectMode.ZOOM -> R.string.player_aspect_zoom
    },
)

@Composable
internal fun ErrorPanel(status: PlaybackStatus.Failed, isTv: Boolean, onRetry: () -> Unit, onExit: () -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    Column(
        modifier = modifier
            .widthIn(max = 560.dp)
            .background(YallTheme.colors.surfaceElevated.copy(alpha = 0.95f), YallShapes.large)
            .padding(YallSpacing.xl)
            .testTag("player_error"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.player_error_title), style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
        Spacer(Modifier.height(YallSpacing.xs))
        Text(errorMessage(status.error), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(YallSpacing.lg))
        Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
            if (status.canRetry) {
                AdaptiveButton(stringResource(R.string.player_retry), onRetry, isTv, icon = YallIcons.Refresh, modifier = Modifier.focusRequester(focus))
                AdaptiveButton(stringResource(R.string.player_back), onExit, isTv, style = ActionStyle.Secondary)
            } else {
                AdaptiveButton(stringResource(R.string.player_back), onExit, isTv, modifier = Modifier.focusRequester(focus))
            }
        }
    }
    LaunchedEffect(status) { runCatching { focus.requestFocus() } }
}

@Composable
private fun errorMessage(error: PlayerError): String = stringResource(
    when (error) {
        PlayerError.NETWORK -> R.string.player_error_network
        PlayerError.ACCESS_DENIED -> R.string.player_error_access_denied
        PlayerError.NOT_FOUND -> R.string.player_error_not_found
        PlayerError.SERVER -> R.string.player_error_server
        PlayerError.UNSUPPORTED_FORMAT -> R.string.player_error_unsupported
        PlayerError.MISSING_CREDENTIALS -> R.string.player_error_credentials
        PlayerError.PARENTAL_PIN_REQUIRED -> R.string.player_error_parental_pin
        PlayerError.PARENTAL_BLOCKED -> R.string.player_error_parental_blocked
        PlayerError.UNKNOWN -> R.string.player_error_unknown
    },
)

/** Stops the stream when the app goes to background and resumes it when it comes back. */
@Composable
internal fun PlaybackLifecycle(onBackground: () -> Unit, onForeground: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> onBackground()
                Lifecycle.Event.ON_START -> onForeground()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

/** Full-screen video on phones/tablets: system bars hidden, revealed by a swipe. */
@Composable
internal fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

internal const val OVERLAY_TIMEOUT_MS = 5_000L
