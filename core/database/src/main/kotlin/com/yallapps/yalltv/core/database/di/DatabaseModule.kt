package com.yallapps.yalltv.core.database.di

import android.content.Context
import androidx.room.Room
import com.yallapps.yalltv.core.database.YallTvDatabase
import com.yallapps.yalltv.core.database.dao.LiveDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): YallTvDatabase =
        Room.databaseBuilder(context, YallTvDatabase::class.java, YallTvDatabase.NAME).build()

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
