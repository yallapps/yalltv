package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.data.sync.DefaultEpgSyncManager
import com.yallapps.yalltv.core.data.sync.LocalFileAccess
import com.yallapps.yalltv.core.database.dao.EpgDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.entity.ProgrammeEntity
import com.yallapps.yalltv.core.security.UrlValidation
import com.yallapps.yalltv.core.security.UrlValidator
import com.yallapps.yalltv.domain.model.EpgOverrideError
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.Programme
import com.yallapps.yalltv.domain.model.ProgrammeMatch
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class OfflineEpgRepository @Inject constructor(
    private val sync: DefaultEpgSyncManager,
    private val epgDao: EpgDao,
    private val sourceDao: SourceDao,
    private val localFileAccess: LocalFileAccess,
    /** Holds the additional guides; null in tests that do not exercise them. */
    private val userPreferences: UserPreferencesRepository? = null,
) : EpgRepository {

    override fun observeStates(): Flow<Map<Long, EpgSyncState>> = sync.observe()

    override fun refresh(sourceId: Long) = sync.refresh(sourceId)

    override suspend fun setCustomGuide(sourceId: Long, location: String?): EpgOverrideError? {
        val source = sourceDao.get(sourceId) ?: return null
        val value = location?.trim()?.ifEmpty { null }
        val normalized = when {
            value == null -> null
            value.startsWith("content://") -> value.also(localFileAccess::persistReadPermission)
            else -> when (val validation = UrlValidator.validate(value)) {
                is UrlValidation.Invalid -> return if (validation.reason == UrlValidation.Reason.UNSUPPORTED_SCHEME) {
                    EpgOverrideError.UNSUPPORTED_URL
                } else {
                    EpgOverrideError.INVALID_URL
                }
                is UrlValidation.Valid -> validation.url
            }
        }
        val previous = source.epgUrlOverride
        epgDao.setOverride(sourceId, normalized)
        if (previous != null && previous != normalized && previous.startsWith("content://")) {
            localFileAccess.releaseReadPermission(previous)
        }
        sync.refresh(sourceId)
        return null
    }

    override suspend fun setExtraGuide(sourceId: Long, location: String?): EpgOverrideError? {
        sourceDao.get(sourceId) ?: return null
        val value = location?.trim()?.ifEmpty { null }
        val normalized = when (val validation = value?.let(UrlValidator::validate)) {
            null -> null
            is UrlValidation.Invalid -> return if (validation.reason == UrlValidation.Reason.UNSUPPORTED_SCHEME) {
                EpgOverrideError.UNSUPPORTED_URL
            } else {
                EpgOverrideError.INVALID_URL
            }
            is UrlValidation.Valid -> validation.url
        }
        userPreferences?.setExtraGuide(sourceId, normalized)
        sync.refresh(sourceId)
        return null
    }

    override fun observeExtraGuides(): Flow<Map<Long, String>> =
        userPreferences?.preferences?.map { it.extraGuides } ?: flowOf(emptyMap())

    override fun observeSchedule(channelId: Long, fromMillis: Long, toMillis: Long): Flow<List<Programme>> =
        epgDao.observeSchedule(channelId, fromMillis, toMillis).map { rows -> rows.map(ProgrammeEntity::toDomain) }

    override fun search(query: String, nowMillis: Long, limit: Int): Flow<List<ProgrammeMatch>> {
        val pattern = containsPattern(query) ?: return flowOf(emptyList())
        return epgDao.searchProgrammes(pattern, nowMillis, limit).map { rows ->
            rows.map { ProgrammeMatch(it.channelId, it.channelName, Programme(it.id, it.title, it.subtitle, null, null, it.startAt, it.stopAt)) }
        }
    }
}

private fun ProgrammeEntity.toDomain() = Programme(id, title, subtitle, description, category, startAt, stopAt)
