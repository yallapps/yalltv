package com.yallapps.yalltv.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.domain.model.Genre
import com.yallapps.yalltv.domain.model.GenreDetector
import com.yallapps.yalltv.domain.model.HomeLayout
import com.yallapps.yalltv.domain.model.HomeRow
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.Movie
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.model.Series
import com.yallapps.yalltv.domain.repository.LiveRepository
import com.yallapps.yalltv.domain.repository.ProfileRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import com.yallapps.yalltv.domain.repository.VodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** A title Home suggests: in the rotating "Featured" stage and the discovery rows. */
data class HomeTitle(
    val id: Long,
    val isSeries: Boolean,
    val name: String,
    val posterUrl: String?,
    val plot: String?,
    val year: Int?,
    /** 0-10 scale. */
    val rating: Double?,
)

/** A row of movies of one genre, detected in category names. */
data class GenreRow(val genre: Genre, val titles: List<HomeTitle>)

/** Discovery content; empty lists for rows the profile hides. */
data class HomeDiscovery(
    val featured: List<HomeTitle> = emptyList(),
    val newMovies: List<HomeTitle> = emptyList(),
    val topMovies: List<HomeTitle> = emptyList(),
    val topSeries: List<HomeTitle> = emptyList(),
    val genres: List<GenreRow> = emptyList(),
)

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(
        val sourceCount: Int,
        val recent: List<LiveChannel> = emptyList(),
        val continueWatching: List<ContinueWatchingItem> = emptyList(),
        val profile: Profile? = null,
        val profileCount: Int = 1,
        /** Simple mode for the active profile: six large tiles instead of the full Home. */
        val simpleMode: Boolean = false,
        /** Rows to show, in the profile's order. */
        val rows: List<HomeRow> = HomeLayout().visible,
        val discovery: HomeDiscovery = HomeDiscovery(),
    ) : HomeUiState
}

/** Shortcuts offered on Home; the app shell maps them to destinations. */
enum class HomeShortcut { LIVE, GUIDE, MOVIES, SERIES, SOURCES, SUPPORT, PROFILES, SEARCH, SETTINGS }

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    sourceRepository: SourceRepository,
    liveRepository: LiveRepository,
    private val vodRepository: VodRepository,
    profileRepository: ProfileRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private data class ProfileContext(val profile: Profile, val profileCount: Int, val simpleMode: Boolean, val layout: HomeLayout)

    private val profileContext: Flow<ProfileContext> = combine(
        profileRepository.observeActive(),
        profileRepository.observeProfiles(),
        userPreferencesRepository.preferences,
    ) { active, all, prefs ->
        ProfileContext(active, all.size, active.id in prefs.simpleModeProfiles, prefs.homeLayout(active.id))
    }.distinctUntilChanged()

    /** Queries only the rows the profile shows (and none in simple mode). */
    private val discovery: Flow<HomeDiscovery> = profileContext
        .map { context -> if (context.simpleMode) emptySet() else context.layout.visible.toSet() }
        .distinctUntilChanged()
        .flatMapLatest { rows -> discoveryOf(rows) }

    val uiState: StateFlow<HomeUiState> = combine(
        sourceRepository.observeSources(),
        liveRepository.observeRecent(RECENT_ON_HOME),
        vodRepository.observeContinueWatching(CONTINUE_ON_HOME),
        profileContext,
        discovery,
    ) { sources, recent, continueWatching, context, discovery ->
        HomeUiState.Ready(
            sourceCount = sources.size,
            recent = recent,
            continueWatching = continueWatching,
            profile = context.profile,
            profileCount = context.profileCount,
            simpleMode = context.simpleMode,
            rows = context.layout.visible,
            discovery = discovery,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    private fun discoveryOf(rows: Set<HomeRow>): Flow<HomeDiscovery> {
        val featured = HomeRow.FEATURED in rows
        val newMovies = if (featured || HomeRow.NEW_MOVIES in rows) vodRepository.observeNewMovies(ROW_SIZE) else flowOf(emptyList())
        val topMovies = if (featured || HomeRow.TOP_MOVIES in rows) vodRepository.observeTopMovies(ROW_SIZE) else flowOf(emptyList())
        val topSeries = if (featured || HomeRow.TOP_SERIES in rows) vodRepository.observeTopSeries(ROW_SIZE) else flowOf(emptyList())
        val genres = if (HomeRow.GENRES in rows) genreRows() else flowOf(emptyList())
        return combine(newMovies, topMovies, topSeries, genres) { new, top, series, genreRows ->
            val newTitles = new.map(Movie::toTitle)
            val topTitles = top.map(Movie::toTitle)
            val seriesTitles = series.map(Series::toTitle)
            HomeDiscovery(
                featured = if (featured) featuredOf(newTitles, topTitles, seriesTitles) else emptyList(),
                newMovies = if (HomeRow.NEW_MOVIES in rows) newTitles else emptyList(),
                topMovies = if (HomeRow.TOP_MOVIES in rows) topTitles else emptyList(),
                topSeries = if (HomeRow.TOP_SERIES in rows) seriesTitles else emptyList(),
                genres = genreRows,
            )
        }
    }

    /** The genres with the most movies, each as a row of its best rated titles. */
    private fun genreRows(): Flow<List<GenreRow>> = vodRepository.observeMovieCategories()
        .map { categories ->
            categories.filterNot { it.locked }
                .mapNotNull { category -> GenreDetector.detect(category.name)?.let { it to category } }
                .groupBy({ it.first }, { it.second })
                .entries
                .sortedByDescending { (_, list) -> list.sumOf { it.itemCount } }
                .take(GENRE_ROWS)
                .map { (genre, list) -> genre to list.map { it.id } }
        }
        .distinctUntilChanged()
        .flatMapLatest { genres ->
            if (genres.isEmpty()) {
                flowOf(emptyList())
            } else {
                val rows = genres.map { (genre, ids) -> vodRepository.observeMoviesIn(ids, ROW_SIZE).map { GenreRow(genre, it.map(Movie::toTitle)) } }
                combine(rows) { all -> all.filter { it.titles.isNotEmpty() } }
            }
        }

    /** Alternates new movies, top movies and top series, without duplicates. */
    private fun featuredOf(vararg lists: List<HomeTitle>): List<HomeTitle> {
        val picked = LinkedHashMap<Pair<Boolean, Long>, HomeTitle>()
        var index = 0
        while (picked.size < FEATURED_COUNT && lists.any { index < it.size }) {
            lists.forEach { list -> list.getOrNull(index)?.let { picked.putIfAbsent(it.isSeries to it.id, it) } }
            index++
        }
        return picked.values.take(FEATURED_COUNT)
    }

    private companion object {
        const val RECENT_ON_HOME = 12
        const val CONTINUE_ON_HOME = 20
        const val ROW_SIZE = 20
        const val GENRE_ROWS = 3
        const val FEATURED_COUNT = 6
    }
}

private fun Movie.toTitle() = HomeTitle(id, isSeries = false, name, posterUrl, plot, year, rating)

private fun Series.toTitle() = HomeTitle(id, isSeries = true, name, posterUrl, plot, year, rating)
