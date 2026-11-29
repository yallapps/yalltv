package com.yallapps.yalltv.feature.settings

import app.cash.turbine.test
import com.yallapps.yalltv.core.testing.FakeUserPreferencesRepository
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.domain.model.StorageUsage
import com.yallapps.yalltv.domain.repository.StorageRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StorageViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeStorage : StorageRepository {
        var usage = StorageUsage(library = 10, images = 20, downloads = 30, temporary = 40, free = 1_000)
        override suspend fun usage() = usage
        override suspend fun clearImages() {
            usage = usage.copy(images = 0)
        }
        override suspend fun clearTemporary() {
            usage = usage.copy(temporary = 0)
        }
    }

    @Test
    fun `shows usage, clears caches and toggles the memory saver`() = runTest {
        val prefs = FakeUserPreferencesRepository()
        val viewModel = StorageViewModel(FakeStorage(), prefs)

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.usage == null) state = awaitItem()
            assertEquals(100L, state.usage!!.total)

            viewModel.clearImages()
            while (state.usage!!.images != 0L || state.busy) state = awaitItem()
            viewModel.clearTemporary()
            while (state.usage!!.temporary != 0L || state.busy) state = awaitItem()
            assertEquals(40L, state.usage!!.total)

            viewModel.setMemorySaver(true)
            while (!state.memorySaver) state = awaitItem()
            assertTrue(state.memorySaver)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
