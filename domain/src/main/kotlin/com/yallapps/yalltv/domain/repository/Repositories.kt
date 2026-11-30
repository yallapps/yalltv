package com.yallapps.yalltv.domain.repository

import androidx.paging.PagingData
import com.yallapps.yalltv.domain.model.AddSourceRequest
import com.yallapps.yalltv.domain.model.AddSourceResult
import com.yallapps.yalltv.domain.model.ChannelFilter
import com.yallapps.yalltv.domain.model.ImportState
import com.yallapps.yalltv.domain.model.LiveCategory
import com.yallapps.yalltv.domain.model.LiveChannel
import com.yallapps.yalltv.domain.model.PlaybackSource
import com.yallapps.yalltv.domain.model.SearchResults
import com.yallapps.yalltv.domain.model.Source
import com.yallapps.yalltv.domain.model.SourceCredentials
import com.yallapps.yalltv.domain.model.UserPreferences
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.domain.model.EpgOverrideError
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.Episode
import com.yallapps.yalltv.domain.model.EpisodesLoadResult
import com.yallapps.yalltv.domain.model.Movie
import com.yallapps.yalltv.domain.model.ParentalCategory
import com.yallapps.yalltv.domain.model.ParentalSettings
import com.yallapps.yalltv.domain.model.PinCheck
import com.yallapps.yalltv.domain.model.PinError
import com.yallapps.yalltv.domain.model.CatalogueKind
import com.yallapps.yalltv.domain.model.ManagedCategory
import com.yallapps.yalltv.domain.model.GuideChannel
import com.yallapps.yalltv.domain.model.SourceDiagnostics
import com.yallapps.yalltv.domain.model.StreamCheckResult
import com.yallapps.yalltv.domain.model.PlayableInfo
import com.yallapps.yalltv.domain.model.ProfilePreferences
import com.yallapps.yalltv.domain.model.Profile
import com.yallapps.yalltv.domain.model.ProfileEditResult
import com.yallapps.yalltv.domain.model.ProfileError
import com.yallapps.yalltv.domain.model.Programme
import com.yallapps.yalltv.domain.model.ProgrammeMatch
import com.yallapps.yalltv.domain.model.Series
import com.yallapps.yalltv.domain.model.VodCategory
import com.yallapps.yalltv.domain.model.VodSearchResults
import com.yallapps.yalltv.domain.model.WatchProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** User-provided sources stored on the device. */
interface SourceRepository {
    fun observeSources(): Flow<List<Source>>
    suspend fun count(): Int

    /**
     * Validates the request (URL rules, Xtream login), stores secrets encrypted,
     * saves the source and starts its first import.
     */
    suspend fun add(request: AddSourceRequest): AddSourceResult

    /** Removes the source, its content, favorites, history and stored credentials. */
    suspend fun delete(sourceId: Long)
    suspend fun deleteAll()
}

/** Background import/refresh of sources, observable for progress and diagnostics. */
interface SourceSyncManager {
    fun observe(): Flow<Map<Long, ImportState>>
    fun refresh(sourceId: Long)
    fun cancel(sourceId: Long)
}

interface LiveRepository {
    fun observeCategories(): Flow<List<LiveCategory>>
    fun pagedChannels(filter: ChannelFilter): Flow<PagingData<LiveChannel>>

    /** Ordered ids of [filter], used for channel up/down in the player. */
    suspend fun channelIds(filter: ChannelFilter): List<Long>
    suspend fun channel(channelId: Long): LiveChannel?
    fun observeChannel(channelId: Long): Flow<LiveChannel?>
    fun observeRecent(limit: Int): Flow<List<LiveChannel>>
    fun search(query: String, limit: Int): Flow<SearchResults>
    suspend fun setFavorite(channelId: Long, favorite: Boolean)
    suspend fun markWatched(channelId: Long)
}

/** Builds a playable source at the last moment, so credentials are never stored in URLs we persist. */
interface PlaybackResolver {
    /** @throws com.yallapps.yalltv.domain.model.PlaybackResolutionException */
    suspend fun resolve(channelId: Long): PlaybackSource

    /** @throws com.yallapps.yalltv.domain.model.PlaybackResolutionException */
    suspend fun resolveMovie(movieId: Long): PlaybackSource

    /** @throws com.yallapps.yalltv.domain.model.PlaybackResolutionException */
    suspend fun resolveEpisode(episodeId: Long): PlaybackSource

