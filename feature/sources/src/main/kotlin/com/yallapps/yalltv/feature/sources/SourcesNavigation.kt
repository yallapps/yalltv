package com.yallapps.yalltv.feature.sources

import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.yallapps.yalltv.core.common.FormFactor
import kotlinx.serialization.Serializable

@Serializable
data object SourcesRoute

@Serializable
data object AddSourceRoute

@Serializable
data object SendFromPhoneRoute

@Serializable
data class SourceGuideRoute(val sourceId: Long)

@Serializable
data class SourceDiagnosticsRoute(val sourceId: Long)

fun NavGraphBuilder.sourcesScreens(
    formFactor: FormFactor,
    onAddSource: () -> Unit,
    onSourceAdded: () -> Unit,
    onSendFromPhone: () -> Unit,
    onOpenGuide: (sourceId: Long) -> Unit,
    onOpenDiagnostics: (sourceId: Long) -> Unit,
) {
    val isTv = formFactor == FormFactor.TV
    composable<SourcesRoute> {
        val viewModel: SourcesViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SourcesScreen(
            state = state,
            isTv = isTv,
            onAddSource = onAddSource,
            onRefresh = viewModel::refresh,
            onCancelImport = viewModel::cancelImport,
            onDelete = viewModel::delete,
            onOpenGuide = onOpenGuide,
            onOpenDiagnostics = onOpenDiagnostics,
        )
    }
    composable<SourceDiagnosticsRoute> {
        val viewModel: SourceDiagnosticsViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SourceDiagnosticsScreen(state, isTv, onCheck = viewModel::checkStreams, onCheckSubscription = viewModel::checkSubscription)
    }
    composable<SourceGuideRoute> {
        val viewModel: SourceGuideViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SourceGuideScreen(
            state = state,
            isTv = isTv,
            onUrlChange = viewModel::onUrlChange,
            onSaveUrl = viewModel::saveUrl,
            onFilePicked = viewModel::onFilePicked,
            onUseAutomatic = viewModel::useAutomatic,
            onRefresh = viewModel::refresh,
            onExtraUrlChange = viewModel::onExtraUrlChange,
            onSaveExtra = viewModel::saveExtra,
            onRemoveExtra = viewModel::removeExtra,
        )
    }
    composable<AddSourceRoute> {
        val viewModel: AddSourceViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        AddSourceScreen(
            state = state,
            isTv = isTv,
            onFormChange = viewModel::updateForm,
            onFilePicked = viewModel::onFilePicked,
            onSubmit = viewModel::submit,
            onAdded = onSourceAdded,
            onSendFromPhone = onSendFromPhone,
        )
    }
    composable<SendFromPhoneRoute> {
        val viewModel: SendFromPhoneViewModel = hiltViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SendFromPhoneScreen(state = state, isTv = isTv, onRetry = viewModel::start, onAdded = onSourceAdded)
    }
}
