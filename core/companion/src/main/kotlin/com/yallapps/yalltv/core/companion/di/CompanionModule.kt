package com.yallapps.yalltv.core.companion.di

import com.yallapps.yalltv.core.companion.LanPhoneRemoteService
import com.yallapps.yalltv.core.companion.LanPhoneTransferService
import com.yallapps.yalltv.domain.repository.PhoneRemoteService
import com.yallapps.yalltv.domain.repository.PhoneTransferService
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class CompanionModule {

    @Binds
    abstract fun bindPhoneTransferService(impl: LanPhoneTransferService): PhoneTransferService

    @Binds
    abstract fun bindPhoneRemoteService(impl: LanPhoneRemoteService): PhoneRemoteService
}
