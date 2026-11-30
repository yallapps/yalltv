package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.datastore.UserPreferencesDataSource
import com.yallapps.yalltv.domain.model.AccentColor
import com.yallapps.yalltv.domain.model.DnsProvider
import com.yallapps.yalltv.domain.model.HomeLayout
import com.yallapps.yalltv.domain.model.LivePauseBuffer
import com.yallapps.yalltv.domain.model.TextSize
import com.yallapps.yalltv.domain.model.ThemeMode
import com.yallapps.yalltv.domain.model.UserPreferences
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class DataStoreUserPreferencesRepository @Inject constructor(
    private val dataSource: UserPreferencesDataSource,
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = dataSource.preferences
        .map { snapshot ->
            UserPreferences(
                reduceMotion = snapshot.reduceMotion,
                themeMode = ThemeMode.entries.firstOrNull { it.name == snapshot.themeMode } ?: ThemeMode.DARK,
                accent = AccentColor.entries.firstOrNull { it.name == snapshot.accent } ?: AccentColor.VIOLET,
                textSize = TextSize.entries.firstOrNull { it.name == snapshot.textSize } ?: TextSize.DEFAULT,
                simpleModeProfiles = snapshot.simpleModeProfiles.mapNotNull { it.toLongOrNull() }.toSet(),
                livePause = LivePauseBuffer.entries.firstOrNull { it.name == snapshot.livePause } ?: LivePauseBuffer.GB_1,
                homeLayouts = snapshot.homeLayouts.mapNotNull { entry ->
                    entry.substringBefore('|').toLongOrNull()?.let { it to HomeLayout.decode(entry.substringAfter('|')) }
                }.toMap(),
                phoneRemote = snapshot.phoneRemote,
                dns = DnsProvider.entries.firstOrNull { it.name == snapshot.dns } ?: DnsProvider.SYSTEM,
                memorySaver = snapshot.memorySaver,
                extraGuides = snapshot.extraGuides.mapNotNull { entry ->
                    entry.substringBefore('|').toLongOrNull()?.let { it to entry.substringAfter('|') }
                }.toMap(),
            )
        }
        .distinctUntilChanged()

    override suspend fun setReduceMotion(enabled: Boolean) = dataSource.setReduceMotion(enabled)

    override suspend fun setThemeMode(mode: ThemeMode) = dataSource.setThemeMode(mode.name)

    override suspend fun setAccent(accent: AccentColor) = dataSource.setAccent(accent.name)

    override suspend fun setTextSize(size: TextSize) = dataSource.setTextSize(size.name)

    override suspend fun setSimpleMode(profileId: Long, enabled: Boolean) = dataSource.setSimpleMode(profileId, enabled)

    override suspend fun setLivePause(buffer: LivePauseBuffer) = dataSource.setLivePause(buffer.name)

    override suspend fun setHomeLayout(profileId: Long, layout: HomeLayout) = dataSource.setHomeLayout(profileId, layout.encode())

    override suspend fun setDns(provider: DnsProvider) = dataSource.setDns(provider.name)

    override suspend fun setMemorySaver(enabled: Boolean) = dataSource.setMemorySaver(enabled)

    override suspend fun setExtraGuide(sourceId: Long, location: String?) = dataSource.setExtraGuide(sourceId, location)

    override suspend fun setPhoneRemote(enabled: Boolean) = dataSource.setPhoneRemote(enabled)

    override suspend fun clear() = dataSource.clear()
}
