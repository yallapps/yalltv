package com.yallapps.yalltv.core.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.yallapps.yalltv.core.database.entity.ACTIVE_PROFILE
import com.yallapps.yalltv.core.database.entity.LC_NOT_HIDDEN
import com.yallapps.yalltv.core.database.entity.LC_ORDER
import com.yallapps.yalltv.core.database.entity.LC_PREF_JOIN
import com.yallapps.yalltv.core.database.entity.LC_RESTRICTED
import com.yallapps.yalltv.core.database.entity.LC_VISIBLE
import com.yallapps.yalltv.core.database.entity.M_VISIBLE
import com.yallapps.yalltv.core.database.entity.RC_RESTRICTED
import com.yallapps.yalltv.core.database.entity.SE_VISIBLE
import com.yallapps.yalltv.core.database.entity.CategoryRow
import com.yallapps.yalltv.core.database.entity.ContinueWatchingRow
import com.yallapps.yalltv.core.database.entity.EpisodeEntity
import com.yallapps.yalltv.core.database.entity.EpisodeRow
import com.yallapps.yalltv.core.database.entity.MovieEntity
import com.yallapps.yalltv.core.database.entity.MovieRow
import com.yallapps.yalltv.core.database.entity.PlaybackProgressEntity
import com.yallapps.yalltv.core.database.entity.SeriesEntity
import com.yallapps.yalltv.core.database.entity.SeriesRow
import kotlinx.coroutines.flow.Flow

/** Movies, series, episodes and playback progress. Reads only see each source's active generation. */
@Dao
interface VodDao {

    // ---- Import -------------------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMovies(movies: List<MovieEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSeries(series: SeriesEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSeriesList(series: List<SeriesEntity>): List<Long>

    @Query("SELECT id FROM series WHERE source_id = :sourceId AND generation = :generation AND stable_key = :stableKey")
    suspend fun seriesId(sourceId: Long, generation: Int, stableKey: String): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEpisodes(episodes: List<EpisodeEntity>): List<Long>

    @Query("DELETE FROM episodes WHERE series_id = :seriesId")
    suspend fun deleteEpisodes(seriesId: Long)

    @Query("UPDATE series SET episodes_loaded_at = :at WHERE id = :seriesId")
    suspend fun markEpisodesLoaded(seriesId: Long, at: Long)

    @Query("DELETE FROM movies WHERE source_id = :sourceId AND generation != :keep")
    suspend fun deleteMoviesExcept(sourceId: Long, keep: Int)

    @Query("DELETE FROM series WHERE source_id = :sourceId AND generation != :keep")
    suspend fun deleteSeriesExcept(sourceId: Long, keep: Int)

    @Query("DELETE FROM movies WHERE source_id = :sourceId AND generation = :generation")
    suspend fun deleteMoviesOf(sourceId: Long, generation: Int)

    @Query("DELETE FROM series WHERE source_id = :sourceId AND generation = :generation")
    suspend fun deleteSeriesOf(sourceId: Long, generation: Int)

    // ---- Movies -------------------------------------------------------------------------------

    @Query(
        """SELECT lc.id, lc.source_id, lc.name, COUNT(m.id) AS channel_count, $LC_RESTRICTED AS is_locked FROM live_categories lc
           JOIN sources s ON s.id = lc.source_id AND lc.generation = s.active_generation
           $LC_PREF_JOIN
           JOIN movies m ON m.category_id = lc.id
           WHERE lc.content_type = 'MOVIE' AND $LC_VISIBLE AND $LC_NOT_HIDDEN GROUP BY lc.id ORDER BY $LC_ORDER""",
    )
    fun observeMovieCategories(): Flow<List<CategoryRow>>

