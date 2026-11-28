package com.yallapps.yalltv.core.updates.di

import com.yallapps.yalltv.core.updates.AndroidUpdateInstaller
import com.yallapps.yalltv.core.updates.SiteUpdateRepository
import com.yallapps.yalltv.domain.repository.UpdateInstaller
import com.yallapps.yalltv.domain.repository.UpdateRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class UpdatesModule {

    @Binds
    abstract fun bindUpdateRepository(impl: SiteUpdateRepository): UpdateRepository

    @Binds
    abstract fun bindUpdateInstaller(impl: AndroidUpdateInstaller): UpdateInstaller
}
