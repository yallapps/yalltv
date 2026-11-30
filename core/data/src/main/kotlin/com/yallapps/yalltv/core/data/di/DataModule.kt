package com.yallapps.yalltv.core.data.di

import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.core.data.repository.DataStoreUserPreferencesRepository
import com.yallapps.yalltv.core.data.repository.DefaultPlaybackResolver
import com.yallapps.yalltv.core.data.repository.EncryptedCredentialRepository
import com.yallapps.yalltv.core.data.repository.OfflineDiagnosticsRepository
import com.yallapps.yalltv.core.data.repository.OfflineGuideMappingRepository
import com.yallapps.yalltv.core.data.repository.OfflineLiveRepository
import com.yallapps.yalltv.core.data.repository.OfflinePersonalizationRepository
import com.yallapps.yalltv.core.data.repository.OfflineProfileRepository
import com.yallapps.yalltv.core.data.repository.OfflineEpgRepository
import com.yallapps.yalltv.core.data.repository.OfflineVodRepository
import com.yallapps.yalltv.core.data.repository.OfflineSourceRepository
import com.yallapps.yalltv.core.data.repository.SecureParentalRepository
import com.yallapps.yalltv.core.data.sync.AndroidPlaylistFetcher
import com.yallapps.yalltv.core.data.sync.DefaultSourceSyncManager
import com.yallapps.yalltv.core.data.sync.PlaylistFetcher
import com.yallapps.yalltv.data.stalker.StalkerClient
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.DiagnosticsRepository
import com.yallapps.yalltv.domain.repository.EpgRepository
import com.yallapps.yalltv.domain.repository.GuideMappingRepository
import com.yallapps.yalltv.domain.repository.VodRepository
import com.yallapps.yalltv.domain.repository.LiveRepository
import com.yallapps.yalltv.domain.repository.ParentalRepository
import com.yallapps.yalltv.domain.repository.PersonalizationRepository
import com.yallapps.yalltv.domain.repository.PlaybackResolver
import com.yallapps.yalltv.domain.repository.ProfileRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.SourceSyncManager
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    abstract fun bindSourceRepository(impl: OfflineSourceRepository): SourceRepository

    @Binds
    abstract fun bindSourceSyncManager(impl: DefaultSourceSyncManager): SourceSyncManager

    @Binds
    abstract fun bindLiveRepository(impl: OfflineLiveRepository): LiveRepository

    @Binds
    abstract fun bindVodRepository(impl: OfflineVodRepository): VodRepository

    @Binds
    abstract fun bindEpgRepository(impl: OfflineEpgRepository): EpgRepository

    @Binds
    abstract fun bindProfileRepository(impl: OfflineProfileRepository): ProfileRepository

    @Binds
    abstract fun bindParentalRepository(impl: SecureParentalRepository): ParentalRepository

    @Binds
    abstract fun bindPersonalizationRepository(impl: OfflinePersonalizationRepository): PersonalizationRepository

    @Binds
    abstract fun bindDiagnosticsRepository(impl: OfflineDiagnosticsRepository): DiagnosticsRepository

    @Binds
    abstract fun bindGuideMappingRepository(impl: OfflineGuideMappingRepository): GuideMappingRepository

    @Binds
    abstract fun bindPlaybackResolver(impl: DefaultPlaybackResolver): PlaybackResolver

    @Binds
    abstract fun bindPlaylistFetcher(impl: AndroidPlaylistFetcher): PlaylistFetcher

    @Binds
    abstract fun bindUserPreferencesRepository(impl: DataStoreUserPreferencesRepository): UserPreferencesRepository

    @Binds
    abstract fun bindCredentialRepository(impl: EncryptedCredentialRepository): CredentialRepository
}

@Module
@InstallIn(SingletonComponent::class)
object CoroutinesModule {

    @Provides
    @Dispatcher(YallDispatcher.IO)
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Dispatcher(YallDispatcher.Default)
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(
        @Dispatcher(YallDispatcher.Default) dispatcher: CoroutineDispatcher,
    ): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)

    @Provides
    fun provideClock(): Clock = Clock.System
}

@Module
@InstallIn(SingletonComponent::class)
object ApiModule {
    @Provides
    @Singleton
    fun provideXtreamClient(
        httpClient: OkHttpClient,
        @Dispatcher(YallDispatcher.IO) ioDispatcher: CoroutineDispatcher,
    ): XtreamClient = XtreamClient(httpClient, ioDispatcher)

    @Provides
    @Singleton
    fun provideStalkerClient(
        httpClient: OkHttpClient,
        @Dispatcher(YallDispatcher.IO) ioDispatcher: CoroutineDispatcher,
    ): StalkerClient = StalkerClient(httpClient, ioDispatcher)

    @Provides
    @Singleton
    fun provideJellyfinClient(
        httpClient: OkHttpClient,
        buildInfo: com.yallapps.yalltv.core.common.AppBuildInfo,
        @Dispatcher(YallDispatcher.IO) ioDispatcher: CoroutineDispatcher,
    ): com.yallapps.yalltv.data.jellyfin.JellyfinClient = com.yallapps.yalltv.data.jellyfin.JellyfinClient(httpClient, buildInfo.versionName, ioDispatcher)

    @Provides
    @Singleton
    fun provideSmbBrowser(@Dispatcher(YallDispatcher.IO) ioDispatcher: CoroutineDispatcher): com.yallapps.yalltv.data.smb.SmbBrowser =
        com.yallapps.yalltv.data.smb.SmbBrowser(ioDispatcher)

    @Provides
    fun provideSmbCredentialStore(store: com.yallapps.yalltv.core.data.sync.DataSmbCredentialStore): com.yallapps.yalltv.data.smb.SmbCredentialStore = store
}
