package com.yallapps.yalltv.core.testing

import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.model.ProfileEditResult
import com.yallapps.yalltv.domain.model.ProfileError
import com.yallapps.yalltv.domain.model.ProfileRules
import com.yallapps.yalltv.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/** In-memory profiles for ViewModel tests; starts with the unnamed default profile. */
class FakeProfileRepository(initial: List<Profile> = listOf(Profile(1, "", 0, isKid = false))) : ProfileRepository {
    val profiles = MutableStateFlow(initial)
    val activeId = MutableStateFlow(initial.first().id)
    private var nextId = (initial.maxOf { it.id }) + 1

    override fun observeProfiles(): Flow<List<Profile>> = profiles
    override fun observeActive(): Flow<Profile> = combine(profiles, activeId) { list, id -> list.firstOrNull { it.id == id } ?: list.first() }

    override suspend fun create(name: String, isKid: Boolean, colorIndex: Int): ProfileEditResult {
        val (valid, error) = ProfileRules.validateName(name)
        if (error != null) return ProfileEditResult.Invalid(error)
        if (profiles.value.size >= Profile.MAX_PROFILES) return ProfileEditResult.Invalid(ProfileError.TOO_MANY_PROFILES)
        val id = nextId++
        profiles.update { it + Profile(id, valid!!, colorIndex, isKid) }
        return ProfileEditResult.Saved(id)
    }

    override suspend fun update(profileId: Long, name: String, isKid: Boolean, colorIndex: Int): ProfileEditResult {
        val (valid, error) = ProfileRules.validateName(name)
        if (error != null) return ProfileEditResult.Invalid(error)
        if (profiles.value.none { it.id == profileId }) return ProfileEditResult.Invalid(ProfileError.NOT_FOUND)
        profiles.update { list -> list.map { if (it.id == profileId) Profile(profileId, valid!!, colorIndex, isKid) else it } }
        return ProfileEditResult.Saved(profileId)
    }

    override suspend fun delete(profileId: Long): ProfileError? {
        if (profiles.value.none { it.id == profileId }) return ProfileError.NOT_FOUND
        if (profiles.value.size <= 1) return ProfileError.LAST_PROFILE
        profiles.update { list -> list.filter { it.id != profileId } }
        if (activeId.value == profileId) activeId.value = profiles.value.first().id
        return null
    }

    override suspend fun switchTo(profileId: Long) {
        if (profiles.value.any { it.id == profileId }) activeId.value = profileId
    }
}
