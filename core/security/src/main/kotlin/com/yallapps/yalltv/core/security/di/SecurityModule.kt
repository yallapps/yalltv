package com.yallapps.yalltv.core.security.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.core.security.KeystoreSecretCipher
import com.yallapps.yalltv.core.security.SecretCipher
import com.yallapps.yalltv.core.security.SecureStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {

    @Provides
    @Singleton
    fun provideSecretCipher(): SecretCipher = KeystoreSecretCipher()

    @Provides
    @Singleton
    fun provideSecureStore(
        @ApplicationContext context: Context,
        cipher: SecretCipher,
        @Dispatcher(YallDispatcher.IO) ioDispatcher: CoroutineDispatcher,
    ): SecureStore = SecureStore(
        dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(ioDispatcher + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile(SECURE_STORE_FILE) },
        ),
        cipher = cipher,
        cryptoDispatcher = ioDispatcher,
    )

    private const val SECURE_STORE_FILE = "secure_store"
}