    @Query(
        """SELECT $MOVIE_COLUMNS FROM movies m
           JOIN sources s ON s.id = m.source_id AND m.generation = s.active_generation
           $MOVIE_PROGRESS_JOIN
           WHERE (:categoryId IS NULL OR m.category_id = :categoryId) AND $M_VISIBLE
             AND (:yearFrom IS NULL OR m.year >= :yearFrom) AND (:yearTo IS NULL OR m.year <= :yearTo)
             AND (:minRating IS NULL OR m.rating >= :minRating)
           ORDER BY CASE WHEN :sort = 'NAME' THEN m.normalized_name END,
                    CASE WHEN :sort = 'YEAR' THEN m.year END DESC,
                    CASE WHEN :sort = 'RATING' THEN m.rating END DESC,
                    m.source_id, m.position""",
    )
    fun pagingMovies(categoryId: Long?, sort: String, yearFrom: Int?, yearTo: Int?, minRating: Double?): PagingSource<Int, MovieRow>

    @Query("SELECT $MOVIE_COLUMNS FROM movies m $MOVIE_PROGRESS_JOIN WHERE m.id = :id")
    fun observeMovie(id: Long): Flow<MovieRow?>

    @Query("SELECT * FROM movies WHERE id = :id")
    suspend fun movieEntity(id: Long): MovieEntity?

    @Query("UPDATE movies SET plot = COALESCE(:plot, plot), duration_seconds = COALESCE(:durationSeconds, duration_seconds), year = COALESCE(:year, year), details_loaded = 1 WHERE id = :id")
    suspend fun updateMovieDetails(id: Long, plot: String?, durationSeconds: Long?, year: Int?)

    @Query(
        """SELECT $MOVIE_COLUMNS FROM movies m
           JOIN sources s ON s.id = m.source_id AND m.generation = s.active_generation
           $MOVIE_PROGRESS_JOIN
           WHERE m.normalized_name LIKE :pattern ESCAPE '\' AND $M_VISIBLE ORDER BY m.name LIMIT :limit""",
    )
    fun searchMovies(pattern: String, limit: Int): Flow<List<MovieRow>>

    // ---- Home discovery (never locked, adult or hidden categories) ----------------------------

    @Query(
        """SELECT $MOVIE_COLUMNS FROM movies m
           JOIN sources s ON s.id = m.source_id AND m.generation = s.active_generation
           $MOVIE_PROGRESS_JOIN
           WHERE m.year IS NOT NULL AND m.poster_url IS NOT NULL AND $M_DISCOVERABLE
           ORDER BY m.year DESC, COALESCE(m.rating, 0) DESC, m.id DESC LIMIT :limit""",
    )
    fun newMovies(limit: Int): Flow<List<MovieRow>>

    @Query(
        """SELECT $MOVIE_COLUMNS FROM movies m
           JOIN sources s ON s.id = m.source_id AND m.generation = s.active_generation
           $MOVIE_PROGRESS_JOIN
           WHERE m.rating IS NOT NULL AND m.rating <= 10 AND m.poster_url IS NOT NULL AND $M_DISCOVERABLE
           ORDER BY m.rating DESC, COALESCE(m.year, 0) DESC, m.id DESC LIMIT :limit""",
    )
    fun topMovies(limit: Int): Flow<List<MovieRow>>

    @Query(
        """SELECT $MOVIE_COLUMNS FROM movies m
           JOIN sources s ON s.id = m.source_id AND m.generation = s.active_generation
           $MOVIE_PROGRESS_JOIN
           WHERE m.category_id IN (:categoryIds) AND m.poster_url IS NOT NULL AND $M_DISCOVERABLE
           ORDER BY COALESCE(m.rating, 0) DESC, COALESCE(m.year, 0) DESC, m.id DESC LIMIT :limit""",
    )
    fun moviesIn(categoryIds: List<Long>, limit: Int): Flow<List<MovieRow>>

    @Query(
        """SELECT $SERIES_COLUMNS FROM series se
           JOIN sources s ON s.id = se.source_id AND se.generation = s.active_generation
           WHERE se.rating IS NOT NULL AND se.rating <= 10 AND se.poster_url IS NOT NULL AND $SE_DISCOVERABLE
           ORDER BY se.rating DESC, COALESCE(se.year, 0) DESC, se.id DESC LIMIT :limit""",
    )
    fun topSeries(limit: Int): Flow<List<SeriesRow>>

