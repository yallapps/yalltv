package com.yallapps.yalltv.core.data.sync

import android.util.Xml
import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.core.database.TransactionRunner
import com.yallapps.yalltv.core.database.dao.EpgDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.entity.EpgChannelEntity
import com.yallapps.yalltv.core.database.entity.ProgrammeEntity
import com.yallapps.yalltv.core.database.entity.SourceEntity
import com.yallapps.yalltv.data.epg.XmltvFormatException
import com.yallapps.yalltv.data.epg.XmltvParser
import com.yallapps.yalltv.data.epg.XmltvSummary
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.data.xtream.XtreamCredentials
import com.yallapps.yalltv.domain.model.ChannelMatchKey
import com.yallapps.yalltv.domain.model.EpgSyncState
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.SearchText
import com.yallapps.yalltv.domain.model.SourceType
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads and stores XMLTV guides, one job per source, with the same generation switch as
 * playlist imports: a failed refresh keeps the previous guide.
 *
 * Guide location, by priority: the user's custom URL/file, the Xtream server's `xmltv.php`, then
 * the `url-tvg` announced by the playlist. An additional guide, when set, completes channels the main guide leaves
 * without programmes. Only a time window around now is stored.
 */
@Singleton
class DefaultEpgSyncManager @Inject constructor(
    @ApplicationScope private val scope: CoroutineScope,
    @Dispatcher(YallDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    private val transaction: TransactionRunner,
    private val sourceDao: SourceDao,
    private val epgDao: EpgDao,
    private val fetcher: PlaylistFetcher,
    private val xtreamClient: XtreamClient,
    private val credentialRepository: CredentialRepository,
    private val clock: Clock,
    /** Additional guides (Settings of a source); null in tests that do not exercise them. */
    private val userPreferences: UserPreferencesRepository? = null,
) {
    private val states = MutableStateFlow<Map<Long, EpgSyncState>>(emptyMap())
    private val jobs = ConcurrentHashMap<Long, Job>()

    fun observe(): Flow<Map<Long, EpgSyncState>> = states

    fun refresh(sourceId: Long) {
        if (jobs[sourceId]?.isActive == true) return
        states.update { it + (sourceId to EpgSyncState.Running) }
        val job = scope.launch(ioDispatcher) { run(sourceId) }
        job.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                states.update { map -> if (map[sourceId] == EpgSyncState.Running) map - sourceId else map }
            }
        }
        jobs[sourceId] = job
    }

    /** Refreshes the guide when it was never loaded or is older than [STALE_AFTER_MILLIS]. */
    fun refreshIfStale(sourceId: Long) {
        scope.launch(ioDispatcher) {
            val source = sourceDao.get(sourceId) ?: return@launch
            val syncedAt = source.epgSyncedAtEpochMillis
            if (syncedAt == null || clock.nowEpochMillis() - syncedAt > STALE_AFTER_MILLIS) refresh(sourceId)
        }
    }

    fun forget(sourceId: Long) {
        jobs.remove(sourceId)?.cancel()
        states.update { it - sourceId }
    }

    private suspend fun run(sourceId: Long) {
        var generation: Int? = null
        try {
            val source = sourceDao.get(sourceId) ?: return states.update { it - sourceId }
            val main = guideLocation(source)
            val extra = extraGuide(sourceId)
            if (main == null && extra == null) {
                states.update { it + (sourceId to EpgSyncState.NoGuide) }
                return
            }
            val newGeneration = source.epgGeneration + 1
            generation = newGeneration
            discard(sourceId, newGeneration)
            val budget = ProgrammeBudget()
            val primary = importGuide(main ?: extra!!, sourceId, newGeneration, budget, filter = null)
            val summary = primary.summary
            if (summary.channels == 0 && summary.programmes == 0 && summary.outOfWindow == 0) throw ImportFailure(ImportError.NOT_A_GUIDE)
            if (main != null && extra != null) completeWith(extra, sourceId, newGeneration, budget, primary)
            val matched = transaction {
                epgDao.activate(sourceId, newGeneration, clock.nowEpochMillis())
                epgDao.deleteProgrammesExcept(sourceId, newGeneration)
                epgDao.deleteChannelsExcept(sourceId, newGeneration)
                // Re-read: a playlist import may have switched generations meanwhile.
                val liveGeneration = sourceDao.get(sourceId)?.activeGeneration ?: source.activeGeneration
                epgDao.matchChannels(sourceId, newGeneration, liveGeneration)
                epgDao.matchedChannelCount(sourceId, liveGeneration)
            }
            states.update { it + (sourceId to EpgSyncState.Succeeded(summary.channels, summary.programmes, matched)) }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { generation?.let { discard(sourceId, it) } }
            throw e
        } catch (e: ImportFailure) {
            fail(sourceId, generation, e.error)
        } catch (e: XmltvFormatException) {
            fail(sourceId, generation, ImportError.NOT_A_GUIDE)
        } catch (e: PlaylistTooLargeException) {
            fail(sourceId, generation, ImportError.TOO_LARGE)
        } catch (e: IOException) {
            fail(sourceId, generation, ImportError.NETWORK)
        } catch (e: android.database.SQLException) {
            fail(sourceId, generation, ImportError.STORAGE)
        } finally {
            currentCoroutineContext()[Job]?.let { jobs.remove(sourceId, it) }
        }
    }

    /** Programmes stored over all the guides of one refresh. */
    private class ProgrammeBudget(var stored: Int = 0)

    /** What a guide brought: XMLTV channel id -> (normalized name, match key) entries, and ids with programmes. */
    private class GuidePart(
        val summary: XmltvSummary,
        val channels: Map<String, List<Pair<String, String?>>>,
        val withProgrammes: Set<String>,
    )

    /** Channels an additional guide must not bring again: ids, names and match keys the main guide already covers. */
    private class Covered(val ids: Set<String>, val names: Set<String>, val keys: Set<String>)

    private suspend fun importGuide(location: String, sourceId: Long, generation: Int, budget: ProgrammeBudget, filter: Covered?): GuidePart {
        val now = clock.nowEpochMillis()
        val parser = XmltvParser(windowStart = now - KEEP_PAST_MILLIS, windowEnd = now + KEEP_FUTURE_MILLIS)
        val channels = ArrayList<EpgChannelEntity>(BATCH_SIZE)
        val programmes = ArrayList<ProgrammeEntity>(BATCH_SIZE)
        val seen = HashMap<String, List<Pair<String, String?>>>()
        val withProgrammes = HashSet<String>()
        val stream = if (location.startsWith("content://")) fetcher.openFile(location) else fetcher.openUrl(location)
        val summary = stream.use {
            parser.parse(
                Xml.newPullParser(),
                it.bytes,
                onChannel = { channel ->
                    if (filter != null && channel.id in filter.ids) return@parse
                    val names = channel.displayNames.ifEmpty { listOf(channel.id) }
                    val entries = names.map { SearchText.normalize(it) to ChannelMatchKey.of(it) }
                        .filter { it.first.isNotEmpty() }
                        .distinctBy { it.first }
                        .filter { (name, key) -> filter == null || (name !in filter.names && (key == null || key !in filter.keys)) }
                    if (entries.isEmpty()) return@parse
                    seen[channel.id] = entries
                    entries.forEach { (name, key) -> channels += EpgChannelEntity(sourceId, generation, channel.id, name, key) }
                    if (channels.size >= BATCH_SIZE) {
                        epgDao.insertChannels(channels)
                        channels.clear()
                    }
                },
                onProgramme = { programme ->
                    if (filter != null && programme.channelId !in seen) return@parse
                    if (++budget.stored > MAX_PROGRAMMES) throw ImportFailure(ImportError.TOO_LARGE)
                    withProgrammes += programme.channelId
                    programmes += ProgrammeEntity(
                        sourceId = sourceId,
                        generation = generation,
                        epgChannelId = programme.channelId,
                        startAt = programme.startMillis,
                        stopAt = programme.stopMillis,
                        title = programme.title,
                        normalizedTitle = SearchText.normalize(programme.title),
                        subtitle = programme.subtitle,
                        description = programme.description,
                        category = programme.category,
                    )
                    if (programmes.size >= BATCH_SIZE) {
                        epgDao.insertProgrammes(programmes)
                        programmes.clear()
                    }
                },
            )
        }
        if (channels.isNotEmpty()) epgDao.insertChannels(channels)
        if (programmes.isNotEmpty()) epgDao.insertProgrammes(programmes)
        return GuidePart(summary, seen, withProgrammes)
    }

    /**
     * Adds what the additional guide has for channels the main guide leaves without programmes. Main-guide channels
     * without programmes are dropped first so channel matching picks the additional guide's entry. Best effort: an
     * unreachable or broken additional guide never fails the refresh.
     */
    private suspend fun completeWith(location: String, sourceId: Long, generation: Int, budget: ProgrammeBudget, primary: GuidePart) {
        val empty = primary.channels.keys - primary.withProgrammes
        empty.chunked(SQL_CHUNK).forEach { epgDao.deleteChannelIds(sourceId, generation, it) }
        val covered = primary.withProgrammes.filter { it in primary.channels }
        val entries = covered.flatMap { primary.channels[it].orEmpty() }
        val filter = Covered(primary.channels.keys - empty, entries.map { it.first }.toSet(), entries.mapNotNull { it.second }.toSet())
        try {
            importGuide(location, sourceId, generation, budget, filter)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
        } catch (_: XmltvFormatException) {
        } catch (_: PlaylistTooLargeException) {
        } catch (e: ImportFailure) {
            if (e.error == ImportError.TOO_LARGE) throw e
        }
    }

    private suspend fun extraGuide(sourceId: Long): String? = userPreferences?.preferences?.first()?.extraGuides?.get(sourceId)

    private suspend fun guideLocation(source: SourceEntity): String? {
        source.epgUrlOverride?.let { return it }
        if (source.type == SourceType.XTREAM.name) {
            val secret = source.credentialRef?.let { credentialRepository.get(it) } ?: return source.epgUrl
            return xtreamClient.xmltvUrl(XtreamCredentials(source.location, secret.username, secret.password))
        }
        return source.epgUrl
    }

    private suspend fun fail(sourceId: Long, generation: Int?, error: ImportError) = withContext(NonCancellable) {
        generation?.let { discard(sourceId, it) }
        epgDao.setError(sourceId, error.name)
        states.update { it + (sourceId to EpgSyncState.Failed(error)) }
    }

    private suspend fun discard(sourceId: Long, generation: Int) {
        epgDao.deleteProgrammesOf(sourceId, generation)
        epgDao.deleteChannelsOf(sourceId, generation)
    }

    companion object {
        const val STALE_AFTER_MILLIS = 12L * 60 * 60 * 1000
        /** A week back, so past programmes stay listed for replay (catch-up). */
        const val KEEP_PAST_MILLIS = com.yallapps.yalltv.domain.model.Catchup.MAX_DAYS * 24L * 60 * 60 * 1000
        const val KEEP_FUTURE_MILLIS = 8L * 24 * 60 * 60 * 1000
        private const val BATCH_SIZE = 1000

        /** Protects storage from pathological guides; ~8 days of 5,000 channels fits easily. */
        private const val MAX_PROGRAMMES = 2_000_000
        private const val SQL_CHUNK = 500
    }
}
