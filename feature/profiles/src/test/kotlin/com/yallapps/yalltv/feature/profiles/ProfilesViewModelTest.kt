package com.yallapps.yalltv.feature.profiles

import androidx.lifecycle.SavedStateHandle
import com.yallapps.yalltv.core.testing.FakeParentalRepository
import com.yallapps.yalltv.core.testing.FakeProfileRepository
import com.yallapps.yalltv.core.testing.MainDispatcherRule
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.model.ProfileError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProfilesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProfileRepository(listOf(Profile(1, "", 0, false), Profile(2, "Kid", 1, true)))

    @Test
    fun `choosing a profile switches to it and closes the picker`() = runTest {
        val viewModel = ProfilesViewModel(repository, FakeParentalRepository())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(1L, viewModel.uiState.first { !it.loading }.activeId)

        viewModel.select(2)
        val state = viewModel.uiState.first { it.selected != null }
        assertEquals(2L, state.selected)
        assertEquals(2L, state.activeId)
    }

    @Test
    fun `new profile is validated then saved`() = runTest {
        val viewModel = EditProfileViewModel(SavedStateHandle(mapOf("profileId" to null)), repository)
        assertTrue(viewModel.uiState.first { !it.loading }.isNew)

        viewModel.save()
        assertEquals(ProfileError.NAME_REQUIRED, viewModel.uiState.first { it.error != null }.error)

        viewModel.onNameChange("Grand-père")
        viewModel.onKidChange(true)
        viewModel.save()
        assertTrue(viewModel.uiState.first { it.done }.done)
        assertEquals(Profile(3, "Grand-père", 2, isKid = true), repository.profiles.value.last())
    }

    @Test
    fun `existing profile can be edited and deleted`() = runTest {
        val viewModel = EditProfileViewModel(SavedStateHandle(mapOf("profileId" to 2L)), repository)
        val loaded = viewModel.uiState.first { !it.loading }
        assertFalse(loaded.isNew)
        assertEquals("Kid", loaded.name)
        assertTrue(loaded.canDelete)

        viewModel.delete()
        assertTrue(viewModel.uiState.first { it.done }.done)
        assertEquals(listOf(1L), repository.profiles.value.map { it.id })
    }
}
