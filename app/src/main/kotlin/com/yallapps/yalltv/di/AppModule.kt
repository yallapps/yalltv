package com.yallapps.yalltv.di

import com.yallapps.yalltv.BuildConfig
import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.core.common.SupportLinks
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    fun provideSupportLinks(): SupportLinks = SupportLinks(
        kofiUrl = BuildConfig.SUPPORT_KOFI_URL,
        paypalUrl = BuildConfig.SUPPORT_PAYPAL_URL,
    )

    @Provides
    fun provideAppBuildInfo(): AppBuildInfo = AppBuildInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        buildType = BuildConfig.BUILD_TYPE,
        isDebug = BuildConfig.DEBUG,
    )
}