    /**
     * Replay of [channelId] from [startMillis] to [stopMillis] (a past or on-air programme).
     * @throws com.yallapps.yalltv.domain.model.PlaybackResolutionException
     */
    suspend fun resolveCatchup(channelId: Long, startMillis: Long, stopMillis: Long): PlaybackSource
}

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setReduceMotion(enabled: Boolean)
    suspend fun setThemeMode(mode: com.yallapps.yalltv.domain.model.ThemeMode)
    suspend fun setAccent(accent: com.yallapps.yalltv.domain.model.AccentColor)
    suspend fun setTextSize(size: com.yallapps.yalltv.domain.model.TextSize)
    suspend fun setSimpleMode(profileId: Long, enabled: Boolean)
    suspend fun setLivePause(buffer: com.yallapps.yalltv.domain.model.LivePauseBuffer)
    suspend fun setHomeLayout(profileId: Long, layout: com.yallapps.yalltv.domain.model.HomeLayout)
    suspend fun setDns(provider: com.yallapps.yalltv.domain.model.DnsProvider)
    suspend fun setMemorySaver(enabled: Boolean)
    suspend fun setExtraGuide(sourceId: Long, location: String?)
    suspend fun setPhoneRemote(enabled: Boolean)
    suspend fun clear()
}

/** Disk space used by the app and cache clean-up. */
interface StorageRepository {
    suspend fun usage(): com.yallapps.yalltv.domain.model.StorageUsage
    suspend fun clearImages()

    /** Update packages and other temporary files; never downloads, the library or a live pause in use. */
    suspend fun clearTemporary()
}

/** Encrypted at rest (Android Keystore). Values must never be logged. */
interface CredentialRepository {
    suspend fun store(ref: String, credentials: SourceCredentials)
    suspend fun get(ref: String): SourceCredentials?
    suspend fun remove(ref: String)
    suspend fun clear()
}

/** Movies, series and episodes from the user's sources, with resume points and history. */
interface VodRepository {
    fun observeMovieCategories(): Flow<List<VodCategory>>
    fun observeSeriesCategories(): Flow<List<VodCategory>>
    fun pagedMovies(categoryId: Long?, filter: com.yallapps.yalltv.domain.model.VodFilter = com.yallapps.yalltv.domain.model.VodFilter()): Flow<PagingData<Movie>>
    fun pagedSeries(categoryId: Long?, filter: com.yallapps.yalltv.domain.model.VodFilter = com.yallapps.yalltv.domain.model.VodFilter()): Flow<PagingData<Series>>
    fun observeMovie(movieId: Long): Flow<Movie?>

    /** Fetches missing details (plot, duration) from the source when it offers them; best effort. */
    suspend fun loadMovieDetails(movieId: Long)
    fun observeSeries(seriesId: Long): Flow<Series?>
    fun observeEpisodes(seriesId: Long): Flow<List<Episode>>

    /** Loads episodes when the source provides them on demand (Xtream); no-op for playlists. */
    suspend fun loadEpisodes(seriesId: Long, force: Boolean = false): EpisodesLoadResult
    suspend fun nextEpisode(episodeId: Long): Episode?
    suspend fun playableInfo(type: ContentType, contentId: Long): PlayableInfo?
    fun observeContinueWatching(limit: Int): Flow<List<ContinueWatchingItem>>

    // Home discovery rows: never items of locked, adult or hidden categories, whatever the profile.

    /** Most recent releases (by year), best rated first within a year; only titles with a poster. */
    fun observeNewMovies(limit: Int): Flow<List<Movie>>
    fun observeTopMovies(limit: Int): Flow<List<Movie>>
    fun observeTopSeries(limit: Int): Flow<List<Series>>

    /** Best rated movies of the given categories (a genre detected in their names). */
    fun observeMoviesIn(categoryIds: List<Long>, limit: Int): Flow<List<Movie>>
    suspend fun saveProgress(type: ContentType, contentId: Long, positionMillis: Long, durationMillis: Long)
    suspend fun progress(type: ContentType, contentId: Long): WatchProgress?
    suspend fun clearProgress(type: ContentType, contentId: Long)
    fun search(query: String, limit: Int): Flow<VodSearchResults>
}

/** XMLTV programme guide. */
interface EpgRepository {
    fun observeStates(): Flow<Map<Long, EpgSyncState>>
    fun refresh(sourceId: Long)

