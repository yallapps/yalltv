package com.yallapps.yalltv.domain.model

/** What a player session is playing. */
enum class ContentType { LIVE, MOVIE, EPISODE }

/** Resume point. [completed] once at least [COMPLETION_RATIO] was watched. */
data class WatchProgress(val positionMillis: Long, val durationMillis: Long, val completed: Boolean) {
    val fraction: Float get() = if (durationMillis <= 0) 0f else (positionMillis.toFloat() / durationMillis).coerceIn(0f, 1f)

    /** Worth offering "Resume": started, not finished. */
    val resumable: Boolean get() = !completed && positionMillis >= MIN_RESUME_MILLIS

    companion object {
        const val COMPLETION_RATIO = 0.95
        const val MIN_RESUME_MILLIS = 30_000L

        fun of(positionMillis: Long, durationMillis: Long): WatchProgress = WatchProgress(
            positionMillis = positionMillis.coerceAtLeast(0),
            durationMillis = durationMillis.coerceAtLeast(0),
            completed = durationMillis > 0 && positionMillis >= durationMillis * COMPLETION_RATIO,
        )
    }
}

data class VodCategory(val id: Long, val sourceId: Long, val name: String, val itemCount: Int, val locked: Boolean = false)

data class Movie(
    val id: Long,
    val sourceId: Long,
    val categoryId: Long?,
    val name: String,
    val posterUrl: String?,
    val plot: String?,
    val year: Int?,
    /** 0-10 scale. */
    val rating: Double?,
    val durationSeconds: Long?,
    val progress: WatchProgress?,
)

data class Series(
    val id: Long,
    val sourceId: Long,
    val categoryId: Long?,
    val name: String,
    val posterUrl: String?,
    val plot: String?,
    val year: Int?,
    val rating: Double?,
)

data class Episode(
    val id: Long,
    val seriesId: Long,
    val season: Int,
    val episode: Int,
    val title: String,
    val plot: String?,
    val durationSeconds: Long?,
    val imageUrl: String?,
    val progress: WatchProgress?,
)

data class ContinueWatchingItem(
    val type: ContentType,
    val contentId: Long,
    val title: String,
    val subtitle: String?,
    val posterUrl: String?,
    val progress: WatchProgress,
)

sealed interface EpisodesLoadResult {
    data object Loaded : EpisodesLoadResult
    data class Failed(val error: ImportError) : EpisodesLoadResult
}

data class VodSearchResults(val movies: List<Movie>, val series: List<Series>)

/** What the player shows for a movie or an episode. */
data class PlayableInfo(val title: String, val subtitle: String?, val posterUrl: String?)
