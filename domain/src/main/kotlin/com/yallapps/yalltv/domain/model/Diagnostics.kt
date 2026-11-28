package com.yallapps.yalltv.domain.model

/** Health of one source: last import report and what is (or is not) usable in its content. */
data class SourceDiagnostics(
    val sourceId: Long,
    val lastReport: ImportReport?,
    val liveChannels: Int,
    val withoutLogo: Int,
    val withoutGuide: Int,
    val withoutCategory: Int,
    val liveCategories: Int,
    val emptyCategories: Int,
    val movies: Int,
    val series: Int,
    val episodes: Int,
    val guideChannels: Int,
    val programmes: Int,
)

enum class StreamProblem { UNREACHABLE, TIMEOUT, ACCESS_DENIED, NOT_FOUND, SERVER_ERROR, NOT_A_STREAM }

data class StreamFailure(val channelName: String, val problem: StreamProblem)

/** Result of testing a sample of live streams of a source. */
data class StreamCheckResult(
    val checked: Int,
    val working: Int,
    val failures: List<StreamFailure>,
    /** Channels not tested: protected by parental controls or no longer available. */
    val skipped: Int,
) {
    fun count(problem: StreamProblem): Int = failures.count { it.problem == problem }
}

sealed interface StreamCheckState {
    data object Idle : StreamCheckState
    data class Running(val done: Int, val total: Int) : StreamCheckState
    data class Done(val result: StreamCheckResult) : StreamCheckState
}

/** A guide (XMLTV) channel offered when choosing a channel's guide by hand. */
data class GuideChannel(val id: String, val name: String)
