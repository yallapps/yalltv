package com.yallapps.yalltv.core.player.offline

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.DownloadItem
import com.yallapps.yalltv.domain.model.DownloadStatus
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.domain.model.StreamFormat
import com.yallapps.yalltv.domain.repository.DownloadRepository
import com.yallapps.yalltv.domain.repository.PlaybackResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(UnstableApi::class)
@Singleton
class Media3DownloadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val offline: OfflineMedia,
    private val resolver: PlaybackResolver,
    @ApplicationScope private val scope: CoroutineScope,
) : DownloadRepository {

    private val state = MutableStateFlow<List<DownloadItem>>(emptyList())
    override val downloads: Flow<List<DownloadItem>> = state.asStateFlow()

    init {
        scope.launch(Dispatchers.Main) {
            offline.manager.addListener(
                object : DownloadManager.Listener {
                    override fun onDownloadChanged(manager: DownloadManager, download: Download, finalException: Exception?) = refresh()
                    override fun onDownloadRemoved(manager: DownloadManager, download: Download) = refresh()
                    override fun onInitialized(manager: DownloadManager) = refresh()
                },
            )
            refresh()
            // Progress is not reported through the listener: poll while something is downloading.
            while (true) {
                delay(1_000)
                if (state.value.any { it.status == DownloadStatus.DOWNLOADING }) refresh()
            }
        }
    }

    override suspend fun start(type: ContentType, contentId: Long, title: String, subtitle: String?, posterUrl: String?): Boolean {
        val source = try {
            when (type) {
                ContentType.MOVIE -> resolver.resolveMovie(contentId)
                ContentType.EPISODE -> resolver.resolveEpisode(contentId)
                ContentType.LIVE -> return false
            }
        } catch (_: PlaybackResolutionException) {
            return false
        }
        val request = DownloadRequest.Builder(OfflineMedia.downloadId(type, contentId), Uri.parse(source.url))
            .apply { if (source.format == StreamFormat.HLS) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .setData(Meta(title, subtitle, posterUrl).encode())
            .build()
        withContext(Dispatchers.Main) { DownloadService.sendAddDownload(context, YallDownloadService::class.java, request, false) }
        return true
    }

    override fun pause(type: ContentType, contentId: Long) =
        DownloadService.sendSetStopReason(context, YallDownloadService::class.java, OfflineMedia.downloadId(type, contentId), STOP_REASON_USER, false)

    override fun resume(type: ContentType, contentId: Long) =
        DownloadService.sendSetStopReason(context, YallDownloadService::class.java, OfflineMedia.downloadId(type, contentId), Download.STOP_REASON_NONE, false)

    override fun remove(type: ContentType, contentId: Long) =
        DownloadService.sendRemoveDownload(context, YallDownloadService::class.java, OfflineMedia.downloadId(type, contentId), false)

    private fun refresh() {
        val items = mutableListOf<Download>()
        runCatching {
            offline.manager.downloadIndex.getDownloads().use { cursor ->
                while (cursor.moveToNext()) items += cursor.download
            }
        }
        state.value = items.sortedByDescending { it.startTimeMs }.mapNotNull { it.toItem() }
    }

    private fun Download.toItem(): DownloadItem? {
        val (type, id) = OfflineMedia.parseId(request.id) ?: return null
        val meta = Meta.decode(request.data)
        return DownloadItem(
            type = type,
            contentId = id,
            title = meta.title,
            subtitle = meta.subtitle,
            posterUrl = meta.posterUrl,
            status = when (state) {
                Download.STATE_COMPLETED -> DownloadStatus.COMPLETED
                Download.STATE_DOWNLOADING -> DownloadStatus.DOWNLOADING
                Download.STATE_FAILED -> DownloadStatus.FAILED
                Download.STATE_STOPPED -> DownloadStatus.PAUSED
                else -> DownloadStatus.QUEUED
            },
            progress = if (state == Download.STATE_COMPLETED) 1f else (percentDownloaded / 100f).coerceIn(0f, 1f),
            bytes = bytesDownloaded,
        )
    }

    /** Title, subtitle and poster kept in the request so the list works offline. */
    private class Meta(val title: String, val subtitle: String?, val posterUrl: String?) {
        fun encode(): ByteArray = listOf(title, subtitle.orEmpty(), posterUrl.orEmpty()).joinToString(SEP.toString()) { it.replace(SEP, ' ') }
            .toByteArray(Charsets.UTF_8)

        companion object {
            private const val SEP = '\u001F'

            fun decode(data: ByteArray): Meta {
                val parts = data.toString(Charsets.UTF_8).split(SEP)
                return Meta(parts.getOrElse(0) { "" }, parts.getOrNull(1)?.ifEmpty { null }, parts.getOrNull(2)?.ifEmpty { null })
            }
        }
    }

    private companion object {
        const val STOP_REASON_USER = 1
    }
}
