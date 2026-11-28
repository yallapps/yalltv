package com.yallapps.yalltv.domain.model

/** Why an import failed. The previous successful content of the source is always kept. */
enum class ImportError {
    NETWORK,
    TIMEOUT,
    ACCESS_DENIED,
    NOT_FOUND,
    SERVER_ERROR,
    NOT_A_PLAYLIST,
    NOT_A_GUIDE,
    EMPTY_PLAYLIST,
    FILE_UNREADABLE,
    TOO_LARGE,
    AUTHENTICATION_FAILED,
    ACCOUNT_EXPIRED,
    ACCOUNT_DISABLED,
    INVALID_RESPONSE,
    MISSING_CREDENTIALS,
    STORAGE,
    UNKNOWN,
}

enum class ImportStage { CONNECTING, DOWNLOADING, SAVING }

/** Diagnostics shown to the user after an import ("smart import" summary). */
data class ImportReport(
    val liveChannels: Int,
    val vodEntries: Int,
    val categories: Int,
    val duplicates: Int,
    val invalidEntries: Int,
    val warnings: Int,
    val durationMillis: Long,
) {
    val imported: Int get() = liveChannels + vodEntries
}

sealed interface ImportState {
    data object Idle : ImportState
    data class Running(val stage: ImportStage, val processedEntries: Int, val bytesRead: Long, val totalBytes: Long?) : ImportState {
        val fraction: Float? get() = totalBytes?.takeIf { it > 0 }?.let { (bytesRead.toFloat() / it).coerceIn(0f, 1f) }
    }
    data class Succeeded(val report: ImportReport) : ImportState
    data class Failed(val error: ImportError) : ImportState
    data object Cancelled : ImportState
}

/** Compact storage form of [ImportReport] ("live|vod|categories|duplicates|invalid|warnings|durationMs"). */
object ImportReportCodec {
    fun encode(report: ImportReport): String = with(report) {
        listOf(liveChannels, vodEntries, categories, duplicates, invalidEntries, warnings, durationMillis).joinToString("|")
    }

    fun decode(value: String?): ImportReport? {
        val parts = value?.split('|')?.mapNotNull { it.toLongOrNull() } ?: return null
        if (parts.size != 7) return null
        return ImportReport(parts[0].toInt(), parts[1].toInt(), parts[2].toInt(), parts[3].toInt(), parts[4].toInt(), parts[5].toInt(), parts[6])
    }
}
