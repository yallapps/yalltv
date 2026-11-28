package com.yallapps.yalltv.feature.sources

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.component.tv.tvSafePadding
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.SourceDiagnostics
import com.yallapps.yalltv.domain.model.StreamCheckState
import com.yallapps.yalltv.domain.model.StreamProblem
import com.yallapps.yalltv.domain.repository.DiagnosticsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.yallapps.yalltv.domain.model.SubscriptionInfo
import com.yallapps.yalltv.domain.model.SubscriptionResult
import com.yallapps.yalltv.core.designsystem.component.ActionStyle

data class DiagnosticsUiState(
    val loading: Boolean = true,
    val diagnostics: SourceDiagnostics? = null,
    val check: StreamCheckState = StreamCheckState.Idle,
    val subscription: SubscriptionState = SubscriptionState.Idle,
)

sealed interface SubscriptionState {
    data object Idle : SubscriptionState
    data object Loading : SubscriptionState
    data class Done(val result: SubscriptionResult) : SubscriptionState
}

@HiltViewModel
class SourceDiagnosticsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: DiagnosticsRepository,
) : ViewModel() {

    private val sourceId = savedStateHandle.toRoute<SourceDiagnosticsRoute>().sourceId
    private val check = MutableStateFlow<StreamCheckState>(StreamCheckState.Idle)
    private val subscription = MutableStateFlow<SubscriptionState>(SubscriptionState.Idle)
    private var job: Job? = null

    val uiState: StateFlow<DiagnosticsUiState> = combine(repository.observe(sourceId), check, subscription) { diagnostics, check, subscription ->
        DiagnosticsUiState(loading = false, diagnostics = diagnostics, check = check, subscription = subscription)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiagnosticsUiState())

    fun checkStreams() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            check.value = StreamCheckState.Running(0, 0)
            val result = repository.checkStreams(sourceId, SAMPLE_SIZE) { done, total -> check.value = StreamCheckState.Running(done, total) }
            check.value = StreamCheckState.Done(result)
        }
    }

    fun checkSubscription() {
        if (subscription.value == SubscriptionState.Loading) return
        subscription.value = SubscriptionState.Loading
        viewModelScope.launch { subscription.value = SubscriptionState.Done(repository.subscription(sourceId)) }
    }

    private companion object {
        const val SAMPLE_SIZE = 20
    }
}

