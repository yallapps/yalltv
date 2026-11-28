package com.yallapps.yalltv.feature.series

import androidx.lifecycle.SavedStateHandle
import com.yallapps.yalltv.core.testing.FakeVodRepository
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.core.testing.syntheticEpisode
import com.yallapps.yalltv.core.testing.syntheticSeries
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.EpisodesLoadResult
import com.yallapps.yalltv.domain.model.ImportError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SeriesDetailsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val episodes = listOf(
        syntheticEpisode(11, seriesId = 5, season = 1, episode = 1),
        syntheticEpisode(12, seriesId = 5, season = 1, episode = 2),
        syntheticEpisode(21, seriesId = 5, season = 2, episode = 1),
    )

    private fun viewModel(vod: FakeVodRepository) = SeriesDetailsViewModel(SavedStateHandle(mapOf("seriesId" to 5L)), vod)

    @Test
    fun `groups episodes by season and continues with the started episode`() = runTest {
        val vod = FakeVodRepository(series = listOf(syntheticSeries(5)), episodes = episodes)
        vod.saveProgress(ContentType.EPISODE, 11, positionMillis = 3_000_000, durationMillis = 3_000_000) // finished
        vod.saveProgress(ContentType.EPISODE, 21, positionMillis = 120_000, durationMillis = 3_000_000) // started
        val viewModel = viewModel(vod)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val state = viewModel.uiState.first { !it.loading }
        assertEquals(listOf(1, 2), state.seasons)
        assertEquals(21L, state.continueWith?.id)
        assertEquals(2, state.selectedSeason) // opens on the season being watched
        assertEquals(listOf(21L), state.episodes.map { it.id })
        assertEquals(EpisodesStatus.Ready, state.status)

        viewModel.selectSeason(1)
        assertEquals(listOf(11L, 12L), viewModel.uiState.first { it.selectedSeason == 1 }.episodes.map { it.id })
        assertEquals(listOf(5L to false), vod.episodeLoads)
    }

    @Test
    fun `failed episode load can be retried with a forced reload`() = runTest {
        val vod = FakeVodRepository(series = listOf(syntheticSeries(5)))
        vod.episodesResult = EpisodesLoadResult.Failed(ImportError.NETWORK)
        val viewModel = viewModel(vod)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(EpisodesStatus.Failed(ImportError.NETWORK), viewModel.uiState.first { !it.loading }.status)

        vod.episodesResult = EpisodesLoadResult.Loaded
        vod.episodes.value = episodes
        viewModel.retry()
        val state = viewModel.uiState.first { it.status == EpisodesStatus.Ready }
        assertEquals(11L, state.continueWith?.id) // nothing started: first unwatched episode
        assertEquals(listOf(5L to false, 5L to true), vod.episodeLoads)
    }
}
