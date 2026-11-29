package com.yallapps.yalltv.feature.home

import app.cash.turbine.test
import com.yallapps.yalltv.core.testing.FakeLiveRepository
import com.yallapps.yalltv.core.testing.FakeProfileRepository
import com.yallapps.yalltv.core.testing.FakeSourceRepository
import com.yallapps.yalltv.core.testing.FakeVodRepository
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.core.testing.syntheticChannel
import com.yallapps.yalltv.core.testing.syntheticSource
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.core.testing.FakeUserPreferencesRepository
import com.yallapps.yalltv.core.testing.syntheticMovie
import com.yallapps.yalltv.core.testing.syntheticSeries
import com.yallapps.yalltv.domain.model.Genre
import com.yallapps.yalltv.domain.model.HomeLayout
import com.yallapps.yalltv.domain.model.HomeRow
import com.yallapps.yalltv.domain.model.VodCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `reports source count and recently watched channels`() = runTest {
        val sources = FakeSourceRepository()
        val live = FakeLiveRepository(listOf(syntheticChannel(1), syntheticChannel(2)))
        val vod = FakeVodRepository()
        val viewModel = HomeViewModel(sources, live, vod, FakeProfileRepository(), com.yallapps.yalltv.core.testing.FakeUserPreferencesRepository())

        viewModel.uiState.test {
            val first = awaitItem().let { if (it is HomeUiState.Loading) awaitItem() else it }
            assertEquals(HomeUiState.Ready(sourceCount = 0, profile = Profile(1, "", 0, isKid = false)), first)

            sources.sources.value = listOf(syntheticSource(1))
            assertEquals(1, (awaitItem() as HomeUiState.Ready).sourceCount)

            live.markWatched(2)
            assertEquals(listOf(2L), (awaitItem() as HomeUiState.Ready).recent.map { it.id })

            vod.saveProgress(ContentType.MOVIE, 7, positionMillis = 60_000, durationMillis = 600_000)
            assertEquals(listOf(ContentType.MOVIE to 7L), (awaitItem() as HomeUiState.Ready).continueWatching.map { it.type to it.contentId })
        }
    }

    @Test
    fun `fills discovery rows, featured titles and genre rows`() = runTest {
        val vod = FakeVodRepository(
            movies = listOf(
                syntheticMovie(1, categoryId = 10).copy(posterUrl = "p1", year = 2024, rating = 6.0),
                syntheticMovie(2, categoryId = 10).copy(posterUrl = "p2", year = 2019, rating = 9.0),
                syntheticMovie(3, categoryId = 20).copy(posterUrl = "p3", year = 2021, rating = 7.0),
            ),
            series = listOf(syntheticSeries(5).copy(posterUrl = "s5", rating = 8.0)),
        )
        vod.movieCategories.value = listOf(VodCategory(10, 1, "FR | ACTION", itemCount = 2), VodCategory(20, 1, "Netflix", itemCount = 1))
        val viewModel = HomeViewModel(FakeSourceRepository(), FakeLiveRepository(emptyList()), vod, FakeProfileRepository(), FakeUserPreferencesRepository())

        viewModel.uiState.test {
            var ready = awaitReady()
            while (ready.discovery.genres.isEmpty() || ready.discovery.featured.isEmpty()) ready = awaitReady()
            assertEquals(listOf(1L, 3L, 2L), ready.discovery.newMovies.map { it.id })
            assertEquals(listOf(2L, 3L, 1L), ready.discovery.topMovies.map { it.id })
            assertEquals(listOf(5L), ready.discovery.topSeries.map { it.id })
            // Alternates new, top and series picks without duplicates.
            assertEquals(listOf(false to 1L, false to 2L, true to 5L, false to 3L), ready.discovery.featured.map { it.isSeries to it.id })
            assertEquals(listOf(Genre.ACTION), ready.discovery.genres.map { it.genre })
            assertEquals(listOf(2L, 1L), ready.discovery.genres.single().titles.map { it.id })
        }
    }

    @Test
    fun `follows the profile's row layout`() = runTest {
        val prefs = FakeUserPreferencesRepository()
        val vod = FakeVodRepository(movies = listOf(syntheticMovie(1).copy(posterUrl = "p1", year = 2024, rating = 6.0)))
        val viewModel = HomeViewModel(FakeSourceRepository(), FakeLiveRepository(emptyList()), vod, FakeProfileRepository(), prefs)

        viewModel.uiState.test {
            assertEquals(HomeRow.entries, awaitReady().rows)

            prefs.setHomeLayout(1, HomeLayout().toggled(HomeRow.FEATURED).toggled(HomeRow.NEW_MOVIES).moved(HomeRow.BROWSE, -10))
            var ready = awaitReady()
            while (ready.rows.first() != HomeRow.BROWSE || ready.discovery.newMovies.isNotEmpty() || ready.discovery.featured.isNotEmpty()) {
                ready = awaitReady()
            }
            assertFalse(HomeRow.FEATURED in ready.rows)
            assertEquals(listOf(1L), ready.discovery.topMovies.map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun app.cash.turbine.ReceiveTurbine<HomeUiState>.awaitReady(): HomeUiState.Ready {
        var item = awaitItem()
        while (item !is HomeUiState.Ready) item = awaitItem()
        return item
    }
}
