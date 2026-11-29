package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.dao.ManagedCategoryRow
import com.yallapps.yalltv.core.database.dao.PersonalizationDao
import com.yallapps.yalltv.core.database.entity.ProfileSettingsEntity
import com.yallapps.yalltv.domain.model.AspectPreference
import com.yallapps.yalltv.domain.model.CatalogueKind
import com.yallapps.yalltv.domain.model.ManagedCategory
import com.yallapps.yalltv.domain.model.ProfilePreferences
import com.yallapps.yalltv.domain.model.StartScreen
import com.yallapps.yalltv.domain.repository.PersonalizationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.yallapps.yalltv.domain.repository.SourceSyncManager
import javax.inject.Inject
import javax.inject.Provider

class OfflinePersonalizationRepository @Inject constructor(
    private val dao: PersonalizationDao,
    private val transaction: TransactionRunner,
    /** Lazy to keep construction acyclic; null in tests that do not import. */
    private val syncManager: Provider<SourceSyncManager>? = null,
) : PersonalizationRepository {

    override fun observePreferences(): Flow<ProfilePreferences> = dao.observeSettings().map { it?.toDomain() ?: ProfilePreferences() }

    override suspend fun updatePreferences(transform: (ProfilePreferences) -> ProfilePreferences) = transaction {
        val updated = transform(dao.observeSettings().first()?.toDomain() ?: ProfilePreferences())
        val languages = ProfilePreferences.LANGUAGES
        dao.upsertSettings(
            ProfileSettingsEntity(
                profileId = dao.activeProfileId(),
                audioLanguage = updated.audioLanguage?.takeIf { it in languages },
                subtitleLanguage = updated.subtitleLanguage?.takeIf { it in languages },
                subtitlesEnabled = updated.subtitlesEnabled,
                aspect = updated.aspect.name,
                startScreen = updated.startScreen.name,
            ),
        )
    }

    override fun observeCategories(kind: CatalogueKind): Flow<List<ManagedCategory>> =
        dao.observeCategories(kind.storedType).map { rows -> rows.map(ManagedCategoryRow::toDomain) }

    override suspend fun setCategoryHidden(categoryId: Long, hidden: Boolean) {
        dao.setHidden(categoryId, hidden)
        // A category every profile hid was not imported: showing it again reloads its source.
        if (!hidden) dao.categoryLoad(categoryId)?.takeIf { !it.loaded }?.let { syncManager?.get()?.refresh(it.sourceId) }
    }

    override suspend fun moveCategory(kind: CatalogueKind, categoryId: Long, delta: Int) = transaction {
        val ids = dao.orderedCategoryIds(kind.storedType).toMutableList()
        val from = ids.indexOf(categoryId)
        if (from < 0) return@transaction
        val to = (from + delta).coerceIn(0, ids.lastIndex)
        if (to == from) return@transaction
        ids.add(to, ids.removeAt(from))
        dao.saveOrder(ids)
    }

    override suspend fun resetCategories(kind: CatalogueKind) = dao.resetCategories(kind.storedType)
}

private fun ManagedCategoryRow.toDomain() = ManagedCategory(id, sourceName, name, hidden, loaded)

private fun ProfileSettingsEntity.toDomain() = ProfilePreferences(
    audioLanguage = audioLanguage,
    subtitleLanguage = subtitleLanguage,
    subtitlesEnabled = subtitlesEnabled,
    aspect = AspectPreference.entries.firstOrNull { it.name == aspect } ?: AspectPreference.FIT,
    startScreen = StartScreen.entries.firstOrNull { it.name == startScreen } ?: StartScreen.HOME,
)
