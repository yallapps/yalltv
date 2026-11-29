package com.yallapps.yalltv.core.player.offline

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.domain.model.ContentType
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Media3's offline stack for movies and episodes: one download cache in app-private storage (never
 * evicted: downloads stay until the user deletes them), the download index database and the
 * [DownloadManager]. Downloads only run on unmetered networks (Wi-Fi, Ethernet).
 */
@OptIn(UnstableApi::class)
@Singleton
class OfflineMedia @Inject constructor(
    @ApplicationContext private val context: Context,
    httpClient: OkHttpClient,
    buildInfo: AppBuildInfo,
) {
    private val databaseProvider by lazy { StandaloneDatabaseProvider(context) }

    val cache: SimpleCache by lazy { SimpleCache(File(context.filesDir, "downloads"), NoOpCacheEvictor(), databaseProvider) }

    private val upstream = OkHttpDataSource.Factory(httpClient).setUserAgent("YallTV/${buildInfo.versionName} (Android)")

    val manager: DownloadManager by lazy {
        DownloadManager(context, databaseProvider, cache, upstream, Executors.newFixedThreadPool(2)).apply {
            maxParallelDownloads = 1
            requirements = Requirements(Requirements.NETWORK_UNMETERED)
        }
    }

    /** A completed download for this content, or null. */
    fun completed(type: ContentType, contentId: Long): Download? =
        runCatching { manager.downloadIndex.getDownload(downloadId(type, contentId)) }.getOrNull()
            ?.takeIf { it.state == Download.STATE_COMPLETED }

    /** Plays a completed download from the device, with no network. */
    fun mediaSource(download: Download): MediaSource {
        val cacheFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheWriteDataSinkFactory(null) // read-only: playback never adds to the download cache
        return DefaultMediaSourceFactory(cacheFactory).createMediaSource(download.request.toMediaItem())
    }

    companion object {
        fun downloadId(type: ContentType, contentId: Long) = "${type.name.lowercase()}:$contentId"

        fun parseId(id: String): Pair<ContentType, Long>? {
            val type = when (id.substringBefore(':')) {
                "movie" -> ContentType.MOVIE
                "episode" -> ContentType.EPISODE
                else -> return null
            }
            return id.substringAfter(':').toLongOrNull()?.let { type to it }
        }
    }
}
