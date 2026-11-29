package com.yallapps.yalltv.feature.live

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.ChannelFilterCodec
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.Programme
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.GuideMappingRepository
import com.yallapps.yalltv.domain.model.GuideChannel
import com.yallapps.yalltv.domain.repository.LiveRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.yallapps.yalltv.domain.model.Reminder
import com.yallapps.yalltv.domain.repository.ReminderRepository

data class GuideMappingUiState(val query: String, val candidates: List<GuideChannel>, val current: String?)

data class GuideUiState(
    val loading: Boolean = true,
    val hasSources: Boolean = false,
    /** True when at least one source has a guide (stored or being downloaded). */
    val hasGuide: Boolean = false,
    val guideLoading: Boolean = false,
    val categories: List<LiveCategory> = emptyList(),
    val filter: ChannelFilter = ChannelFilter.All,
    val channel: LiveChannel? = null,
    val dayOffset: Int = 0,
    val schedule: List<Programme> = emptyList(),
    val now: Long = 0,
    /** TV grid: start of the visible time window (a local half hour). */
    val windowStart: Long = 0,
)

/**
 * Programme guide: channel list on one side, the selected channel's schedule for a local day on
 * the other. Times come from XMLTV with their own offsets and are shown in the device timezone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GuideViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val liveRepository: LiveRepository,
    private val epgRepository: EpgRepository,
    private val mappingRepository: GuideMappingRepository,
    sourceRepository: SourceRepository,
    clock: Clock,
    private val reminderRepository: ReminderRepository,
) : ViewModel() {

    /** Keys of the programmes with a reminder (bell in the guide). */
    val reminderKeys: StateFlow<Set<String>> = reminderRepository.reminders
        .map { list -> list.mapTo(mutableSetOf()) { it.key } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleReminder(channel: LiveChannel, programme: Programme) {
        if (programme.startMillis <= System.currentTimeMillis()) return
        viewModelScope.launch { reminderRepository.toggle(Reminder(channel.id, channel.name, programme.title, programme.startMillis)) }
    }

    private val ticker = minuteTicker(clock).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
    private val filter = savedStateHandle.getStateFlow(KEY_FILTER, ChannelFilterCodec.encode(ChannelFilter.All))
        .map { ChannelFilterCodec.decode(it) }
    private val channelId = savedStateHandle.getStateFlow<Long?>(KEY_CHANNEL, null)
    private val dayOffset = savedStateHandle.getStateFlow(KEY_DAY, 0)

    /** TV grid window; null follows the current half hour. */
    private val savedWindow = savedStateHandle.getStateFlow<Long?>(KEY_WINDOW, null)
    private val windowStart: Flow<Long> = combine(savedWindow, ticker) { saved, now ->
        saved?.coerceIn(GuideTimeline.bounds(now)) ?: GuideTimeline.floorSlot(now)
    }.distinctUntilChanged()

    val channels: Flow<PagingData<LiveChannel>> = filter.flatMapLatest { liveRepository.pagedChannels(it) }.cachedIn(viewModelScope)

    private val channel: Flow<LiveChannel?> = channelId.flatMapLatest { id -> if (id == null) flowOf(null) else liveRepository.observeChannel(id) }

    /** Today's schedule only needs a new query when the day changes, not on every tick. */
    private val schedule: Flow<List<Programme>> = combine(channelId, dayOffset, ticker.map { localDayStart(it, 0) }.distinctUntilChanged()) { id, offset, today ->
        Triple(id, offset, today)
    }.flatMapLatest { (id, offset, today) ->
        if (id == null) {
            flowOf(emptyList())
        } else {
            val start = localDayStart(today, offset)
            epgRepository.observeSchedule(id, start, localDayStart(today, offset + 1))
        }
    }

    val uiState: StateFlow<GuideUiState> = combine(
        combine(sourceRepository.observeSources(), epgRepository.observeStates(), liveRepository.observeCategories()) { sources, states, categories ->
            Triple(sources, states, categories)
        },
        combine(filter, channel, dayOffset, windowStart) { filter, channel, day, window -> Selection(filter, channel, day, window) },
        schedule,
        ticker,
    ) { (sources, states, categories), (filter, channel, day, window), schedule, now ->
        GuideUiState(
            loading = false,
            hasSources = sources.isNotEmpty(),
            hasGuide = sources.any { it.epgSyncedAtEpochMillis != null } || states.values.any { it is EpgSyncState.Running || it is EpgSyncState.Succeeded },
            guideLoading = states.values.any { it is EpgSyncState.Running },
            categories = categories,
            filter = filter,
            channel = channel,
            dayOffset = day,
            schedule = schedule,
            now = now,
            windowStart = window,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GuideUiState())

    /** TV grid row: the channel's programmes around the visible window, chronological. */
    fun gridRow(channelId: Long): Flow<List<Programme>> = windowStart.flatMapLatest { start ->
        epgRepository.observeSchedule(channelId, start - GuideTimeline.MARGIN_MILLIS, start + GuideTimeline.WINDOW_MILLIS + GuideTimeline.MARGIN_MILLIS)
    }.distinctUntilChanged()

    private val mappingOpen = MutableStateFlow(false)
    private val mappingQuery = MutableStateFlow("")

    /** Manual guide-channel choice for the selected channel (null when the dialog is closed). */
    val mapping: StateFlow<GuideMappingUiState?> = combine(mappingOpen, mappingQuery, channelId) { open, query, id -> Triple(open, query, id) }
        .flatMapLatest { (open, query, id) ->
            if (!open || id == null) {
                flowOf(null)
            } else {
                combine(mappingRepository.observeGuideChannels(id, query, MAPPING_LIMIT), mappingRepository.observeMapping(id)) { candidates, current ->
                    GuideMappingUiState(query, candidates, current)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun openMapping() {
        mappingQuery.value = uiState.value.channel?.name.orEmpty()
        mappingOpen.value = true
    }

    fun closeMapping() {
        mappingOpen.value = false
    }

    fun onMappingQuery(value: String) {
        mappingQuery.value = value.take(60)
    }

    /** [epgChannelId] null = automatic matching. */
    fun chooseMapping(epgChannelId: String?) {
        val id = savedStateHandle.get<Long?>(KEY_CHANNEL) ?: return
        viewModelScope.launch { mappingRepository.setMapping(id, epgChannelId) }
        mappingOpen.value = false
    }

    fun selectFilter(filter: ChannelFilter) {
        savedStateHandle[KEY_FILTER] = ChannelFilterCodec.encode(filter)
    }

    fun selectChannel(channelId: Long) {
        if (savedStateHandle.get<Long?>(KEY_CHANNEL) != channelId) savedStateHandle[KEY_CHANNEL] = channelId
    }

    /** [offset] 0 = today; negative = past days, offered for channels with replay. */
    fun selectDay(offset: Int) {
        savedStateHandle[KEY_DAY] = offset.coerceIn(MIN_DAY_OFFSET, MAX_DAY_OFFSET)
    }

    /** TV grid: shows the window starting at [start] (on a half hour, clamped to the stored guide). */
    fun moveWindow(start: Long) {
        val now = uiState.value.now.takeIf { it > 0 } ?: return
        savedStateHandle[KEY_WINDOW] = GuideTimeline.floorSlot(start).coerceIn(GuideTimeline.bounds(now))
    }

    /** TV grid: back to the current half hour, following the clock again. */
    fun windowToNow() {
        savedStateHandle[KEY_WINDOW] = null
    }

    companion object {
        /** Today plus the next 7 days (the stored guide window). */
        const val MAX_DAY_OFFSET = 7

        /** Past days kept in the guide for replay (catch-up). */
        const val MIN_DAY_OFFSET = -com.yallapps.yalltv.domain.model.Catchup.MAX_DAYS
        private const val MAPPING_LIMIT = 50
        private const val KEY_FILTER = "filter"
        private const val KEY_CHANNEL = "channel"
        private const val KEY_DAY = "day"
        private const val KEY_WINDOW = "window"
    }
}

private data class Selection(val filter: ChannelFilter, val channel: LiveChannel?, val day: Int, val window: Long)
