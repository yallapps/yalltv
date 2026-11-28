package com.yallapps.yalltv.feature.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.CatalogueKind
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

data class PersonalizationUiState(
    val loading: Boolean = true,
    val preferences: ProfilePreferences = ProfilePreferences(),
    val kind: CatalogueKind = CatalogueKind.LIVE,
    val categories: List<ManagedCategory> = emptyList(),
)

/** Settings of the active profile: start screen, player defaults, category layout. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PersonalizationViewModel @Inject constructor(private val repository: PersonalizationRepository) : ViewModel() {

    private val kind = MutableStateFlow(CatalogueKind.LIVE)

    val uiState: StateFlow<PersonalizationUiState> = combine(
        repository.observePreferences(),
        kind,
        kind.flatMapLatest { repository.observeCategories(it) },
    ) { preferences, kind, categories ->
        PersonalizationUiState(loading = false, preferences = preferences, kind = kind, categories = categories)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonalizationUiState())

    fun update(transform: (ProfilePreferences) -> ProfilePreferences) {
        viewModelScope.launch { repository.updatePreferences(transform) }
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
