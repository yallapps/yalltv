package com.yallapps.yalltv.feature.search

import androidx.lifecycle.SavedStateHandle
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.testing.FakeEpgRepository
import com.yallapps.yalltv.core.testing.FakeLiveRepository
import com.yallapps.yalltv.core.testing.FakeSourceRepository
import com.yallapps.yalltv.core.testing.FakeVodRepository
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.core.testing.syntheticChannel
import com.yallapps.yalltv.core.testing.syntheticMovie
import com.yallapps.yalltv.core.testing.syntheticSeries
import com.yallapps.yalltv.core.testing.syntheticSource
import com.yallapps.yalltv.domain.model.Programme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class SearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `one query searches channels, movies, series and upcoming programmes`() = runTest {
        val epg = FakeEpgRepository().apply {
            schedules.value = mapOf(
                1L to listOf(
                    Programme(1, "Movie night live", null, null, null, startMillis = 500, stopMillis = 2_000),
                    Programme(2, "Movie of yesterday", null, null, null, startMillis = 0, stopMillis = 900), // already over
                ),
            )
        }
        val viewModel = SearchViewModel(
            savedStateHandle = SavedStateHandle(),
            liveRepository = FakeLiveRepository(listOf(syntheticChannel(1))),
            vodRepository = FakeVodRepository(movies = listOf(syntheticMovie(3)), series = listOf(syntheticSeries(4))),
            epgRepository = epg,
            sourceRepository = FakeSourceRepository(listOf(syntheticSource(1))),
            clock = Clock { 1_000 },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onQueryChange("m")
        advanceTimeBy(500)
        assertNull(viewModel.uiState.value.results) // too short

        viewModel.onQueryChange("movie")
        advanceTimeBy(500)
        val results = viewModel.uiState.first { it.results != null }.results!!
        assertEquals(listOf(3L), results.movies.map { it.id })
        assertEquals(emptyList<Long>(), results.series.map { it.id })
        assertEquals(listOf(1L), results.programmes.map { it.programme.id })

        viewModel.onQueryChange("series")
        advanceTimeBy(500)
        assertEquals(listOf(4L), viewModel.uiState.first { it.results?.query == "series" }.results!!.series.map { it.id })
    }
}
