package com.yallapps.yalltv.feature.live

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import com.yallapps.yalltv.domain.model.Catchup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.yallapps.yalltv.domain.model.Reminder
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.ChannelLogo
import com.yallapps.yalltv.core.designsystem.component.EmptyState
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ProgressLine
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.tv.TvFocusCard
import com.yallapps.yalltv.core.designsystem.theme.TvLayout
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.Programme
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data object GuideRoute

/** Replay request from the guide: the channel, the programme and a "channel · time" subtitle. */
typealias GuideReplay = (channelId: Long, programme: Programme, subtitle: String) -> Unit

fun NavGraphBuilder.guideScreen(
    formFactor: FormFactor,
    onPlay: (channelId: Long, filter: ChannelFilter) -> Unit,
    onAddSource: () -> Unit,
    onManageGuides: () -> Unit,
    onReplay: GuideReplay = { _, _, _ -> },
) {
    composable<GuideRoute> {
        val viewModel: GuideViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val channels = viewModel.channels.collectAsLazyPagingItems()
        val mapping by viewModel.mapping.collectAsStateWithLifecycle()
        val reminders by viewModel.reminderKeys.collectAsStateWithLifecycle()
        // Android 13+: reminders post a notification, which needs the user's permission (asked on the first one).
        val context = LocalContext.current
        val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        val toggleReminder: (LiveChannel, Programme) -> Unit = { channel, programme ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && programme.startMillis > state.now &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
            viewModel.toggleReminder(channel, programme)
        }
        GuideScreen(
            state = state,
            channels = channels,
            isTv = formFactor == FormFactor.TV,
            onSelectFilter = viewModel::selectFilter,
            onSelectChannel = viewModel::selectChannel,
            onSelectDay = viewModel::selectDay,
            onPlay = { onPlay(it, state.filter) },
            onAddSource = onAddSource,
            onManageGuides = onManageGuides,
            onReplay = onReplay,
            mapping = mapping,
            mappingActions = GuideMappingActions(viewModel::openMapping, viewModel::closeMapping, viewModel::onMappingQuery, viewModel::chooseMapping),
            grid = GuideGridActions(viewModel::gridRow, viewModel::moveWindow, viewModel::windowToNow, reminders, toggleReminder),
        )
    }
}

internal class GuideMappingActions(
    val open: () -> Unit,
    val close: () -> Unit,
    val query: (String) -> Unit,
    val choose: (String?) -> Unit,
)

@Composable
internal fun GuideScreen(
    state: GuideUiState,
    channels: LazyPagingItems<LiveChannel>,
    isTv: Boolean,
    onSelectFilter: (ChannelFilter) -> Unit,
    onSelectChannel: (Long) -> Unit,
    onSelectDay: (Int) -> Unit,
    onPlay: (Long) -> Unit,
    onAddSource: () -> Unit,
    onManageGuides: () -> Unit,
    onReplay: GuideReplay = { _, _, _ -> },
    mapping: GuideMappingUiState? = null,
    mappingActions: GuideMappingActions? = null,
    grid: GuideGridActions? = null,
) {
    mapping?.let { state -> mappingActions?.let { GuideMappingDialog(state, isTv, it) } }
    val padding = if (isTv) {
        Modifier.padding(start = TvLayout.safeHorizontal, end = TvLayout.safeHorizontal, top = YallSpacing.xs)
    } else {
        Modifier.padding(YallSpacing.md)
    }
    // Select the first channel once the list is known, so the schedule pane is never blank.
    LaunchedEffect(channels.itemCount, state.channel == null) {
        if (state.channel == null && channels.itemCount > 0) channels.peek(0)?.let { onSelectChannel(it.id) }
    }
    Column(Modifier.fillMaxSize().then(padding)) {
        if (isTv && grid != null && !state.loading && state.hasSources) {
            GuideTvGrid(state, channels, grid, onSelectFilter, onSelectChannel, onPlay, onReplay, onManageGuides, mappingActions?.open, Modifier.fillMaxSize())
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenHeader(
                title = stringResource(R.string.feature_guide_title),
                subtitle = if (isTv) stringResource(R.string.feature_guide_tv_hint) else null,
                modifier = Modifier.weight(1f),
            )
            if (state.hasSources) {
                AdaptiveButton(stringResource(R.string.feature_guide_manage), onManageGuides, isTv, icon = YallIcons.Settings)
            }
        }
        Spacer(Modifier.height(if (isTv) YallSpacing.md else YallSpacing.sm))
        when {
            state.loading -> Centered { LoadingIndicator() }
            !state.hasSources -> Centered {
                EmptyState(
                    title = stringResource(R.string.feature_live_empty_title),
                    message = stringResource(R.string.feature_live_empty_message),
                    icon = YallIcons.Guide,
                    action = { AdaptiveButton(stringResource(R.string.feature_live_add_source), onAddSource, isTv, icon = YallIcons.Add) },
                )
            }
            else -> {
                FilterRow(state, isTv = false, onSelectFilter)
                Spacer(Modifier.height(YallSpacing.xs))
                ChannelStrip(state, channels, onSelectChannel)
                Spacer(Modifier.height(YallSpacing.sm))
                SchedulePane(state, isTv = false, onSelectDay, onPlay, onReplay, Modifier.weight(1f), mappingActions?.open, grid)
            }
        }
    }
}

