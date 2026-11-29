package com.yallapps.yalltv.feature.live

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import com.yallapps.yalltv.domain.model.Reminder
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ProgressLine
import com.yallapps.yalltv.core.designsystem.component.tv.TvIcon
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.Catchup
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.Programme
import kotlinx.coroutines.flow.Flow

internal class GuideGridActions(
    val row: (channelId: Long) -> Flow<List<Programme>>,
    val moveWindow: (start: Long) -> Unit,
    val toNow: () -> Unit,
    /** Keys ([Reminder.key]) of the programmes with a reminder. */
    val reminders: Set<String> = emptySet(),
    /** OK on an upcoming programme sets or clears its reminder. */
    val toggleReminder: (LiveChannel, Programme) -> Unit = { _, _ -> },
)

/** What the detail band at the top of the grid describes. */
private data class GridFocus(val channel: LiveChannel, val programme: Programme?)

/**
 * TV programme guide as a time grid: channels down the side, a two-hour window across. LEFT/RIGHT
 * move programme by programme and slide the window by half hours when needed; UP/DOWN change
 * channel; OK watches the channel. The band on top describes the focused programme.
 */
@Composable
internal fun GuideTvGrid(
    state: GuideUiState,
    channels: LazyPagingItems<LiveChannel>,
    actions: GuideGridActions,
    onSelectFilter: (com.yallapps.yalltv.domain.model.ChannelFilter) -> Unit,
    onSelectChannel: (Long) -> Unit,
    onPlay: (Long) -> Unit,
    onReplay: GuideReplay,
    onManageGuides: () -> Unit,
    onChooseGuideChannel: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var focus by remember { mutableStateOf<GridFocus?>(null) }
    var pendingFocus by remember { mutableStateOf<Long?>(null) }
    val windowStart = state.windowStart
    Column(modifier) {
        // Detail of the focused programme, with the time controls on the right.
        Row(Modifier.fillMaxWidth().height(DETAIL_HEIGHT), verticalAlignment = Alignment.Top) {
            DetailBand(focus, state.now, Modifier.weight(1f).fillMaxHeight())
            Spacer(Modifier.width(YallSpacing.md))
            Row(Modifier.padding(top = YallSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                GridPill(stringResource(R.string.feature_guide_now), actions.toNow, Modifier.testTag("guide_now"))
                GridIconButton(YallIcons.ChevronUp, -90f, stringResource(R.string.feature_guide_previous_day), { actions.moveWindow(windowStart - DAY_MILLIS) })
                GridIconButton(YallIcons.ChevronUp, 90f, stringResource(R.string.feature_guide_next_day), { actions.moveWindow(windowStart + DAY_MILLIS) })
                if (onChooseGuideChannel != null && state.hasGuide && state.channel != null) {
                    Spacer(Modifier.width(YallSpacing.xxs))
                    GridPill(stringResource(R.string.feature_guide_map), onChooseGuideChannel, Modifier.testTag("guide_map"))
                }
                GridIconButton(YallIcons.Settings, 0f, stringResource(R.string.feature_guide_manage), onManageGuides)
            }
        }
        FilterRow(state, isTv = true, onSelectFilter)
        Spacer(Modifier.height(YallSpacing.sm))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val timelineWidth = maxWidth - CHANNEL_WIDTH - CELL_GAP
            val dpPerMilli = timelineWidth.value / GuideTimeline.WINDOW_MILLIS
            fun x(time: Long): Dp = ((time - windowStart) * dpPerMilli).dp
            Column(Modifier.fillMaxSize()) {
                Ruler(state, timelineWidth, ::x)
                Spacer(Modifier.height(YallSpacing.xxs))
                when {
                    channels.loadState.refresh is LoadState.Loading && channels.itemCount == 0 ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                    channels.itemCount == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.feature_live_category_empty_message), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
                    }
                    else -> LazyColumn(
                        Modifier.fillMaxSize().testTag("guide_grid"),
                        verticalArrangement = Arrangement.spacedBy(ROW_GAP),
                        contentPadding = PaddingValues(bottom = YallSpacing.md),
                    ) {
                        items(count = channels.itemCount, key = channels.itemKey { it.id }) { index ->
                            val channel = channels[index] ?: return@items
                            val row by remember(channel.id) { actions.row(channel.id) }.collectAsStateWithLifecycle(null)
                            GridRow(
                                channel = channel,
                                programmes = row,
                                state = state,
                                timelineWidth = timelineWidth,
                                x = ::x,
                                pendingFocus = pendingFocus,
                                onPendingDone = { pendingFocus = null },
                                onFocus = { programme ->
                                    focus = GridFocus(channel, programme)
                                    onSelectChannel(channel.id)
                                },
                                onMove = { target ->
                                    pendingFocus = target.id
                                    val moved = if (target.startMillis >= windowStart) {
                                        GuideTimeline.revealForward(windowStart, target)
                                    } else {
                                        GuideTimeline.revealBackward(windowStart, target)
                                    }
                                    if (moved != windowStart) actions.moveWindow(moved)
                                },
                                onPlay = { onPlay(channel.id) },
                                onReplay = { programme, subtitle -> onReplay(channel.id, programme, subtitle) },
                                reminders = actions.reminders,
                                onRemind = { programme -> actions.toggleReminder(channel, programme) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailBand(focus: GridFocus?, now: Long, modifier: Modifier) {
    val colors = YallTheme.colors
    val programme = focus?.programme
    Column(modifier, verticalArrangement = Arrangement.Center) {
        if (focus == null) {
            Text(stringResource(R.string.feature_guide_title), style = YallTheme.typography.headline, color = colors.textPrimary)
            Text(stringResource(R.string.feature_guide_tv_hint), style = YallTheme.typography.body, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            return@Column
        }
        val onAir = programme?.isOnAirAt(now) == true
        // Three lines at most: channel and time, title, then progress and description.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(focus.channel.name.uppercase(), style = YallTheme.typography.overline, color = colors.textTertiary, maxLines = 1)
            if (programme != null) {
                Text("  ·  ", style = YallTheme.typography.overline, color = colors.textTertiary)
                if (onAir) {
                    Text(stringResource(R.string.feature_guide_on_now).uppercase(), style = YallTheme.typography.overline, color = colors.accent, maxLines = 1)
                    Text("  ·  ", style = YallTheme.typography.overline, color = colors.textTertiary)
                }
                Text(formatTimeRange(programme).uppercase(), style = YallTheme.typography.overline, color = colors.textSecondary, maxLines = 1)
                if (programme.stopMillis <= now && Catchup.isAvailable(programme, focus.channel.catchupDays, now)) {
                    Text("  ·  ", style = YallTheme.typography.overline, color = colors.textTertiary)
                    Text(stringResource(R.string.feature_guide_replay_hint).uppercase(), style = YallTheme.typography.overline, color = colors.accent, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(YallSpacing.xxs))
        Text(
            programme?.let { listOfNotNull(it.title, it.subtitle).joinToString(" · ") } ?: stringResource(R.string.feature_guide_no_info),
            style = YallTheme.typography.title,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val description = programme?.description
        if (onAir || !description.isNullOrBlank()) {
            Spacer(Modifier.height(YallSpacing.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (programme != null && onAir) {
                    ProgressLine(programme.progressAt(now), Modifier.width(160.dp))
                    Spacer(Modifier.width(YallSpacing.sm))
                }
                if (!description.isNullOrBlank()) {
                    Text(description, style = YallTheme.typography.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Day of the window on the left, half-hour marks across the timeline. */
@Composable
private fun Ruler(state: GuideUiState, timelineWidth: Dp, x: (Long) -> Dp) {
    val colors = YallTheme.colors
    Row(Modifier.height(RULER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Text(
            dayLabel(state.now, dayIndex(state.now, state.windowStart)).uppercase(),
            style = YallTheme.typography.overline,
            color = colors.accent,
            maxLines = 1,
            modifier = Modifier.width(CHANNEL_WIDTH).padding(start = YallSpacing.xs),
        )
        Spacer(Modifier.width(CELL_GAP))
        Box(Modifier.width(timelineWidth).fillMaxHeight()) {
            val slots = (GuideTimeline.WINDOW_MILLIS / GuideTimeline.SLOT_MILLIS).toInt()
            repeat(slots) { i ->
                val time = state.windowStart + i * GuideTimeline.SLOT_MILLIS
                Row(Modifier.offset(x = x(time)).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(1.dp).height(12.dp).background(colors.outline))
                    Spacer(Modifier.width(YallSpacing.xs))
                    Text(formatTime(time), style = YallTheme.typography.caption, color = colors.textSecondary, maxLines = 1)
                }
            }
            if (state.now in state.windowStart until state.windowStart + GuideTimeline.WINDOW_MILLIS) {
                Box(
                    Modifier
                        .offset(x = x(state.now) - 4.dp)
                        .align(Alignment.BottomStart)
                        .size(width = 8.dp, height = 8.dp)
                        .background(colors.accent, YallShapes.pill),
                )
            }
        }
    }
}

@Composable
private fun GridRow(
    channel: LiveChannel,
    programmes: List<Programme>?,
    state: GuideUiState,
    timelineWidth: Dp,
    x: (Long) -> Dp,
    pendingFocus: Long?,
    onPendingDone: () -> Unit,
    onFocus: (Programme?) -> Unit,
    onMove: (Programme) -> Unit,
    onPlay: () -> Unit,
    onReplay: (Programme, String) -> Unit,
    reminders: Set<String> = emptySet(),
    onRemind: (Programme) -> Unit = {},
) {
    val colors = YallTheme.colors
    var rowFocused by remember { mutableStateOf(false) }
    val windowStart = state.windowStart
    val windowEnd = windowStart + GuideTimeline.WINDOW_MILLIS
    Row(Modifier.height(ROW_HEIGHT).testTag("guide_channel_${channel.id}")) {
        Row(
            Modifier
                .width(CHANNEL_WIDTH)
                .fillMaxHeight()
                .background(if (rowFocused) colors.accentMuted else colors.surface, YallShapes.small)
                .padding(horizontal = YallSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelLogo(channel.name, channel.logoUrl, size = 40.dp)
            Spacer(Modifier.width(YallSpacing.xs))
            Text(
                channel.name,
                style = YallTheme.typography.label,
                color = if (rowFocused) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(CELL_GAP))
        Box(
            Modifier
                .width(timelineWidth)
                .fillMaxHeight()
                .onFocusChanged { rowFocused = it.hasFocus },
        ) {
            if (programmes == null) return@Box
            val visible = GuideTimeline.visible(programmes, windowStart)
            if (visible.isEmpty()) {
                ProgrammeCell(
                    title = stringResource(R.string.feature_guide_no_info),
                    time = null,
                    tone = CellTone.Empty,
                    progress = 0f,
                    requestFocus = false,
                    onPendingDone = onPendingDone,
                    onFocused = { onFocus(null) },
                    onKey = { true },
                    onClick = onPlay,
                    modifier = Modifier.fillMaxSize(),
                )
                return@Box
            }
            visible.forEach { programme ->
                key(programme.id) {
                    val start = maxOf(programme.startMillis, windowStart)
                    val end = minOf(programme.stopMillis, windowEnd)
                    // OK on a finished programme replays it when the channel keeps an archive; otherwise it tunes the channel.
                    val replayable = programme.stopMillis <= state.now && Catchup.isAvailable(programme, channel.catchupDays, state.now)
                    val subtitle = "${channel.name} · ${dayLabel(state.now, dayIndex(state.now, programme.startMillis))} ${formatTimeRange(programme)}"
                    ProgrammeCell(
                        title = programme.title,
                        time = formatTime(programme.startMillis),
                        replay = replayable,
                        reminder = Reminder.keyOf(channel.id, programme.startMillis) in reminders,
                        tone = when {
                            programme.isOnAirAt(state.now) -> CellTone.OnAir
                            programme.stopMillis <= state.now -> CellTone.Past
                            else -> CellTone.Upcoming
                        },
                        progress = if (programme.isOnAirAt(state.now)) ((state.now - start).toFloat() / (end - start)).coerceIn(0f, 1f) else 0f,
                        requestFocus = pendingFocus == programme.id,
                        onPendingDone = onPendingDone,
                        onFocused = { onFocus(programme) },
                        onKey = { right ->
                            val target = if (right) GuideTimeline.next(programmes, programme) else GuideTimeline.previous(programmes, programme)
                            if (target != null) onMove(target)
                            true
                        },
                        onClick = when {
                            replayable -> ({ onReplay(programme, subtitle) })
                            // OK on an upcoming programme sets (or clears) a reminder.
                            programme.startMillis > state.now -> ({ onRemind(programme) })
                            else -> onPlay
                        },
                        modifier = Modifier
                            .offset(x = x(start))
                            .width(x(end) - x(start))
                            .fillMaxHeight()
                            .testTag("guide_programme_${programme.id}"),
                    )
                }
            }
        }
    }
}

private enum class CellTone { OnAir, Upcoming, Past, Empty }

/**
 * One programme. LEFT/RIGHT are handled by the grid ([onKey], true = right) so moving never
 * falls into another row; UP/DOWN use the normal focus search.
 */
@Composable
private fun ProgrammeCell(
    title: String,
    time: String?,
    tone: CellTone,
    /** Past programme that OK replays: marked with the replay icon, kept readable. */
    replay: Boolean = false,
    /** Upcoming programme with a reminder: marked with the bell. */
    reminder: Boolean = false,
    /** Elapsed part of the cell (on-air programme), drawn as a fill up to the current time. */
    progress: Float,
    requestFocus: Boolean,
    onPendingDone: () -> Unit,
    onFocused: () -> Unit,
    onKey: (right: Boolean) -> Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val c = YallTheme.colors
    val requester = remember { FocusRequester() }
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
            onPendingDone()
        }
    }
    val container = when (tone) {
        CellTone.OnAir -> c.accentMuted
        CellTone.Upcoming -> c.surfaceElevated
        CellTone.Past, CellTone.Empty -> c.surface
    }
    Surface(
        onClick = onClick,
        modifier = modifier
            .padding(end = CELL_INSET)
            .focusRequester(requester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .onPreviewKeyEvent { event ->
                val right = event.key == Key.DirectionRight
                if (!right && event.key != Key.DirectionLeft) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) onKey(right) else true
            },
        shape = ClickableSurfaceDefaults.shape(shape = YallShapes.small),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            contentColor = if ((tone == CellTone.Past && !replay) || tone == CellTone.Empty) c.textTertiary else c.textPrimary,
            focusedContainerColor = c.textPrimary,
            focusedContentColor = c.background,
            pressedContainerColor = c.textPrimary,
            pressedContentColor = c.background,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (progress > 0f) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(c.accent.copy(alpha = 0.22f)))
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp).background(c.accent))
            }
            Column(
                Modifier.fillMaxSize().padding(horizontal = YallSpacing.sm),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (replay) {
                        TvIcon(YallIcons.History, Modifier.size(16.dp))
                        Spacer(Modifier.width(YallSpacing.xxs))
                    }
                    if (reminder) {
                        TvIcon(YallIcons.Bell, Modifier.size(16.dp))
                        Spacer(Modifier.width(YallSpacing.xxs))
                    }
                    Text(title, style = YallTheme.typography.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (time != null) {
                    Text(time, style = YallTheme.typography.caption, maxLines = 1, color = androidx.tv.material3.LocalContentColor.current.copy(alpha = 0.7f))
                }
            }
        }
    }
}

@Composable
private fun GridPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = YallTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.height(CONTROL_HEIGHT),
        shape = ClickableSurfaceDefaults.shape(shape = YallShapes.pill),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = gridControlColors(),
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = YallSpacing.md), contentAlignment = Alignment.Center) {
            Text(label, style = YallTheme.typography.label, maxLines = 1)
        }
    }
}

@Composable
private fun GridIconButton(@DrawableRes icon: Int, rotation: Float, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .padding(start = YallSpacing.xxs)
            .size(CONTROL_HEIGHT)
            .semantics { contentDescription = label },
        shape = ClickableSurfaceDefaults.shape(shape = YallShapes.pill),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = gridControlColors(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            TvIcon(icon, Modifier.size(20.dp).rotate(rotation))
        }
    }
}

@Composable
private fun gridControlColors() = YallTheme.colors.let { c ->
    ClickableSurfaceDefaults.colors(
        containerColor = c.surfaceElevated,
        contentColor = c.textSecondary,
        focusedContainerColor = c.textPrimary,
        focusedContentColor = c.background,
        pressedContainerColor = c.textPrimary,
        pressedContentColor = c.background,
    )
}

/** Day offset (0 = today) of the day containing [time]. */
private fun dayIndex(now: Long, time: Long): Int = dayIndexOf(now, time)

private val CHANNEL_WIDTH = 188.dp
private val CELL_GAP = 6.dp
private val CELL_INSET = 4.dp
private val ROW_HEIGHT = 58.dp
private val ROW_GAP = 6.dp
private val RULER_HEIGHT = 24.dp
private val DETAIL_HEIGHT = 88.dp
private val CONTROL_HEIGHT = 40.dp
private const val DAY_MILLIS = 24L * 60 * 60 * 1000

