package com.yallapps.yalltv.feature.sources

import androidx.lifecycle.SavedStateHandle
import com.yallapps.yalltv.core.testing.FakeEpgRepository
import com.yallapps.yalltv.core.testing.FakeSourceRepository
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.core.testing.syntheticSource
import com.yallapps.yalltv.domain.model.EpgOverrideError
import com.yallapps.yalltv.domain.model.EpgSyncState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SourceGuideViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val epg = FakeEpgRepository()
    // Created inside each test, after the rule installed the test Main dispatcher.
    private val viewModel by lazy {
        SourceGuideViewModel(SavedStateHandle(mapOf("sourceId" to 1L)), FakeSourceRepository(listOf(syntheticSource(1))), epg)
    }

    @Test
    fun `custom guide link is validated before being saved`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(1L, viewModel.uiState.first { !it.loading }.source?.id)

        viewModel.saveUrl() // empty
        assertEquals(EpgOverrideError.INVALID_URL, viewModel.uiState.first { it.error != null }.error)

        viewModel.onUrlChange("  ftp-like value ")
        assertNull(viewModel.uiState.value.error) // typing clears the error
        viewModel.saveUrl()
        assertEquals(EpgOverrideError.INVALID_URL, viewModel.uiState.first { it.error != null }.error)
        assertEquals(emptyMap<Long, String?>(), epg.customGuides)

        viewModel.onUrlChange("https://example.invalid/guide.xml.gz")
        viewModel.saveUrl()
        val saved = viewModel.uiState.first { !it.saving && it.url.isEmpty() }
        assertNull(saved.error)
        assertEquals(mapOf(1L to "https://example.invalid/guide.xml.gz"), epg.customGuides)
    }

    @Test
    fun `file, automatic guide and refresh go to the repository`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.onFilePicked("content://synthetic/guide.xml")
        assertEquals("content://synthetic/guide.xml", epg.customGuides[1L])
        viewModel.useAutomatic()
        assertEquals(mapOf(1L to null), epg.customGuides)
        viewModel.refresh()
        assertEquals(listOf(1L), epg.refreshed)

        epg.states.value = mapOf(1L to EpgSyncState.Running)
        assertEquals(EpgSyncState.Running, viewModel.uiState.first { it.sync == EpgSyncState.Running }.sync)
    }
}
