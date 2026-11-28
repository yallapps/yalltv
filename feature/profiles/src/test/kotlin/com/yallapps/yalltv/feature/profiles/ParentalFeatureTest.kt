package com.yallapps.yalltv.feature.profiles

import com.yallapps.yalltv.core.testing.FakeParentalRepository
import com.yallapps.yalltv.core.testing.FakeProfileRepository
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.domain.model.Profile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ParentalFeatureTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val kid = Profile(2, "Kid", 1, isKid = true)
    private val adult = Profile(1, "", 0, isKid = false)

    @Test
    fun `leaving a kids profile needs the PIN`() = runTest {
        val parental = FakeParentalRepository(pin = "4821").apply { lockSession() }
        val profiles = FakeProfileRepository(listOf(adult, kid)).apply { activeId.value = 2 }
        val viewModel = ProfilesViewModel(profiles, parental)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertTrue(viewModel.uiState.first { !it.loading }.manageLocked)

        viewModel.select(1)
        assertEquals(1L, viewModel.uiState.first { it.pinFor != null }.pinFor?.profileId)
        assertEquals(2L, profiles.activeId.value)

        viewModel.submitPin("0000")
        assertEquals(4, viewModel.uiState.first { it.pinFor?.attemptsLeft != null }.pinFor?.attemptsLeft)

        viewModel.submitPin("4821")
        val state = viewModel.uiState.first { it.selected != null }
        assertNull(state.pinFor)
        assertEquals(1L, profiles.activeId.value)
    }

    @Test
    fun `entering a kids profile locks parental controls again`() = runTest {
        val parental = FakeParentalRepository(pin = "4821").apply { verify("4821") }
        val viewModel = ProfilesViewModel(FakeProfileRepository(listOf(adult, kid)), parental)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.loading }

        viewModel.select(2)
        viewModel.uiState.first { it.selected == 2L }
        assertFalse(parental.unlocked.value)
    }

    @Test
    fun `new PIN must be confirmed`() = runTest {
        val parental = FakeParentalRepository()
        val viewModel = ParentalViewModel(parental)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertTrue(viewModel.uiState.first { !it.loading }.editable)

        viewModel.startChangePin()
        viewModel.onPinEntered("1357")
        viewModel.onPinEntered("1358")
        assertEquals(PinStep.Confirm("1357", mismatch = true), viewModel.uiState.first { it.pinStep is PinStep.Confirm && (it.pinStep as PinStep.Confirm).mismatch }.pinStep)
        viewModel.onPinEntered("1357")
        val state = viewModel.uiState.first { it.settings.pinSet }
        assertNull(state.pinStep)

        // Locked again: changes are refused until the PIN is entered.
        parental.lockSession()
        viewModel.setHideAdult(true)
        assertFalse(parental.hideAdult.value)
        viewModel.startUnlock()
        viewModel.onPinEntered("1357")
        viewModel.setHideAdult(true)
        assertTrue(parental.hideAdult.value)
    }
}