@Composable
internal fun SourceDiagnosticsScreen(state: DiagnosticsUiState, isTv: Boolean, onCheck: () -> Unit, onCheckSubscription: () -> Unit) {
    val padding = if (isTv) Modifier.tvSafePadding() else Modifier.padding(YallSpacing.md)
    val diagnostics = state.diagnostics
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(padding).testTag("diagnostics_screen")) {
        ScreenHeader(stringResource(R.string.diagnostics_title), subtitle = stringResource(R.string.diagnostics_subtitle))
        Spacer(Modifier.height(YallSpacing.lg))
        if (diagnostics == null) {
            Text(stringResource(R.string.guide_settings_missing_message), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
            return@Column
        }
        Column(Modifier.widthIn(max = 880.dp), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
            SectionLabel(stringResource(R.string.diagnostics_last_import))
            val report = diagnostics.lastReport
            Text(
                if (report == null) stringResource(R.string.diagnostics_no_report) else stringResource(R.string.import_done, report.summary()),
                style = YallTheme.typography.body,
                color = YallTheme.colors.textSecondary,
            )

            SectionLabel(stringResource(R.string.subscription_title))
            when (val sub = state.subscription) {
                SubscriptionState.Idle -> Text(stringResource(R.string.subscription_help), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
                SubscriptionState.Loading -> Text(stringResource(R.string.subscription_loading), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
                is SubscriptionState.Done -> when (val result = sub.result) {
                    SubscriptionResult.NotAvailable -> Text(stringResource(R.string.subscription_not_available), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
                    SubscriptionResult.Failed -> Text(stringResource(R.string.subscription_failed), style = YallTheme.typography.body, color = YallTheme.colors.warning)
                    is SubscriptionResult.Info -> SubscriptionLines(result.info)
                }
            }
            AdaptiveButton(
                stringResource(R.string.subscription_check),
                onCheckSubscription,
                isTv,
                Modifier.testTag("diagnostics_subscription"),
                enabled = state.subscription != SubscriptionState.Loading,
                style = ActionStyle.Secondary,
            )

            SectionLabel(stringResource(R.string.diagnostics_content))
            Stat(stringResource(R.string.diagnostics_live), diagnostics.liveChannels)
            Stat(stringResource(R.string.diagnostics_without_logo), diagnostics.withoutLogo, warn = diagnostics.withoutLogo > 0)
            Stat(stringResource(R.string.diagnostics_without_guide), diagnostics.withoutGuide, warn = diagnostics.guideChannels > 0 && diagnostics.withoutGuide > 0)
            Stat(stringResource(R.string.diagnostics_without_category), diagnostics.withoutCategory, warn = diagnostics.withoutCategory > 0)
            Stat(stringResource(R.string.diagnostics_categories), diagnostics.liveCategories)
            Stat(stringResource(R.string.diagnostics_empty_categories), diagnostics.emptyCategories, warn = diagnostics.emptyCategories > 0)
            Stat(stringResource(R.string.diagnostics_movies), diagnostics.movies)
            Stat(stringResource(R.string.diagnostics_series), diagnostics.series)
            Stat(stringResource(R.string.diagnostics_episodes), diagnostics.episodes)
            Stat(stringResource(R.string.diagnostics_guide_channels), diagnostics.guideChannels)
            Stat(stringResource(R.string.diagnostics_programmes), diagnostics.programmes)

            SectionLabel(stringResource(R.string.diagnostics_streams))
            Text(stringResource(R.string.diagnostics_streams_help), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
            when (val check = state.check) {
                StreamCheckState.Idle -> Unit
                is StreamCheckState.Running -> {
                    Text(stringResource(R.string.diagnostics_checking, check.done, check.total), style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
                    if (check.total > 0) {
                        LinearProgressIndicator(progress = { check.done.toFloat() / check.total }, color = YallTheme.colors.accent, trackColor = YallTheme.colors.surfaceHighlight, modifier = Modifier.fillMaxWidth())
                    }
                }
                is StreamCheckState.Done -> {
                    val result = check.result
                    Text(
                        stringResource(R.string.diagnostics_check_result, result.working, result.checked),
                        style = YallTheme.typography.title,
                        color = if (result.failures.isEmpty()) YallTheme.colors.success else YallTheme.colors.warning,
                    )
                    if (result.skipped > 0) {
                        Text(pluralStringResource(R.plurals.diagnostics_skipped, result.skipped, result.skipped), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary)
                    }
                    StreamProblem.entries.filter { result.count(it) > 0 }.forEach { problem ->
                        Stat(problemLabel(problem), result.count(problem), warn = true)
                    }
                    result.failures.take(MAX_LISTED).forEach { failure ->
                        Text("• ${failure.channelName} — ${problemLabel(failure.problem)}", style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
                    }
                }
            }
            AdaptiveButton(
                stringResource(R.string.diagnostics_check),
                onCheck,
                isTv,
                Modifier.testTag("diagnostics_check"),
                enabled = state.check !is StreamCheckState.Running && diagnostics.liveChannels > 0,
                icon = YallIcons.Play,
            )
        }
    }
}

@Composable
private fun SubscriptionLines(info: SubscriptionInfo) {
    val active = info.status?.equals("active", ignoreCase = true)
    TextStat(
        stringResource(R.string.subscription_status),
        when (active) {
            true -> stringResource(R.string.subscription_status_active)
            false -> info.status.orEmpty()
            null -> stringResource(R.string.subscription_unknown)
        },
        warn = active == false,
    )
    TextStat(
        stringResource(R.string.subscription_expires),
        info.expiresAtEpochMillis?.let(::formatDate) ?: stringResource(R.string.subscription_never),
        warn = info.expiresAtEpochMillis?.let { it < System.currentTimeMillis() + WEEK_MILLIS } == true,
    )
    if (info.maxConnections != null) {
        TextStat(
            stringResource(R.string.subscription_connections),
            stringResource(R.string.subscription_connections_value, info.activeConnections ?: 0, info.maxConnections),
            warn = (info.activeConnections ?: 0) >= info.maxConnections,
        )
    }
    if (info.isTrial == true) TextStat(stringResource(R.string.subscription_trial), stringResource(R.string.subscription_yes))
}

@Composable
private fun TextStat(label: String, value: String, warn: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(YallTheme.colors.surfaceElevated, YallShapes.small)
            .padding(horizontal = YallSpacing.md, vertical = YallSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Text(value, style = YallTheme.typography.label, color = if (warn) YallTheme.colors.warning else YallTheme.colors.textSecondary)
    }
}

private const val WEEK_MILLIS = 7L * 24 * 60 * 60 * 1000

@Composable
private fun Stat(label: String, value: Int, warn: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(YallTheme.colors.surfaceElevated, YallShapes.small)
            .padding(horizontal = YallSpacing.md, vertical = YallSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Text(value.toString(), style = YallTheme.typography.label, color = if (warn) YallTheme.colors.warning else YallTheme.colors.textSecondary)
    }
}

@Composable
private fun problemLabel(problem: StreamProblem): String = stringResource(
    when (problem) {
        StreamProblem.UNREACHABLE -> R.string.diagnostics_problem_unreachable
        StreamProblem.TIMEOUT -> R.string.diagnostics_problem_timeout
        StreamProblem.ACCESS_DENIED -> R.string.diagnostics_problem_denied
        StreamProblem.NOT_FOUND -> R.string.diagnostics_problem_not_found
        StreamProblem.SERVER_ERROR -> R.string.diagnostics_problem_server
        StreamProblem.NOT_A_STREAM -> R.string.diagnostics_problem_not_stream
    },
)

private const val MAX_LISTED = 10
