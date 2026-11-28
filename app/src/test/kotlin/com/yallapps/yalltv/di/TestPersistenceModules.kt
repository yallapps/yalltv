package com.yallapps.yalltv.di

import android.content.Context
import androidx.room.Room
import com.yallapps.yalltv.core.database.YallTvDatabase
import com.yallapps.yalltv.core.database.dao.LiveDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.di.DatabaseModule
import com.yallapps.yalltv.core.datastore.UserPreferencesDataSource
import com.yallapps.yalltv.core.datastore.di.DataStoreModule
import com.yallapps.yalltv.core.security.SecretCipher
import com.yallapps.yalltv.core.security.SecureStore
import com.yallapps.yalltv.core.security.di.SecurityModule
import com.yallapps.yalltv.core.testing.InMemoryPreferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

/** Each test component gets fresh, isolated storage: in-memory Room and in-memory DataStores. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): YallTvDatabase =
        Room.inMemoryDatabaseBuilder(context, YallTvDatabase::class.java).allowMainThreadQueries().build()

    @Provides
    fun provideSourceDao(database: YallTvDatabase): SourceDao = database.sourceDao()

    @Provides
    fun provideLiveDao(database: YallTvDatabase): LiveDao = database.liveDao()

    @Provides
    fun provideVodDao(database: YallTvDatabase): com.yallapps.yalltv.core.database.dao.VodDao = database.vodDao()

    @Provides
    fun provideEpgDao(database: YallTvDatabase): com.yallapps.yalltv.core.database.dao.EpgDao = database.epgDao()

    @Provides
    fun provideProfileDao(database: YallTvDatabase): com.yallapps.yalltv.core.database.dao.ProfileDao = database.profileDao()

    @Provides
    fun provideParentalDao(database: YallTvDatabase): com.yallapps.yalltv.core.database.dao.ParentalDao = database.parentalDao()

    @Provides
    fun providePersonalizationDao(database: YallTvDatabase): com.yallapps.yalltv.core.database.dao.PersonalizationDao = database.personalizationDao()

    @Provides
    fun provideDiagnosticsDao(database: YallTvDatabase): com.yallapps.yalltv.core.database.dao.DiagnosticsDao = database.diagnosticsDao()
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DataStoreModule::class])
object TestDataStoreModule {
    @Provides
    @Singleton
    fun provideUserPreferencesDataSource(): UserPreferencesDataSource = UserPreferencesDataSource(
        InMemoryPreferencesDataStore(),
    )
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [SecurityModule::class])
object TestSecurityModule {
    /** The Android Keystore is unavailable on the JVM; tests use a reversible fake cipher. */
    private object IdentityCipher : SecretCipher {
        override fun encrypt(plaintext: ByteArray) = plaintext.reversedArray()
        override fun decrypt(payload: ByteArray) = payload.reversedArray()
    }

    @Provides
    @Singleton
    fun provideSecretCipher(): SecretCipher = IdentityCipher

    @Provides
    @Singleton
    fun provideSecureStore(cipher: SecretCipher): SecureStore = SecureStore(
        dataStore = InMemoryPreferencesDataStore(),
        cipher = cipher,
        cryptoDispatcher = Dispatchers.IO,
    )
}