    /** Sets (or clears with null) a user XMLTV URL / file for a source, then refreshes the guide. */
    suspend fun setCustomGuide(sourceId: Long, location: String?): EpgOverrideError?

    /** Sets (or clears with null) an additional XMLTV URL that completes channels without programmes, then refreshes. */
    suspend fun setExtraGuide(sourceId: Long, location: String?): EpgOverrideError?
    fun observeExtraGuides(): Flow<Map<Long, String>>
    fun observeSchedule(channelId: Long, fromMillis: Long, toMillis: Long): Flow<List<Programme>>
    fun search(query: String, nowMillis: Long, limit: Int): Flow<List<ProgrammeMatch>>
}

/** Viewer profiles of this device; the active one scopes favorites, history and resume points. */
interface ProfileRepository {
    fun observeProfiles(): Flow<List<Profile>>
    fun observeActive(): Flow<Profile>
    suspend fun create(name: String, isKid: Boolean, colorIndex: Int): ProfileEditResult
    suspend fun update(profileId: Long, name: String, isKid: Boolean, colorIndex: Int): ProfileEditResult

    /** Deletes a profile and its personal data. The last profile cannot be deleted. */
    suspend fun delete(profileId: Long): ProfileError?
    suspend fun switchTo(profileId: Long)
}

/** What parental controls say about playing content of a category. */
enum class ParentalAccess {
    ALLOWED,

    /** Restricted content: the PIN must be entered first. */
    PIN_REQUIRED,

    /** Restricted content in a kids profile while no PIN exists to unlock it. */
    BLOCKED,
}

/**
 * Parental controls: PIN (hashed in the encrypted store), locked categories, adult-content filter.
 * Kids profiles never see restricted content; other profiles need the PIN to play it.
 */
interface ParentalRepository {
    fun observeSettings(): Flow<ParentalSettings>
    fun observeCategories(): Flow<List<ParentalCategory>>

    /** True while the PIN was entered recently (or when no PIN is set). */
    val unlocked: StateFlow<Boolean>

    /** Checks the PIN; success unlocks the session for [com.yallapps.yalltv.domain.model.PinRules.UNLOCK_MILLIS]. */
    suspend fun verify(pin: String): PinCheck
    fun lockSession()

    /** Setting or changing the PIN requires an unlocked session when a PIN already exists. */
    suspend fun setPin(newPin: String): PinError?
    suspend fun removePin(): PinError?
    suspend fun setHideAdult(hide: Boolean): PinError?
    suspend fun setCategoryLocked(categoryId: Long, locked: Boolean): PinError?

    /** [categoryId] null = uncategorised content, never restricted. */
    suspend fun accessFor(categoryId: Long?): ParentalAccess
}

/** Per-profile personalisation: category layout, player defaults, start screen. */
interface PersonalizationRepository {
    fun observePreferences(): Flow<ProfilePreferences>
    suspend fun updatePreferences(transform: (ProfilePreferences) -> ProfilePreferences)
    fun observeCategories(kind: CatalogueKind): Flow<List<ManagedCategory>>
    suspend fun setCategoryHidden(categoryId: Long, hidden: Boolean)

    /** Moves a category up (negative [delta]) or down in the active profile's order. */
    suspend fun moveCategory(kind: CatalogueKind, categoryId: Long, delta: Int)

    /** Back to the provider's order, nothing hidden. */
    suspend fun resetCategories(kind: CatalogueKind)
}

/** Source health and on-demand stream checks. Stream URLs are never logged or displayed. */
interface DiagnosticsRepository {
    fun observe(sourceId: Long): Flow<SourceDiagnostics?>

    /** Tests up to [limit] live streams spread over the source (parental rules apply). */
    suspend fun checkStreams(sourceId: Long, limit: Int, onProgress: (done: Int, total: Int) -> Unit): StreamCheckResult

    /** Asks the provider for the account status (Xtream sources only). */
    suspend fun subscription(sourceId: Long): com.yallapps.yalltv.domain.model.SubscriptionResult
}

/** Manual guide mapping for channels the automatic matching missed or got wrong. */
interface GuideMappingRepository {
    fun observeGuideChannels(channelId: Long, query: String, limit: Int): Flow<List<GuideChannel>>

    /** XMLTV id chosen by the user for this channel, null when automatic. */
    fun observeMapping(channelId: Long): Flow<String?>

    /** [epgChannelId] null = back to automatic matching. */
    suspend fun setMapping(channelId: Long, epgChannelId: String?)
}
