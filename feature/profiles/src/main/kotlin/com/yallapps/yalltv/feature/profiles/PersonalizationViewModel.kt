package com.yallapps.yalltv.feature.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.CatalogueKind
import com.yallapps.yalltv.domain.model.HomeLayout
import com.yallapps.yalltv.domain.model.HomeRow
import com.yallapps.yalltv.domain.model.ManagedCategory
import com.yallapps.yalltv.domain.model.ProfilePreferences
import com.yallapps.yalltv.domain.repository.PersonalizationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.yallapps.yalltv.domain.repository.ProfileRepository
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.first

data class PersonalizationUiState(
    val loading: Boolean = true,
    val preferences: ProfilePreferences = ProfilePreferences(),
    val kind: CatalogueKind = CatalogueKind.LIVE,
    val categories: List<ManagedCategory> = emptyList(),
    val simpleMode: Boolean = false,
    val homeLayout: HomeLayout = HomeLayout(),
)

/** Settings of the active profile: start screen, player defaults, category layout. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PersonalizationViewModel @Inject constructor(
    private val repository: PersonalizationRepository,
    private val profiles: ProfileRepository,
    private val userPreferences: UserPreferencesRepository,
) : ViewModel() {

    private val kind = MutableStateFlow(CatalogueKind.LIVE)

    val uiState: StateFlow<PersonalizationUiState> = combine(
        repository.observePreferences(),
        kind,
        kind.flatMapLatest { repository.observeCategories(it) },
        combine(profiles.observeActive(), userPreferences.preferences) { profile, prefs ->
            (profile.id in prefs.simpleModeProfiles) to prefs.homeLayout(profile.id)
        },
    ) { preferences, kind, categories, (simpleMode, homeLayout) ->
        PersonalizationUiState(loading = false, preferences = preferences, kind = kind, categories = categories, simpleMode = simpleMode, homeLayout = homeLayout)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonalizationUiState())

    fun update(transform: (ProfilePreferences) -> ProfilePreferences) {
        viewModelScope.launch { repository.updatePreferences(transform) }
    }

    fun setSimpleMode(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setSimpleMode(profiles.observeActive().first().id, enabled) }
    }

    fun toggleHomeRow(row: HomeRow) = editHomeLayout { it.toggled(row) }

    fun moveHomeRow(row: HomeRow, delta: Int) = editHomeLayout { it.moved(row, delta) }

    fun resetHomeRows() = editHomeLayout { HomeLayout() }

    private fun editHomeLayout(transform: (HomeLayout) -> HomeLayout) {
        viewModelScope.launch {
            val profileId = profiles.observeActive().first().id
            val current = userPreferences.preferences.first().homeLayout(profileId)
            userPreferences.setHomeLayout(profileId, transform(current))
        }
    }

    fun selectKind(value: CatalogueKind) {
        kind.value = value
    }

    fun setHidden(categoryId: Long, hidden: Boolean) {
        viewModelScope.launch { repository.setCategoryHidden(categoryId, hidden) }
    }

    fun move(categoryId: Long, delta: Int) {
        viewModelScope.launch { repository.moveCategory(kind.value, categoryId, delta) }
    }

    fun reset() {
        viewModelScope.launch { repository.resetCategories(kind.value) }
    }
}
