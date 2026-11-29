package com.yallapps.yalltv.core.player.di

import com.yallapps.yalltv.core.player.offline.Media3DownloadRepository
import com.yallapps.yalltv.domain.repository.DownloadRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class OfflineModule {

    @Binds
    abstract fun bindDownloadRepository(impl: Media3DownloadRepository): DownloadRepository
}
