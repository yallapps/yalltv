package com.yallapps.yalltv.feature.series

import androidx.lifecycle.SavedStateHandle
import com.yallapps.yalltv.core.testing.FakeDownloadRepository
import com.yallapps.yalltv.core.testing.FakeVodRepository
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.core.testing.syntheticEpisode
import com.yallapps.yalltv.core.testing.syntheticSeries
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.DownloadStatus
import com.yallapps.yalltv.domain.model.EpisodesLoadResult
import com.yallapps.yalltv.domain.model.ImportError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    private fun viewModel(vod: FakeVodRepository, downloads: FakeDownloadRepository = FakeDownloadRepository()) =
        SeriesDetailsViewModel(SavedStateHandle(mapOf("seriesId" to 5L)), vod, downloads)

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

    @Test
    fun `season download queues every episode of the selected season, then deletes them once complete`() = runTest {
        val vod = FakeVodRepository(series = listOf(syntheticSeries(5)), episodes = episodes)
        val downloads = FakeDownloadRepository()
        val viewModel = viewModel(vod, downloads)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.selectSeason(1)
        assertEquals(SeasonDownload.None, viewModel.uiState.first { it.selectedSeason == 1 && it.episodes.isNotEmpty() }.seasonDownload)

        viewModel.onSeasonDownload()
        val queued = viewModel.uiState.first { it.downloads.size == 2 }
        assertEquals(setOf(11L, 12L), downloads.downloads.value.map { it.contentId }.toSet()) // season 2 untouched
        assertEquals(SeasonDownload.Partial(completed = 0, total = 2), queued.seasonDownload)
        assertTrue(downloads.downloads.value.all { it.type == ContentType.EPISODE })
        assertEquals("Series 5 · S01E01", downloads.downloads.value.first { it.contentId == 11L }.subtitle)

        downloads.set(ContentType.EPISODE, 11, DownloadStatus.COMPLETED)
        downloads.set(ContentType.EPISODE, 12, DownloadStatus.COMPLETED)
        assertEquals(SeasonDownload.Completed, viewModel.uiState.first { it.seasonDownload == SeasonDownload.Completed }.seasonDownload)

        viewModel.onSeasonDownload()
        viewModel.uiState.first { it.downloads.isEmpty() }
        assertEquals(emptyList<Long>(), downloads.downloads.value.map { it.contentId })
    }

    @Test
    fun `episode download toggles pause and reports episodes that cannot be downloaded`() = runTest {
        val vod = FakeVodRepository(series = listOf(syntheticSeries(5)), episodes = episodes)
        val downloads = FakeDownloadRepository().apply { unavailable += 12L }
        val viewModel = viewModel(vod, downloads)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.selectSeason(1)
        val ready = viewModel.uiState.first { it.selectedSeason == 1 && it.episodes.size == 2 }

        viewModel.onEpisodeDownload(ready.episodes[0])
        assertEquals(DownloadStatus.QUEUED, viewModel.uiState.first { 11L in it.downloads }.downloads.getValue(11L).status)
        viewModel.onEpisodeDownload(ready.episodes[0])
        assertEquals(DownloadStatus.PAUSED, viewModel.uiState.first { it.downloads[11L]?.status == DownloadStatus.PAUSED }.downloads.getValue(11L).status)

        viewModel.onEpisodeDownload(ready.episodes[1])
        assertEquals(setOf(12L), viewModel.uiState.first { it.downloadFailed.isNotEmpty() }.downloadFailed)
    }
}
