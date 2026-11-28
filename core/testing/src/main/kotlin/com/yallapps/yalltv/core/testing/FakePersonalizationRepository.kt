package com.yallapps.yalltv.core.testing

import com.yallapps.yalltv.domain.model.CatalogueKind
import com.yallapps.yalltv.domain.model.ManagedCategory
import com.yallapps.yalltv.domain.model.ProfilePreferences
import com.yallapps.yalltv.domain.repository.PersonalizationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakePersonalizationRepository(initial: ProfilePreferences = ProfilePreferences()) : PersonalizationRepository {
    val preferences = MutableStateFlow(initial)
    val categories = MutableStateFlow<Map<CatalogueKind, List<ManagedCategory>>>(emptyMap())

    override fun observePreferences(): Flow<ProfilePreferences> = preferences
    override suspend fun updatePreferences(transform: (ProfilePreferences) -> ProfilePreferences) = preferences.update(transform)
    override fun observeCategories(kind: CatalogueKind): Flow<List<ManagedCategory>> = categories.map { it[kind].orEmpty() }

    override suspend fun setCategoryHidden(categoryId: Long, hidden: Boolean) = categories.update { map ->
        map.mapValues { (_, list) -> list.map { if (it.id == categoryId) it.copy(hidden = hidden) else it } }
    }

    override suspend fun moveCategory(kind: CatalogueKind, categoryId: Long, delta: Int) = categories.update { map ->
        val list = map[kind].orEmpty().toMutableList()
        val from = list.indexOfFirst { it.id == categoryId }
        if (from < 0) return@update map
        list.add((from + delta).coerceIn(0, list.lastIndex), list.removeAt(from))
        map + (kind to list)
    }

    override suspend fun resetCategories(kind: CatalogueKind) = categories.update { map ->
        map + (kind to map[kind].orEmpty().sortedBy { it.id }.map { it.copy(hidden = false) })
    }
}
