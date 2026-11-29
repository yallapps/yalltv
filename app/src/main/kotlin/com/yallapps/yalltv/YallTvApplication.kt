package com.yallapps.yalltv

import android.app.Application
import coil3.ImageLoader
import com.yallapps.yalltv.core.tvhome.WatchNextPublisher
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class YallTvApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var httpClient: Provider<OkHttpClient>

    @Inject
    lateinit var watchNext: Provider<WatchNextPublisher>

    @Inject
    lateinit var dnsPreference: Provider<com.yallapps.yalltv.core.data.DnsPreferenceApplier>

    override fun onCreate() {
        super.onCreate()
        // Resolver chosen in Settings › DNS (device DNS until preferences are read).
        dnsPreference.get().start()
        // TV home screen "Continue watching" row (Android TV / Google TV only; no-op elsewhere).
        watchNext.get().start()
    }

    /** Channel logos share the app's OkHttp stack (connection pool, HTTPS downgrade guard). */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { httpClient.get() })) }
        .build()
}
