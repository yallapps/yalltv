package com.yallapps.yalltv.core.testing

import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.DownloadItem
import com.yallapps.yalltv.domain.model.DownloadStatus
import com.yallapps.yalltv.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** In-memory downloads: [start] queues an item, unless its id is in [unavailable]. */
class FakeDownloadRepository(initial: List<DownloadItem> = emptyList()) : DownloadRepository {
    override val downloads = MutableStateFlow(initial)
    val unavailable = mutableSetOf<Long>()

    override suspend fun start(type: ContentType, contentId: Long, title: String, subtitle: String?, posterUrl: String?): Boolean {
        if (contentId in unavailable) return false
        downloads.update { list ->
            listOf(DownloadItem(type, contentId, title, subtitle, posterUrl, DownloadStatus.QUEUED, 0f, 0)) +
                list.filterNot { it.type == type && it.contentId == contentId }
        }
        return true
    }

    override fun pause(type: ContentType, contentId: Long) = set(type, contentId, DownloadStatus.PAUSED)

    override fun resume(type: ContentType, contentId: Long) = set(type, contentId, DownloadStatus.QUEUED)

    override fun remove(type: ContentType, contentId: Long) =
        downloads.update { list -> list.filterNot { it.type == type && it.contentId == contentId } }

    fun set(type: ContentType, contentId: Long, status: DownloadStatus) = downloads.update { list ->
        list.map { if (it.type == type && it.contentId == contentId) it.copy(status = status, progress = if (status == DownloadStatus.COMPLETED) 1f else it.progress) else it }
    }
}
