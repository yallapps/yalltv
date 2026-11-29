package com.yallapps.yalltv.core.network.di

import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.core.network.HttpsDowngradeGuard
import com.yallapps.yalltv.core.network.SwitchableDns
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * One shared client (connection pool, dispatcher) for imports, APIs, images and playback.
     * No logging interceptor: URLs frequently embed credentials.
     */
    @Provides
    @Singleton
    fun provideOkHttpClient(buildInfo: AppBuildInfo, dns: SwitchableDns): OkHttpClient = OkHttpClient.Builder()
        .dns(dns)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(HttpsDowngradeGuard())
        .addInterceptor { chain ->
            val request = chain.request()
            chain.proceed(
                if (request.header("User-Agent") == null) {
                    request.newBuilder().header("User-Agent", userAgent(buildInfo)).build()
                } else {
                    request
                },
            )
        }
        .build()

    fun userAgent(buildInfo: AppBuildInfo) = "YallTV/${buildInfo.versionName} (Android)"
}
