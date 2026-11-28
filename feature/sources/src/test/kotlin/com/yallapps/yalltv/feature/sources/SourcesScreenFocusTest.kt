package com.yallapps.yalltv.feature.sources

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import com.yallapps.yalltv.core.designsystem.theme.YallTvTheme
import com.yallapps.yalltv.core.testing.syntheticSource
import com.yallapps.yalltv.domain.model.ImportReport
import com.yallapps.yalltv.domain.model.ImportStage
import com.yallapps.yalltv.domain.model.ImportState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Refresh turns into Cancel while importing: focus must stay on that button, not fall to the top bar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w960dp-h540dp-television")
class SourcesScreenFocusTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun refreshKeepsFocusWhileImportRunsAndEnds() {
        var importState by mutableStateOf<ImportState>(ImportState.Idle)
        val refreshed = mutableListOf<Long>()
        val cancelled = mutableListOf<Long>()
        compose.setContent {
            YallTvTheme {
                SourcesScreen(
                    state = SourcesUiState(loading = false, items = listOf(SourceItem(syntheticSource(7), importState))),
                    isTv = true,
                    onAddSource = {},
                    onRefresh = { refreshed += it },
                    onCancelImport = { cancelled += it },
                    onDelete = {},
                    onOpenGuide = {},
                    onOpenDiagnostics = {},
                )
            }
        }
        val button = compose.onNodeWithTag("source_refresh")
        button.requestFocus().assertIsFocused().assertTextContains("Refresh", substring = true)

        button.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(7L), refreshed)
        importState = ImportState.Running(ImportStage.DOWNLOADING, processedEntries = 10, bytesRead = 0, totalBytes = null)
        compose.waitForIdle()
        button.assertIsFocused().assertTextContains("Stop import", substring = true)

        button.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(7L), cancelled)
        importState = ImportState.Succeeded(ImportReport(liveChannels = 3, vodEntries = 0, categories = 1, duplicates = 0, invalidEntries = 0, warnings = 0, durationMillis = 10))
        compose.waitForIdle()
        button.assertIsFocused().assertTextContains("Refresh", substring = true)
    }
}