    // ---- Series & episodes --------------------------------------------------------------------

    @Query(
        """SELECT lc.id, lc.source_id, lc.name, COUNT(se.id) AS channel_count, $LC_RESTRICTED AS is_locked FROM live_categories lc
           JOIN sources s ON s.id = lc.source_id AND lc.generation = s.active_generation
           $LC_PREF_JOIN
           JOIN series se ON se.category_id = lc.id
           WHERE lc.content_type = 'SERIES' AND $LC_VISIBLE AND $LC_NOT_HIDDEN GROUP BY lc.id ORDER BY $LC_ORDER""",
    )
    fun observeSeriesCategories(): Flow<List<CategoryRow>>

    @Query(
        """SELECT $SERIES_COLUMNS FROM series se
           JOIN sources s ON s.id = se.source_id AND se.generation = s.active_generation
           WHERE (:categoryId IS NULL OR se.category_id = :categoryId) AND $SE_VISIBLE
             AND (:yearFrom IS NULL OR se.year >= :yearFrom) AND (:yearTo IS NULL OR se.year <= :yearTo)
             AND (:minRating IS NULL OR se.rating >= :minRating)
           ORDER BY CASE WHEN :sort = 'NAME' THEN se.normalized_name END,
                    CASE WHEN :sort = 'YEAR' THEN se.year END DESC,
                    CASE WHEN :sort = 'RATING' THEN se.rating END DESC,
                    se.source_id, se.position""",
    )
    fun pagingSeries(categoryId: Long?, sort: String, yearFrom: Int?, yearTo: Int?, minRating: Double?): PagingSource<Int, SeriesRow>

    @Query("SELECT $SERIES_COLUMNS FROM series se WHERE se.id = :id")
    fun observeSeries(id: Long): Flow<SeriesRow?>

    @Query("SELECT * FROM series WHERE id = :id")
    suspend fun seriesEntity(id: Long): SeriesEntity?

    @Query(
        """SELECT $SERIES_COLUMNS FROM series se
           JOIN sources s ON s.id = se.source_id AND se.generation = s.active_generation
           WHERE se.normalized_name LIKE :pattern ESCAPE '\' AND $SE_VISIBLE ORDER BY se.name LIMIT :limit""",
    )
    fun searchSeries(pattern: String, limit: Int): Flow<List<SeriesRow>>

    @Query("SELECT $EPISODE_COLUMNS FROM episodes e $EPISODE_PROGRESS_JOIN WHERE e.series_id = :seriesId ORDER BY e.season, e.episode")
    fun observeEpisodes(seriesId: Long): Flow<List<EpisodeRow>>

    @Query("SELECT * FROM episodes WHERE id = :id")
    suspend fun episodeEntity(id: Long): EpisodeEntity?

    @Query(
        """SELECT * FROM episodes WHERE series_id = :seriesId
           AND (season > :season OR (season = :season AND episode > :episode))
           ORDER BY season, episode LIMIT 1""",
    )
    suspend fun nextEpisode(seriesId: Long, season: Int, episode: Int): EpisodeEntity?

    // ---- Progress & history -------------------------------------------------------------------

    // Resume points belong to the active profile.

    @Query(
        """INSERT OR REPLACE INTO playback_progress (profile_id, source_id, content_type, stable_key, position_ms, duration_ms, completed, updated_at)
           VALUES ($ACTIVE_PROFILE, :sourceId, :contentType, :stableKey, :positionMillis, :durationMillis, :completed, :updatedAt)""",
    )
    suspend fun upsertProgress(sourceId: Long, contentType: String, stableKey: String, positionMillis: Long, durationMillis: Long, completed: Boolean, updatedAt: Long)

    @Query("SELECT * FROM playback_progress WHERE profile_id = $ACTIVE_PROFILE AND source_id = :sourceId AND content_type = :contentType AND stable_key = :stableKey")
    suspend fun progress(sourceId: Long, contentType: String, stableKey: String): PlaybackProgressEntity?

