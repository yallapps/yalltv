package com.yallapps.yalltv.domain.usecase

import com.yallapps.yalltv.core.testing.FakeSourceRepository
import com.yallapps.yalltv.core.testing.FakeUserPreferencesRepository
import com.yallapps.yalltv.core.testing.syntheticSource
import com.yallapps.yalltv.domain.repository.CredentialRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClearLocalDataUseCaseTest {

    @Test
    fun `clears credentials, sources and preferences`() = runTest {
        val credentials = mockk<CredentialRepository>(relaxed = true)
        val sources = FakeSourceRepository(listOf(syntheticSource(1)))
        val preferences = FakeUserPreferencesRepository().apply { setReduceMotion(true) }

        ClearLocalDataUseCase(credentials, sources, preferences)()

        coVerify(exactly = 1) { credentials.clear() }
        assertEquals(0, sources.count())
        assertFalse(preferences.preferences.first().reduceMotion)
    }

    @Test
    fun `sources are kept when wiping credentials fails, so the user can retry`() = runTest {
        val credentials = mockk<CredentialRepository> { coEvery { clear() } throws IllegalStateException("keystore") }
        val sources = FakeSourceRepository(listOf(syntheticSource(1)))

        val result = runCatching { ClearLocalDataUseCase(credentials, sources, FakeUserPreferencesRepository())() }

        assertTrue(result.isFailure)
        assertEquals(1, sources.count())
    }
}
