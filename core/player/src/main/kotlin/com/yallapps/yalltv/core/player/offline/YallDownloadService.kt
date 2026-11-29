package com.yallapps.yalltv.core.player.offline

import android.app.Notification
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import com.yallapps.yalltv.core.player.R
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** Foreground service that runs downloads with a progress notification (Media3 DownloadService). */
@OptIn(UnstableApi::class)
class YallDownloadService : DownloadService(
    NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    CHANNEL_ID,
    R.string.downloads_channel,
    0,
) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface OfflineEntryPoint {
        fun offlineMedia(): OfflineMedia
    }

    private val helper by lazy { DownloadNotificationHelper(this, CHANNEL_ID) }

    override fun getDownloadManager(): DownloadManager =
        EntryPointAccessors.fromApplication(applicationContext, OfflineEntryPoint::class.java).offlineMedia().manager

    /** No job scheduler: downloads waiting for Wi-Fi resume the next time the service runs. */
    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        helper.buildProgressNotification(this, R.drawable.ic_download, null, null, downloads, notMetRequirements)

    private companion object {
        const val NOTIFICATION_ID = 7301
        const val CHANNEL_ID = "downloads"
    }
}
