package com.yallapps.yalltv.feature.settings

import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.core.testing.FakeCredentialRepository
import com.yallapps.yalltv.core.testing.FakeSourceRepository
import com.yallapps.yalltv.core.testing.FakeUserPreferencesRepository
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.core.testing.syntheticSource
import com.yallapps.yalltv.domain.model.SourceCredentials
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.usecase.ClearLocalDataUseCase
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val buildInfo = AppBuildInfo(versionName = "0.1.0", versionCode = 1, buildType = "debug", isDebug = true)
    private val preferences = FakeUserPreferencesRepository()
    private val sources = FakeSourceRepository(listOf(syntheticSource(1)))
    private val credentials = FakeCredentialRepository()

    private fun viewModel(credentialRepository: CredentialRepository = credentials) = SettingsViewModel(
        userPreferencesRepository = preferences,
        clearLocalData = ClearLocalDataUseCase(credentialRepository, sources, preferences),
        buildInfo = buildInfo,
    )

    @Test
    fun `exposes version and preferences`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        val state = vm.uiState.value
        assertEquals("0.1.0", state.versionName)
        assertEquals(1, state.versionCode)
        assertEquals(false, state.reduceMotion)
    }

    @Test
    fun `toggling reduce motion persists the preference`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.setReduceMotion(true)

        assertTrue(preferences.preferences.first().reduceMotion)
        assertTrue(vm.uiState.value.reduceMotion)
    }

    @Test
    fun `clearing local data wipes everything and reports success`() = runTest {
        credentials.store("ref", SourceCredentials("synthetic", "synthetic"))
        preferences.setReduceMotion(true)
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.clearAllLocalData()

        assertEquals(ClearDataStatus.Done, vm.uiState.value.clearDataStatus)
        assertEquals(0, sources.count())
        assertTrue(credentials.entries.isEmpty())
        assertEquals(false, vm.uiState.value.reduceMotion)

        vm.acknowledgeClearDataStatus()
        assertEquals(ClearDataStatus.Idle, vm.uiState.value.clearDataStatus)
    }

    @Test
    fun `failure while clearing is reported`() = runTest {
        val failing = mockk<CredentialRepository> { coEvery { clear() } throws IllegalStateException("synthetic") }
        val vm = viewModel(failing)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.clearAllLocalData()

        assertEquals(ClearDataStatus.Failed, vm.uiState.value.clearDataStatus)
    }
}
