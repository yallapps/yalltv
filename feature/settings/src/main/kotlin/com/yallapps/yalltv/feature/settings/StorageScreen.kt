package com.yallapps.yalltv.feature.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.component.ActionStyle
import com.yallapps.yalltv.core.designsystem.component.AdaptiveButton
import com.yallapps.yalltv.core.designsystem.component.AdaptiveToggleRow
import com.yallapps.yalltv.core.designsystem.component.LoadingIndicator
import com.yallapps.yalltv.core.designsystem.component.ScreenHeader
import com.yallapps.yalltv.core.designsystem.component.SectionLabel
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.StorageUsage
import com.yallapps.yalltv.domain.repository.StorageRepository
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
data object StorageRoute

data class StorageUiState(
    val usage: StorageUsage? = null,
    val memorySaver: Boolean = false,
    val busy: Boolean = false,
    val tier: com.yallapps.yalltv.domain.repository.DeviceTier = com.yallapps.yalltv.domain.repository.DeviceTier.STANDARD,
)

@HiltViewModel
class StorageViewModel @Inject constructor(
    private val storage: StorageRepository,
    private val preferences: UserPreferencesRepository,
    device: com.yallapps.yalltv.domain.repository.DeviceCapabilities? = null,
) : ViewModel() {

    private val tier = device?.tier ?: com.yallapps.yalltv.domain.repository.DeviceTier.STANDARD

    private val usage = MutableStateFlow<StorageUsage?>(null)
    private val busy = MutableStateFlow(false)

    val uiState: StateFlow<StorageUiState> = combine(usage, preferences.preferences, busy) { usage, prefs, busy ->
        StorageUiState(usage, prefs.memorySaver, busy, tier)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageUiState())

    init {
        refresh()
    }

    fun clearImages() = perform { storage.clearImages() }

    fun clearTemporary() = perform { storage.clearTemporary() }

    fun setMemorySaver(enabled: Boolean) {
        viewModelScope.launch { preferences.setMemorySaver(enabled) }
    }

    private fun refresh() {
        viewModelScope.launch { usage.value = storage.usage() }
    }

    private fun perform(action: suspend () -> Unit) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            try {
                action()
                usage.value = storage.usage()
            } finally {
                busy.value = false
            }
        }
    }
}

fun NavGraphBuilder.storageScreen(formFactor: FormFactor) {
    composable<StorageRoute> {
        val viewModel: StorageViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        StorageScreen(state, formFactor == FormFactor.TV, viewModel)
    }
}

/** Space used by the app, cache clean-up and the memory-saving mode. */
@Composable
internal fun StorageScreen(state: StorageUiState, isTv: Boolean, viewModel: StorageViewModel) {
    val padding = if (isTv) Modifier.padding(horizontal = 48.dp, vertical = 27.dp) else Modifier.padding(YallSpacing.md)
    LazyColumn(
        Modifier.fillMaxSize().then(padding).testTag("storage_screen"),
        verticalArrangement = Arrangement.spacedBy(YallSpacing.sm),
        contentPadding = PaddingValues(bottom = YallSpacing.xl),
    ) {
        item { ScreenHeader(stringResource(R.string.storage_title), subtitle = stringResource(R.string.storage_subtitle)) }
        item { SectionLabel(stringResource(R.string.storage_section_space)) }
        val usage = state.usage
        if (usage == null) {
            item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) { LoadingIndicator() } }
        } else {
            item { UsageRow(stringResource(R.string.storage_library), usage.library, "storage_library") }
            item { UsageRow(stringResource(R.string.storage_images), usage.images, "storage_images") }
            item { UsageRow(stringResource(R.string.storage_downloads), usage.downloads, "storage_downloads") }
            item { UsageRow(stringResource(R.string.storage_temporary), usage.temporary, "storage_temporary") }
            item { UsageRow(stringResource(R.string.storage_free), usage.free, "storage_free", emphasized = true) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalArrangement = Arrangement.spacedBy(YallSpacing.sm)) {
                    AdaptiveButton(
                        stringResource(R.string.storage_clear_images),
                        viewModel::clearImages,
                        isTv,
                        Modifier.testTag("storage_clear_images"),
                        style = ActionStyle.Secondary,
                        enabled = !state.busy && usage.images > 0,
                        icon = YallIcons.Delete,
                    )
                    AdaptiveButton(
                        stringResource(R.string.storage_clear_temporary),
                        viewModel::clearTemporary,
                        isTv,
                        Modifier.testTag("storage_clear_temporary"),
                        style = ActionStyle.Secondary,
                        enabled = !state.busy && usage.temporary > 0,
                        icon = YallIcons.Delete,
                    )
                }
            }
            item { Text(stringResource(R.string.storage_downloads_hint), style = YallTheme.typography.caption, color = YallTheme.colors.textTertiary) }
        }
        item { SectionLabel(stringResource(R.string.storage_section_memory)) }
        item {
            Text(
                stringResource(
                    when (state.tier) {
                        com.yallapps.yalltv.domain.repository.DeviceTier.MODEST -> R.string.storage_device_modest
                        com.yallapps.yalltv.domain.repository.DeviceTier.STANDARD -> R.string.storage_device_standard
                        com.yallapps.yalltv.domain.repository.DeviceTier.POWERFUL -> R.string.storage_device_powerful
                    },
                ),
                style = YallTheme.typography.body,
                color = YallTheme.colors.textSecondary,
                modifier = Modifier.widthIn(max = 720.dp).testTag("storage_device_tier"),
            )
        }
        item {
            AdaptiveToggleRow(
                title = stringResource(R.string.storage_memory_saver),
                subtitle = stringResource(R.string.storage_memory_saver_help),
                checked = state.memorySaver,
                onCheckedChange = viewModel::setMemorySaver,
                isTv = isTv,
                modifier = Modifier.testTag("storage_memory_saver"),
            )
        }
    }
}

@Composable
private fun UsageRow(label: String, bytes: Long, tag: String, emphasized: Boolean = false) {
    val context = LocalContext.current
    Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = YallTheme.typography.body, color = YallTheme.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(
            Formatter.formatShortFileSize(context, bytes),
            style = if (emphasized) YallTheme.typography.title else YallTheme.typography.body,
            color = YallTheme.colors.textPrimary,
        )
    }
}