    @Query("DELETE FROM playback_progress WHERE profile_id = $ACTIVE_PROFILE AND source_id = :sourceId AND content_type = :contentType AND stable_key = :stableKey")
    suspend fun deleteProgress(sourceId: Long, contentType: String, stableKey: String)

    /** Unfinished movies and episodes, most recent first (the "Continue watching" row). */
    @Query(
        """SELECT 'MOVIE' AS content_type, m.id AS content_id, m.name AS title, NULL AS subtitle, m.poster_url AS poster_url,
                  p.position_ms, p.duration_ms, p.updated_at
           FROM playback_progress p
           JOIN movies m ON m.source_id = p.source_id AND m.stable_key = p.stable_key
           JOIN sources s ON s.id = m.source_id AND m.generation = s.active_generation
           WHERE p.profile_id = $ACTIVE_PROFILE AND p.content_type = 'MOVIE' AND p.completed = 0 AND $M_VISIBLE
           UNION ALL
           SELECT 'EPISODE' AS content_type, e.id AS content_id, se.name AS title,
                  'S' || e.season || ' E' || e.episode || ' · ' || e.title AS subtitle,
                  COALESCE(e.image_url, se.poster_url) AS poster_url, p.position_ms, p.duration_ms, p.updated_at
           FROM playback_progress p
           JOIN episodes e ON e.source_id = p.source_id AND e.stable_key = p.stable_key
           JOIN series se ON se.id = e.series_id
           JOIN sources s ON s.id = se.source_id AND se.generation = s.active_generation
           WHERE p.profile_id = $ACTIVE_PROFILE AND p.content_type = 'EPISODE' AND p.completed = 0 AND $SE_VISIBLE
           ORDER BY updated_at DESC LIMIT :limit""",
    )
    fun observeContinueWatching(limit: Int): Flow<List<ContinueWatchingRow>>
}

private const val MOVIE_COLUMNS = """m.id, m.source_id, m.category_id, m.name, m.poster_url, m.plot, m.year, m.rating,
    m.duration_seconds, p.position_ms, p.duration_ms, p.completed"""

private const val MOVIE_PROGRESS_JOIN =
    "LEFT JOIN playback_progress p ON p.profile_id = $ACTIVE_PROFILE AND p.source_id = m.source_id AND p.content_type = 'MOVIE' AND p.stable_key = m.stable_key"

/** Not in a locked, adult or (for the active profile) hidden category: safe to suggest on Home. */
private const val DISCOVERABLE_START = "NOT EXISTS (SELECT 1 FROM live_categories rc LEFT JOIN category_prefs dp ON dp.profile_id = $ACTIVE_PROFILE " +
    "AND dp.source_id = rc.source_id AND dp.content_type = rc.content_type AND dp.remote_key = rc.remote_key WHERE rc.id = "
private const val DISCOVERABLE_END = " AND ($RC_RESTRICTED OR rc.is_adult = 1 OR COALESCE(dp.hidden, 0) = 1))"
private const val M_DISCOVERABLE = "${DISCOVERABLE_START}m.category_id$DISCOVERABLE_END"
private const val SE_DISCOVERABLE = "${DISCOVERABLE_START}se.category_id$DISCOVERABLE_END"

private const val SERIES_COLUMNS = "se.id, se.source_id, se.category_id, se.name, se.poster_url, se.plot, se.year, se.rating"

private const val EPISODE_COLUMNS = """e.id, e.series_id, e.season, e.episode, e.title, e.plot, e.duration_seconds, e.image_url,
    p.position_ms, p.duration_ms, p.completed"""

private const val EPISODE_PROGRESS_JOIN =
    "LEFT JOIN playback_progress p ON p.profile_id = $ACTIVE_PROFILE AND p.source_id = e.source_id AND p.content_type = 'EPISODE' AND p.stable_key = e.stable_key"
