package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.data.sync.smbPlaybackUrl
import com.yallapps.yalltv.core.data.sync.SMB_FILE_PREFIX
import com.yallapps.yalltv.core.data.sync.toJellyfinSession
import com.yallapps.yalltv.core.data.sync.JELLYFIN_ITEM_PREFIX
import com.yallapps.yalltv.core.data.sync.STALKER_CMD_PREFIX
import com.yallapps.yalltv.data.stalker.StalkerClient
import com.yallapps.yalltv.data.stalker.StalkerCredentials
import com.yallapps.yalltv.data.stalker.StalkerException
import com.yallapps.yalltv.core.database.dao.LiveDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.dao.VodDao
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.data.xtream.XtreamCredentials
import com.yallapps.yalltv.domain.model.CatchupType
import com.yallapps.yalltv.domain.model.PlaybackResolutionError
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.domain.model.PlaybackSource
import com.yallapps.yalltv.domain.model.StreamFormat
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.ParentalAccess
import com.yallapps.yalltv.domain.repository.ParentalRepository
import com.yallapps.yalltv.domain.repository.PlaybackResolver
import javax.inject.Inject

class DefaultPlaybackResolver @Inject constructor(
    private val liveDao: LiveDao,
    private val sourceDao: SourceDao,
    private val credentialRepository: CredentialRepository,
    private val xtreamClient: XtreamClient,
    private val vodDao: VodDao,
    private val parental: ParentalRepository,
    /** Null in tests that do not play Stalker channels. */
    private val stalkerClient: StalkerClient? = null,
    /** Null in tests that do not play media server items. */
    private val jellyfinClient: com.yallapps.yalltv.data.jellyfin.JellyfinClient? = null,
) : PlaybackResolver {

    override suspend fun resolve(channelId: Long): PlaybackSource {
        val channel = liveDao.channelEntity(channelId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
        requireParentalAccess(channel.categoryId)
        val streamId = channel.xtreamStreamId
        if (streamId != null) {
            val source = sourceDao.get(channel.sourceId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
            val secret = source.credentialRef?.let { credentialRepository.get(it) }
                ?: throw PlaybackResolutionException(PlaybackResolutionError.MISSING_CREDENTIALS)
            val extension = channel.containerExtension ?: "ts"
            return PlaybackSource(
                url = xtreamClient.liveStreamUrl(XtreamCredentials(source.location, secret.username, secret.password), streamId, extension),
                format = if (extension.equals("m3u8", ignoreCase = true)) StreamFormat.HLS else StreamFormat.OTHER,
                userAgent = null,
                referrer = null,
            )
        }
        val url = channel.streamUrl ?: throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
        if (url.startsWith(STALKER_CMD_PREFIX)) return stalkerSource(channel.sourceId, url.removePrefix(STALKER_CMD_PREFIX))
        return PlaybackSource(url = url, format = formatOf(url), userAgent = channel.userAgent, referrer = channel.referrer)
    }

    /** Stalker portals hand out short-lived links: one is requested for each playback. */
    private suspend fun stalkerSource(sourceId: Long, cmd: String): PlaybackSource {
        val client = stalkerClient ?: throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
        val source = sourceDao.get(sourceId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
        val secret = source.credentialRef?.let { credentialRepository.get(it) }
            ?: throw PlaybackResolutionException(PlaybackResolutionError.MISSING_CREDENTIALS)
        val link = try {
            client.createLink(StalkerCredentials(source.location, secret.username), cmd)
        } catch (_: StalkerException) {
            throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
        }
        return PlaybackSource(url = link, format = formatOf(link), userAgent = null, referrer = null)
    }

    override suspend fun resolveCatchup(channelId: Long, startMillis: Long, stopMillis: Long): PlaybackSource {
        val channel = liveDao.channelEntity(channelId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
        requireParentalAccess(channel.categoryId)
        val type = channel.catchupType?.let { name -> CatchupType.entries.firstOrNull { it.name == name } }
        if (type == null || channel.catchupDays <= 0 || stopMillis <= startMillis) {
            throw PlaybackResolutionException(PlaybackResolutionError.CATCHUP_UNAVAILABLE)
        }
        val now = System.currentTimeMillis()
        val streamId = channel.xtreamStreamId
        if (type == CatchupType.XTREAM && streamId != null) {
            val source = sourceDao.get(channel.sourceId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
            val secret = source.credentialRef?.let { credentialRepository.get(it) }
                ?: throw PlaybackResolutionException(PlaybackResolutionError.MISSING_CREDENTIALS)
            val credentials = XtreamCredentials(source.location, secret.username, secret.password)
            // The panel reads the start time in its own zone; without an answer the device zone is the best guess.
            val zone = try {
                xtreamClient.authenticate(credentials).serverTimeZone
            } catch (_: com.yallapps.yalltv.data.xtream.XtreamException) {
                null
            }
            // An on-air programme is replayed up to now; the panel cannot serve the future.
            val end = minOf(stopMillis, now)
            val minutes = ((end - startMillis + 59_999) / 60_000).toInt().coerceAtLeast(1)
            return PlaybackSource(
                url = xtreamClient.timeshiftUrl(credentials, streamId, startMillis, minutes, zone),
                format = StreamFormat.OTHER,
                userAgent = null,
                referrer = null,
            )
        }
        val live = channel.streamUrl ?: throw PlaybackResolutionException(PlaybackResolutionError.CHANNEL_NOT_FOUND)
        val url = CatchupUrls.m3u(type, live, channel.catchupSource, startMillis, stopMillis, now)
            ?: throw PlaybackResolutionException(PlaybackResolutionError.CATCHUP_UNAVAILABLE)
        return PlaybackSource(url = url, format = formatOf(url), userAgent = channel.userAgent, referrer = channel.referrer)
    }

    override suspend fun resolveMovie(movieId: Long): PlaybackSource {
        val movie = vodDao.movieEntity(movieId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CONTENT_NOT_FOUND)
        requireParentalAccess(movie.categoryId)
        return resolveVod(movie.sourceId, movie.xtreamStreamId, movie.containerExtension, movie.streamUrl, movie.userAgent, movie.referrer, episode = false)
    }

    override suspend fun resolveEpisode(episodeId: Long): PlaybackSource {
        val episode = vodDao.episodeEntity(episodeId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CONTENT_NOT_FOUND)
        requireParentalAccess(vodDao.seriesEntity(episode.seriesId)?.categoryId)
        return resolveVod(episode.sourceId, episode.xtreamEpisodeId, episode.containerExtension, episode.streamUrl, episode.userAgent, episode.referrer, episode = true)
    }

    // Restricted categories need the parental PIN; kids profiles cannot play them without one.
    private suspend fun requireParentalAccess(categoryId: Long?) {
        when (parental.accessFor(categoryId)) {
            ParentalAccess.ALLOWED -> Unit
            ParentalAccess.PIN_REQUIRED -> throw PlaybackResolutionException(PlaybackResolutionError.PARENTAL_PIN_REQUIRED)
            ParentalAccess.BLOCKED -> throw PlaybackResolutionException(PlaybackResolutionError.PARENTAL_BLOCKED)
        }
    }

    private suspend fun resolveVod(
        sourceId: Long,
        xtreamId: Long?,
        extension: String?,
        streamUrl: String?,
        userAgent: String?,
        referrer: String?,
        episode: Boolean,
    ): PlaybackSource {
        if (xtreamId != null) {
            val source = sourceDao.get(sourceId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CONTENT_NOT_FOUND)
            val secret = source.credentialRef?.let { credentialRepository.get(it) }
                ?: throw PlaybackResolutionException(PlaybackResolutionError.MISSING_CREDENTIALS)
            val credentials = XtreamCredentials(source.location, secret.username, secret.password)
            val ext = extension?.takeIf { it.isNotBlank() } ?: "mp4"
            val url = if (episode) xtreamClient.episodeUrl(credentials, xtreamId, ext) else xtreamClient.movieUrl(credentials, xtreamId, ext)
            return PlaybackSource(url = url, format = formatOf(url), userAgent = null, referrer = null)
        }
        val url = streamUrl ?: throw PlaybackResolutionException(PlaybackResolutionError.CONTENT_NOT_FOUND)
        if (url.startsWith(SMB_FILE_PREFIX)) {
            val source = sourceDao.get(sourceId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CONTENT_NOT_FOUND)
            return PlaybackSource(url = smbPlaybackUrl(sourceId, source.location, url.removePrefix(SMB_FILE_PREFIX)), format = StreamFormat.OTHER, userAgent = null, referrer = null)
        }
        if (url.startsWith(JELLYFIN_ITEM_PREFIX)) {
            val client = jellyfinClient ?: throw PlaybackResolutionException(PlaybackResolutionError.CONTENT_NOT_FOUND)
            val source = sourceDao.get(sourceId) ?: throw PlaybackResolutionException(PlaybackResolutionError.CONTENT_NOT_FOUND)
            val session = source.credentialRef?.let { credentialRepository.get(it) }?.toJellyfinSession(source.location)
                ?: throw PlaybackResolutionException(PlaybackResolutionError.MISSING_CREDENTIALS)
            return PlaybackSource(url = client.streamUrl(session, url.removePrefix(JELLYFIN_ITEM_PREFIX)), format = StreamFormat.OTHER, userAgent = null, referrer = null)
        }
        return PlaybackSource(url = url, format = formatOf(url), userAgent = userAgent, referrer = referrer)
    }

    internal companion object {
        fun formatOf(url: String): StreamFormat {
            val path = url.substringBefore('?').substringBefore('#').lowercase()
            return if (path.endsWith(".m3u8") || path.endsWith(".m3u") || "/hls/" in path) StreamFormat.HLS else StreamFormat.OTHER
        }
    }
}
