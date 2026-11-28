package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.dao.PersonalizationDao
import com.yallapps.yalltv.core.database.dao.ProfileDao
import com.yallapps.yalltv.core.database.entity.DEFAULT_PROFILE_ID
import com.yallapps.yalltv.core.database.entity.ProfileEntity
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.model.ProfileEditResult
import com.yallapps.yalltv.domain.model.ProfileError
import com.yallapps.yalltv.domain.model.ProfileRules
import com.yallapps.yalltv.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

class OfflineProfileRepository @Inject constructor(
    private val profileDao: ProfileDao,
    private val personalizationDao: PersonalizationDao,
    private val transaction: TransactionRunner,
    private val clock: Clock,
) : ProfileRepository {

    override fun observeProfiles(): Flow<List<Profile>> = profileDao.observeProfiles()
        .onStart { ensureDefault() }
        .filter { it.isNotEmpty() }
        .map { rows -> rows.map(ProfileEntity::toDomain) }

    override fun observeActive(): Flow<Profile> = combine(observeProfiles(), profileDao.observeActiveId()) { profiles, activeId ->
        // A dangling session (profile deleted elsewhere) falls back to the first profile.
        profiles.firstOrNull { it.id == activeId } ?: profiles.first()
    }.distinctUntilChanged()

    override suspend fun create(name: String, isKid: Boolean, colorIndex: Int): ProfileEditResult {
        val (valid, error) = ProfileRules.validateName(name)
        if (error != null) return ProfileEditResult.Invalid(error)
        return transaction {
            ensureDefault()
            if (profileDao.count() >= Profile.MAX_PROFILES) return@transaction ProfileEditResult.Invalid(ProfileError.TOO_MANY_PROFILES)
            val id = profileDao.insert(
                ProfileEntity(
                    name = valid!!,
                    colorIndex = colorIndex.mod(Profile.COLOR_COUNT),
                    isKid = isKid,
                    position = profileDao.nextPosition(),
                    createdAt = clock.nowEpochMillis(),
                ),
            )
            ProfileEditResult.Saved(id)
        }
    }

    override suspend fun update(profileId: Long, name: String, isKid: Boolean, colorIndex: Int): ProfileEditResult {
        val (valid, error) = ProfileRules.validateName(name)
        if (error != null) return ProfileEditResult.Invalid(error)
        profileDao.profile(profileId) ?: return ProfileEditResult.Invalid(ProfileError.NOT_FOUND)
        profileDao.update(profileId, valid!!, colorIndex.mod(Profile.COLOR_COUNT), isKid)
        return ProfileEditResult.Saved(profileId)
    }

    override suspend fun delete(profileId: Long): ProfileError? = transaction {
        val profiles = profileDao.profiles()
        if (profiles.none { it.id == profileId }) return@transaction ProfileError.NOT_FOUND
        if (profiles.size <= 1) return@transaction ProfileError.LAST_PROFILE
        if (profileDao.activeId() == profileId) profileDao.setActive(profiles.first { it.id != profileId }.id)
        profileDao.deleteFavorites(profileId)
        profileDao.deleteRecents(profileId)
        profileDao.deleteProgress(profileId)
        personalizationDao.deleteCategoryPrefs(profileId)
        personalizationDao.deleteSettings(profileId)
        profileDao.delete(profileId)
        null
    }

    override suspend fun switchTo(profileId: Long) {
        if (profileDao.profile(profileId) != null) profileDao.setActive(profileId)
    }

    /** The default profile owns data written before profiles existed (and on fresh installs). */
    private suspend fun ensureDefault() {
        if (profileDao.count() == 0) {
            profileDao.insert(ProfileEntity(id = DEFAULT_PROFILE_ID, name = "", colorIndex = 0, isKid = false, position = 0, createdAt = clock.nowEpochMillis()))
        }
    }
}

private fun ProfileEntity.toDomain() = Profile(id = id, name = name, colorIndex = colorIndex, isKid = isKid)
