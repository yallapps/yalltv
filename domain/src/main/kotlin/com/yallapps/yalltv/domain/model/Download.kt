package com.yallapps.yalltv.domain.model

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED }

/** A movie or episode saved on the device for offline viewing. [progress] goes from 0 to 1. */
data class DownloadItem(
    val type: ContentType,
    val contentId: Long,
    val title: String,
    val subtitle: String?,
    val posterUrl: String?,
    val status: DownloadStatus,
    val progress: Float,
    val bytes: Long,
)
