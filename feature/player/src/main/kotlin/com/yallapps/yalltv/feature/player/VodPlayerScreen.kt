package com.yallapps.yalltv.feature.player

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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.ChoiceDialog
import com.yallapps.yalltv.core.designsystem.component.ChoiceOption
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ParentalPinDialog
import com.yallapps.yalltv.core.designsystem.component.formatClock
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import kotlinx.coroutines.delay

fun NavGraphBuilder.vodPlayerScreen(formFactor: FormFactor, onExit: () -> Unit) {
    composable<VodPlayerRoute> {
        val viewModel: VodPlayerViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        VodPlayerScreen(viewModel, state, isTv = formFactor == FormFactor.TV, onExit = onExit)
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun VodPlayerScreen(viewModel: VodPlayerViewModel, state: VodPlayerUiState, isTv: Boolean, onExit: () -> Unit) {
    var overlayVisible by remember { mutableStateOf(true) }
    var interactions by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<PickerDialog?>(null) }
    val rootFocus = remember { FocusRequester() }
    val firstControl = remember { FocusRequester() }
    fun showOverlay() {
        overlayVisible = true
        interactions++
    }
    fun seek(delta: Long) {
        viewModel.seekBy(delta)
        showOverlay()
    }

    PlaybackLifecycle(viewModel::onBackground, viewModel::onForeground)
    if (!isTv) ImmersiveMode()

    val keepOverlay = state.status !is PlaybackStatus.Playing || dialog != null || state.ended
    LaunchedEffect(overlayVisible, interactions, keepOverlay) {
        if (overlayVisible && !keepOverlay) {
            delay(OVERLAY_TIMEOUT_MS)
            overlayVisible = false
        }
    }
    LaunchedEffect(overlayVisible, state.ended) {
        runCatching { if (overlayVisible && isTv) firstControl.requestFocus() else rootFocus.requestFocus() }
    }
    BackHandler(enabled = overlayVisible && state.status is PlaybackStatus.Playing && !state.ended) { overlayVisible = false }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        viewModel.togglePlayPause(); showOverlay(); true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seek(VodPlayerViewModel.SEEK_STEP_MILLIS); true }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { seek(-VodPlayerViewModel.SEEK_STEP_MILLIS); true }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> if (state.nextEpisode != null) { viewModel.playNext(); true } else false
                    // Hidden controls: Left/Right seek directly, other keys reveal the controls.
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (!overlayVisible) { seek(-VodPlayerViewModel.SEEK_STEP_MILLIS); true } else { interactions++; false }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (!overlayVisible) { seek(VodPlayerViewModel.SEEK_STEP_MILLIS); true } else { interactions++; false }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN ->
                        if (!overlayVisible) { showOverlay(); true } else { interactions++; false }
                    else -> false
                }
            }
            .then(
                if (isTv) Modifier else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (overlayVisible) overlayVisible = false else showOverlay()
                },
            )
            .testTag("vod_player_root"),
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

        if (state.ended && state.status !is PlaybackStatus.Failed) {
            EndPanel(state, isTv, firstControl, onNext = viewModel::playNext, onRestart = viewModel::restart, onExit = onExit, modifier = Modifier.align(Alignment.Center))
        }

        AnimatedVisibility(visible = overlayVisible && !state.ended && state.status !is PlaybackStatus.Failed, enter = fadeIn(), exit = fadeOut()) {
            VodControls(
                state = state,
                isTv = isTv,
                firstControl = firstControl,
                onPlayPause = { viewModel.togglePlayPause(); interactions++ },
                onSeekBy = { viewModel.seekBy(it); interactions++ },
                onSeekTo = { viewModel.seekTo(it); interactions++ },
                onNext = { viewModel.playNext() },
                onAudio = { dialog = PickerDialog.AUDIO },
                onSubtitles = { dialog = PickerDialog.SUBTITLES },
                onAspect = { viewModel.cycleAspect(); interactions++ },
            )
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
private fun VodControls(
    state: VodPlayerUiState,
    isTv: Boolean,
    firstControl: FocusRequester,
    onPlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onNext: () -> Unit,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    onAspect: () -> Unit,
) {
    val horizontal = if (isTv) 48.dp else YallSpacing.md
    val vertical = if (isTv) 27.dp else YallSpacing.md
    val playing = state.status is PlaybackStatus.Playing
    val controls = buildList {
        add(PlayerControl(stringResource(R.string.player_rewind), YallIcons.Rewind, { onSeekBy(-VodPlayerViewModel.SEEK_STEP_MILLIS) }))
        add(
            PlayerControl(
                label = stringResource(if (playing) R.string.player_pause else R.string.player_play),
                icon = if (playing) YallIcons.Pause else YallIcons.Play,
                onClick = onPlayPause,
                primary = true,
                modifier = Modifier.focusRequester(firstControl).testTag("vod_play_pause"),
            ),
        )
        add(PlayerControl(stringResource(R.string.player_forward), YallIcons.Forward, { onSeekBy(VodPlayerViewModel.SEEK_STEP_MILLIS) }))
        if (state.nextEpisode != null) add(PlayerControl(stringResource(R.string.player_next_episode), YallIcons.Next, onNext))
        if (state.audioTracks.size > 1) add(PlayerControl(stringResource(R.string.player_audio), YallIcons.Audio, onAudio))
        if (state.subtitleTracks.isNotEmpty()) add(PlayerControl(stringResource(R.string.player_subtitles), YallIcons.Subtitles, onSubtitles))
        add(PlayerControl(aspectLabel(state.aspect), YallIcons.Aspect, onAspect))
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(TopScrim)
                .safeDrawingPadding()
                .padding(horizontal = horizontal, vertical = vertical),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                state.info?.let { info ->
                    Text(info.title, style = YallTheme.typography.headline, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    info.subtitle?.let { Text(it, style = YallTheme.typography.body, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Spacer(Modifier.width(YallSpacing.lg))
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
            SeekBar(state, isTv, onSeekTo)
            Spacer(Modifier.height(YallSpacing.md))
            PlayerControlBar(controls, isTv)
        }
    }
}

/** Elapsed time, bar, remaining time. On TV seeking uses the rewind/forward buttons and Left/Right. */
@Composable
private fun SeekBar(state: VodPlayerUiState, isTv: Boolean, onSeekTo: (Long) -> Unit) {
    val duration = state.durationMillis
    val timeStyle = YallTheme.typography.label
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatClock(state.positionMillis), style = timeStyle, color = Color.White, modifier = Modifier.testTag("vod_position"))
        Spacer(Modifier.width(YallSpacing.md))
        Box(Modifier.weight(1f)) {
            if (duration <= 0 || isTv) {
                PlayerProgress(if (duration > 0) state.positionMillis.toFloat() / duration else 0f, height = 6.dp)
            } else {
                var dragging by remember { mutableStateOf(false) }
                var dragValue by remember { mutableFloatStateOf(0f) }
                Slider(
                    value = if (dragging) dragValue else (state.positionMillis.toFloat() / duration).coerceIn(0f, 1f),
                    onValueChange = {
                        dragging = true
                        dragValue = it
                    },
                    onValueChangeFinished = {
                        dragging = false
                        onSeekTo((dragValue * duration).toLong())
                    },
                    colors = SliderDefaults.colors(thumbColor = YallTheme.colors.accent, activeTrackColor = YallTheme.colors.accent),
                    modifier = Modifier.testTag("vod_seek"),
                )
            }
        }
        Spacer(Modifier.width(YallSpacing.md))
        Text(
            if (duration > 0) stringResource(R.string.player_remaining, formatClock((duration - state.positionMillis).coerceAtLeast(0))) else "--:--",
            style = timeStyle,
            color = Color.White.copy(alpha = 0.75f),
        )
    }
}

@Composable
private fun EndPanel(
    state: VodPlayerUiState,
    isTv: Boolean,
    firstControl: FocusRequester,
    onNext: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier,
) {
    val next = state.nextEpisode
    Column(
        modifier = modifier
            .widthIn(max = 600.dp)
            .background(YallTheme.colors.surfaceElevated.copy(alpha = 0.95f), YallShapes.large)
            .padding(YallSpacing.xl)
            .testTag("vod_end_panel"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (next != null) {
            Text(stringResource(R.string.player_up_next), style = YallTheme.typography.label, color = YallTheme.colors.accent)
            Spacer(Modifier.height(YallSpacing.xs))
            Text(
                stringResource(R.string.player_episode_label, next.season, next.episode, next.title),
                style = YallTheme.typography.title,
                color = YallTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            state.autoNextIn?.let {
                Spacer(Modifier.height(YallSpacing.xs))
                Text(stringResource(R.string.player_auto_next, it), style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
            }
            Spacer(Modifier.height(YallSpacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                AdaptiveButton(stringResource(R.string.player_play_next), onNext, isTv, Modifier.focusRequester(firstControl), icon = YallIcons.Next)
                AdaptiveButton(stringResource(R.string.player_back), onExit, isTv, style = ActionStyle.Secondary)
            }
        } else {
            Text(stringResource(R.string.player_finished), style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
            Spacer(Modifier.height(YallSpacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                AdaptiveButton(stringResource(R.string.player_back), onExit, isTv, Modifier.focusRequester(firstControl))
                AdaptiveButton(stringResource(R.string.player_watch_again), onRestart, isTv, style = ActionStyle.Secondary, icon = YallIcons.Refresh)
            }
        }
    }
}