@Composable
internal fun FilterRow(state: GuideUiState, isTv: Boolean, onSelect: (ChannelFilter) -> Unit) {
    val entries = filterEntries(state.categories).filter { it.filter != ChannelFilter.Recent }
    Pills(entries.map { it.label }, entries.indexOfFirst { it.filter == state.filter }, isTv) { onSelect(entries[it].filter) }
}

/** Day offset (0 = today, negative = past) of the local day containing [time]. */
internal fun dayIndexOf(now: Long, time: Long): Int =
    (GuideViewModel.MIN_DAY_OFFSET..GuideViewModel.MAX_DAY_OFFSET).firstOrNull { localDayStart(now, it + 1) > time } ?: GuideViewModel.MAX_DAY_OFFSET

@Composable
private fun Pills(labels: List<String>, selected: Int, isTv: Boolean, initialIndex: Int = 0, onSelect: (Int) -> Unit) {
    // Past days come first: open the strip on today rather than on the oldest day.
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (initialIndex - 1).coerceAtLeast(0))
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(YallSpacing.xs), contentPadding = PaddingValues(vertical = YallSpacing.xxs)) {
        items(labels.size) { index ->
            if (isTv) {
                TvFocusCard(onClick = { onSelect(index) }, shape = YallShapes.pill) {
                    Text(
                        labels[index],
                        style = YallTheme.typography.label,
                        color = if (index == selected) YallTheme.colors.accent else YallTheme.colors.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = YallSpacing.md, vertical = YallSpacing.xs),
                    )
                }
            } else {
                FilterChip(
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    label = { Text(labels[index], maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = YallTheme.colors.accentMuted,
                        selectedLabelColor = YallTheme.colors.accent,
                        labelColor = YallTheme.colors.textSecondary,
                    ),
                )
            }
        }
    }
}

