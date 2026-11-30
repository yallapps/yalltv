package com.yallapps.yalltv.core.testing

import com.yallapps.yalltv.domain.model.AddSourceRequest
import com.yallapps.yalltv.domain.model.AddSourceResult
import com.yallapps.yalltv.domain.model.Source
import com.yallapps.yalltv.domain.model.SourceCredentials
import com.yallapps.yalltv.domain.model.UserPreferences
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** In-memory fakes for unit tests. Synthetic data only. */
class FakeSourceRepository(initial: List<Source> = emptyList()) : SourceRepository {
    val sources = MutableStateFlow(initial)
    val addRequests = mutableListOf<AddSourceRequest>()
    var nextAddResult: AddSourceResult? = null

    override fun observeSources(): Flow<List<Source>> = sources
    override suspend fun count(): Int = sources.value.size
    override suspend fun add(request: AddSourceRequest): AddSourceResult {
        addRequests += request
        nextAddResult?.let { return it }
        val id = (sources.value.maxOfOrNull { it.id } ?: 0) + 1
        sources.update { it + syntheticSource(id, request.name) }
        return AddSourceResult.Added(id)
    }
    override suspend fun delete(sourceId: Long) = sources.update { list -> list.filterNot { it.id == sourceId } }
    override suspend fun deleteAll() = sources.update { emptyList() }
}

class FakeUserPreferencesRepository(initial: UserPreferences = UserPreferences()) : UserPreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferences: Flow<UserPreferences> = state
    override suspend fun setReduceMotion(enabled: Boolean) = state.update { it.copy(reduceMotion = enabled) }
    override suspend fun setThemeMode(mode: com.yallapps.yalltv.domain.model.ThemeMode) = state.update { it.copy(themeMode = mode) }
    override suspend fun setAccent(accent: com.yallapps.yalltv.domain.model.AccentColor) = state.update { it.copy(accent = accent) }
    override suspend fun setTextSize(size: com.yallapps.yalltv.domain.model.TextSize) = state.update { it.copy(textSize = size) }
    override suspend fun setSimpleMode(profileId: Long, enabled: Boolean) = state.update {
        it.copy(simpleModeProfiles = if (enabled) it.simpleModeProfiles + profileId else it.simpleModeProfiles - profileId)
    }
    override suspend fun setLivePause(buffer: com.yallapps.yalltv.domain.model.LivePauseBuffer) = state.update { it.copy(livePause = buffer) }
    override suspend fun setHomeLayout(profileId: Long, layout: com.yallapps.yalltv.domain.model.HomeLayout) =
        state.update { it.copy(homeLayouts = it.homeLayouts + (profileId to layout)) }
    override suspend fun setDns(provider: com.yallapps.yalltv.domain.model.DnsProvider) = state.update { it.copy(dns = provider) }
    override suspend fun setMemorySaver(enabled: Boolean) = state.update { it.copy(memorySaver = enabled) }
    override suspend fun setPhoneRemote(enabled: Boolean) = state.update { it.copy(phoneRemote = enabled) }
    override suspend fun setExtraGuide(sourceId: Long, location: String?) = state.update {
        it.copy(extraGuides = if (location == null) it.extraGuides - sourceId else it.extraGuides + (sourceId to location))
    }
    override suspend fun clear() = state.update { UserPreferences() }
}

class FakeCredentialRepository : CredentialRepository {
    val entries = mutableMapOf<String, SourceCredentials>()
    override suspend fun store(ref: String, credentials: SourceCredentials) { entries[ref] = credentials }
    override suspend fun get(ref: String): SourceCredentials? = entries[ref]
    override suspend fun remove(ref: String) { entries.remove(ref) }
    override suspend fun clear() = entries.clear()
}

fun syntheticSource(id: Long, name: String = "Test source $id") = Source(
    id = id,
    name = name,
    type = com.yallapps.yalltv.domain.model.SourceType.M3U_URL,
    location = "https://example.invalid/playlist-$id.m3u",
    credentialRef = null,
    createdAtEpochMillis = 1_700_000_000_000L + id,
)
