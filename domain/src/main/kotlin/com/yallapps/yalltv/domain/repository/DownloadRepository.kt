package com.yallapps.yalltv.domain.repository

import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.DownloadItem
import kotlinx.coroutines.flow.Flow

/** Offline copies of movies and episodes, downloaded in the background over Wi-Fi or Ethernet. */
interface DownloadRepository {
    /** Every download, newest first. */
    val downloads: Flow<List<DownloadItem>>

    /** Queues a download; false when the content cannot be resolved (missing credentials, parental lock…). */
    suspend fun start(type: ContentType, contentId: Long, title: String, subtitle: String?, posterUrl: String?): Boolean

    fun pause(type: ContentType, contentId: Long)

    fun resume(type: ContentType, contentId: Long)

    /** Cancels the download or deletes the saved copy. */
    fun remove(type: ContentType, contentId: Long)
}
