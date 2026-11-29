package com.yallapps.yalltv.domain.model

data class Programme(
    val id: Long,
    val title: String,
    val subtitle: String?,
    val description: String?,
    val category: String?,
    val startMillis: Long,
    val stopMillis: Long,
) {
    fun isOnAirAt(time: Long): Boolean = time in startMillis until stopMillis
    fun progressAt(time: Long): Float =
        if (stopMillis <= startMillis) 0f else ((time - startMillis).toFloat() / (stopMillis - startMillis)).coerceIn(0f, 1f)
}

data class NowNext(val now: Programme?, val next: Programme?) {
    companion object {
        val Empty = NowNext(null, null)

        /** Picks the programme on air at [time] and the one after it from a chronological list. */
        fun from(programmes: List<Programme>, time: Long): NowNext {
            val upcoming = programmes.filter { it.stopMillis > time }.sortedBy { it.startMillis }
            val current = upcoming.firstOrNull { it.isOnAirAt(time) }
            val next = upcoming.firstOrNull { it.startMillis >= (current?.stopMillis ?: time) && it != current }
            return NowNext(current, next)
        }
    }
}

data class ProgrammeMatch(val channelId: Long, val channelName: String, val programme: Programme)

/** Guide refresh state of one source. */
sealed interface EpgSyncState {
    data object Idle : EpgSyncState
    data object Running : EpgSyncState
    data class Succeeded(val channels: Int, val programmes: Int, val matchedChannels: Int) : EpgSyncState
    data class Failed(val error: ImportError) : EpgSyncState

    /** Neither the playlist nor the user provides a guide for this source. */
    data object NoGuide : EpgSyncState
}

enum class EpgOverrideError { INVALID_URL, UNSUPPORTED_URL }

/** A "remind me" set from the guide on an upcoming programme. */
data class Reminder(val channelId: Long, val channelName: String, val programmeTitle: String, val startMillis: Long) {
    val key: String get() = keyOf(channelId, startMillis)

    companion object {
        fun keyOf(channelId: Long, startMillis: Long) = "$channelId:$startMillis"
    }
}