/** Mobile: horizontal strip of channels; tap to show the schedule below. */
@Composable
private fun ChannelStrip(state: GuideUiState, channels: LazyPagingItems<LiveChannel>, onSelect: (Long) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), modifier = Modifier.testTag("guide_channels")) {
        items(count = channels.itemCount, key = channels.itemKey { it.id }) { index ->
            val channel = channels[index] ?: return@items
            val selected = channel.id == state.channel?.id
            Column(
                Modifier
                    .width(76.dp)
                    .background(if (selected) YallTheme.colors.accentMuted else YallTheme.colors.surfaceElevated, YallShapes.medium)
                    .clickable { onSelect(channel.id) }
                    .padding(YallSpacing.xs)
                    .testTag("guide_channel_${channel.id}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ChannelLogo(channel.name, channel.logoUrl, size = 44.dp)
                Text(
                    channel.name,
                    style = YallTheme.typography.caption,
                    color = if (selected) YallTheme.colors.accent else YallTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SchedulePane(
    state: GuideUiState,
    isTv: Boolean,
    onSelectDay: (Int) -> Unit,
    onPlay: (Long) -> Unit,
    onReplay: GuideReplay,
    modifier: Modifier,
    onChooseGuideChannel: (() -> Unit)?,
    grid: GuideGridActions? = null,
) {
    val channel = state.channel
    // Past days are only offered for channels with replay, as far back as the provider keeps it.
    val firstDay = -minOf(channel?.catchupDays ?: 0, -GuideViewModel.MIN_DAY_OFFSET)
    LaunchedEffect(channel?.id, firstDay) { if (state.dayOffset < firstDay) onSelectDay(0) }
    Column(modifier) {
        if (channel != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(channel.name, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary, maxLines = 1, modifier = Modifier.weight(1f))
                if (!isTv) AdaptiveButton(stringResource(R.string.feature_guide_watch), { onPlay(channel.id) }, isTv = false, icon = YallIcons.Play)
                if (onChooseGuideChannel != null && state.hasGuide) {
                    AdaptiveButton(
                        stringResource(R.string.feature_guide_map),
                        onChooseGuideChannel,
                        isTv,
                        Modifier.testTag("guide_map"),
                        style = ActionStyle.Secondary,
                    )
                }
            }
            Spacer(Modifier.height(YallSpacing.xs))
        }
        val days = (firstDay..GuideViewModel.MAX_DAY_OFFSET).toList()
        Pills(days.map { dayLabel(state.now, it) }, days.indexOf(state.dayOffset), isTv, initialIndex = days.indexOf(0)) { onSelectDay(days[it]) }
        Spacer(Modifier.height(YallSpacing.sm))
        when {
            channel == null -> Unit
            state.schedule.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    state.guideLoading -> LoadingIndicator(label = stringResource(R.string.feature_guide_loading))
                    !state.hasGuide -> EmptyState(stringResource(R.string.feature_guide_none_title), stringResource(R.string.feature_guide_none_message), icon = YallIcons.Guide)
                    else -> EmptyState(stringResource(R.string.feature_guide_empty_title), stringResource(R.string.feature_guide_empty_message), icon = YallIcons.Guide)
                }
            }
            else -> {
                val listState = rememberLazyListState()
                val onAirIndex = state.schedule.indexOfFirst { it.isOnAirAt(state.now) }
                LaunchedEffect(channel.id, state.dayOffset, onAirIndex >= 0) { if (onAirIndex > 0) listState.scrollToItem(onAirIndex) }
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(YallSpacing.xxs), modifier = Modifier.testTag("guide_schedule")) {
                    items(state.schedule, key = { it.id }) { programme ->
                        val replayable = Catchup.isAvailable(programme, channel.catchupDays, state.now)
                        val subtitle = "${channel.name} · ${dayLabel(state.now, dayIndexOf(state.now, programme.startMillis))} ${formatTimeRange(programme)}"
                        val upcoming = programme.startMillis > state.now
                        ProgrammeRow(
                            programme,
                            state.now,
                            onReplay = if (replayable) ({ onReplay(channel.id, programme, subtitle) }) else null,
                            reminded = Reminder.keyOf(channel.id, programme.startMillis) in grid?.reminders.orEmpty(),
                            onRemind = if (upcoming && grid != null) ({ grid.toggleReminder(channel, programme) }) else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgrammeRow(programme: Programme, now: Long, onReplay: (() -> Unit)?, reminded: Boolean = false, onRemind: (() -> Unit)? = null) {
    val onAir = programme.isOnAirAt(now)
    val past = programme.stopMillis <= now
    val replayLabel = stringResource(R.string.feature_guide_replay)
    val remindLabel = stringResource(if (reminded) R.string.feature_guide_reminder_set else R.string.feature_guide_remind)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (onAir) YallTheme.colors.accentMuted else YallTheme.colors.surfaceElevated, YallShapes.small)
            .then(
                when {
                    onReplay != null -> Modifier.clickable(onClickLabel = replayLabel, onClick = onReplay)
                    onRemind != null -> Modifier.clickable(onClickLabel = remindLabel, onClick = onRemind)
                    else -> Modifier
                },
            )
            .padding(horizontal = YallSpacing.md, vertical = YallSpacing.xs)
            .testTag("guide_programme_${programme.id}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatTimeRange(programme),
                style = YallTheme.typography.caption,
                color = if (onAir) YallTheme.colors.accent else YallTheme.colors.textTertiary,
                modifier = Modifier.width(132.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(programme.title, programme.subtitle).joinToString(" · "),
                    style = YallTheme.typography.label,
                    color = if (past) YallTheme.colors.textTertiary else YallTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onAir && !programme.description.isNullOrBlank()) {
                    Text(programme.description!!, style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (onReplay != null) {
                Spacer(Modifier.width(YallSpacing.xs))
                Icon(painterResource(YallIcons.History), contentDescription = replayLabel, tint = YallTheme.colors.accent, modifier = Modifier.size(20.dp))
            }
            if (onRemind != null) {
                Spacer(Modifier.width(YallSpacing.xs))
                Icon(
                    painterResource(YallIcons.Bell),
                    contentDescription = remindLabel,
                    tint = if (reminded) YallTheme.colors.accent else YallTheme.colors.textTertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (onAir) {
            Spacer(Modifier.height(YallSpacing.xxs))
            ProgressLine(programme.progressAt(now))
        }
    }
}

@Composable
internal fun dayLabel(now: Long, offset: Int): String = when (offset) {
    -1 -> stringResource(R.string.feature_guide_yesterday)
    0 -> stringResource(R.string.feature_guide_today)
    1 -> stringResource(R.string.feature_guide_tomorrow)
    else -> {
        val locale = Locale.getDefault()
        SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEd"), locale).format(Date(localDayStart(now, offset)))
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
