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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
}
