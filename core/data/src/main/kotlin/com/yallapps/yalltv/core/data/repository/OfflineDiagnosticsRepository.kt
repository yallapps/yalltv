package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.core.data.sync.await
import com.yallapps.yalltv.core.database.dao.DiagnosticsDao
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.dao.SourceStatsRow
import com.yallapps.yalltv.domain.model.ImportReportCodec
import com.yallapps.yalltv.domain.model.PlaybackResolutionError
import com.yallapps.yalltv.domain.model.PlaybackResolutionException
import com.yallapps.yalltv.domain.model.PlaybackSource
import com.yallapps.yalltv.domain.model.SourceDiagnostics
import com.yallapps.yalltv.domain.model.StreamCheckResult
import com.yallapps.yalltv.domain.model.StreamFailure
import com.yallapps.yalltv.domain.model.StreamFormat
import com.yallapps.yalltv.domain.model.StreamProblem
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.data.xtream.XtreamCredentials
import com.yallapps.yalltv.domain.model.SourceType
import com.yallapps.yalltv.domain.model.SubscriptionInfo
import com.yallapps.yalltv.domain.model.SubscriptionResult
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.DiagnosticsRepository
import com.yallapps.yalltv.domain.repository.PlaybackResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

class OfflineDiagnosticsRepository @Inject constructor(
    private val diagnosticsDao: DiagnosticsDao,
    private val sourceDao: SourceDao,
    private val playbackResolver: PlaybackResolver,
    private val httpClient: OkHttpClient,
    @Dispatcher(YallDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
    private val credentialRepository: CredentialRepository,
    private val xtreamClient: XtreamClient,
) : DiagnosticsRepository {

    override suspend fun subscription(sourceId: Long): SubscriptionResult = withContext(ioDispatcher) {
        val source = sourceDao.get(sourceId) ?: return@withContext SubscriptionResult.Failed
        if (source.type != SourceType.XTREAM.name) return@withContext SubscriptionResult.NotAvailable
        val secret = source.credentialRef?.let { credentialRepository.get(it) } ?: return@withContext SubscriptionResult.Failed
        try {
            val account = xtreamClient.authenticate(XtreamCredentials(source.location, secret.username, secret.password))
            SubscriptionResult.Info(
                SubscriptionInfo(
                    status = account.status,
                    expiresAtEpochMillis = account.expiresAtEpochMillis,
                    isTrial = account.isTrial,
                    activeConnections = account.activeConnections,
                    maxConnections = account.maxConnections,
                ),
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            SubscriptionResult.Failed
        }
    }

    private val checkClient: OkHttpClient by lazy {
        httpClient.newBuilder().callTimeout(CHECK_TIMEOUT_SECONDS, TimeUnit.SECONDS).build()
    }

    override fun observe(sourceId: Long): Flow<SourceDiagnostics?> = combine(
        diagnosticsDao.observeStats(sourceId),
        sourceDao.observeAll().map { sources -> sources.firstOrNull { it.id == sourceId }?.lastReport },
    ) { stats, report -> stats?.toDomain(sourceId, report) }

    override suspend fun checkStreams(sourceId: Long, limit: Int, onProgress: (Int, Int) -> Unit): StreamCheckResult = coroutineScope {
        val total = diagnosticsDao.liveCount(sourceId)
        val step = (total / limit.coerceAtLeast(1)).coerceAtLeast(1)
        val sample = diagnosticsDao.sampleChannels(sourceId, step, limit)
        val done = AtomicInteger(0)
        val working = AtomicInteger(0)
        val skipped = AtomicInteger(0)
        val permits = Semaphore(PARALLEL_CHECKS)
        onProgress(0, sample.size)
        val failures = sample.map { channel ->
            async {
                permits.withPermit {
                    val source = try {
                        playbackResolver.resolve(channel.id)
                    } catch (e: PlaybackResolutionException) {
                        skipped.incrementAndGet()
                        onProgress(done.incrementAndGet(), sample.size)
                        return@withPermit null
                    }
                    val problem = check(source)
                    onProgress(done.incrementAndGet(), sample.size)
                    if (problem == null) {
                        working.incrementAndGet()
                        null
                    } else {
                        StreamFailure(channel.name, problem)
                    }
                }
            }
        }.awaitAll().filterNotNull()
        StreamCheckResult(checked = sample.size - skipped.get(), working = working.get(), failures = failures, skipped = skipped.get())
    }

    /** Downloads the first bytes of a stream; null when it looks playable. */
    private suspend fun check(source: PlaybackSource): StreamProblem? = withContext(ioDispatcher) {
        val request = Request.Builder()
            .url(source.url)
            .header("Range", "bytes=0-$PROBE_BYTES")
            .apply {
                source.userAgent?.let { header("User-Agent", it) }
                source.referrer?.let { header("Referer", it) }
            }
            .build()
        try {
            checkClient.newCall(request).await().use { response ->
                when {
                    response.code == 401 || response.code == 403 -> StreamProblem.ACCESS_DENIED
                    response.code == 404 || response.code == 410 -> StreamProblem.NOT_FOUND
                    response.code >= 500 -> StreamProblem.SERVER_ERROR
                    !response.isSuccessful -> StreamProblem.UNREACHABLE
                    else -> {
                        val contentType = response.header("Content-Type").orEmpty().lowercase()
                        val head = response.body?.source()?.let { body ->
                            body.request(HLS_HEADER.length.toLong())
                            body.buffer.snapshot().utf8()
                        }.orEmpty()
                        when {
                            "text/html" in contentType -> StreamProblem.NOT_A_STREAM
                            source.format == StreamFormat.HLS && !head.trimStart().startsWith(HLS_HEADER) -> StreamProblem.NOT_A_STREAM
                            else -> null
                        }
                    }
                }
            }
        } catch (e: InterruptedIOException) {
            StreamProblem.TIMEOUT
        } catch (e: IOException) {
            StreamProblem.UNREACHABLE
        } catch (e: IllegalArgumentException) {
            StreamProblem.UNREACHABLE
        }
    }

    private companion object {
        const val PARALLEL_CHECKS = 4
        const val CHECK_TIMEOUT_SECONDS = 8L
        const val PROBE_BYTES = 2047
        const val HLS_HEADER = "#EXTM3U"
    }
}

private fun SourceStatsRow.toDomain(sourceId: Long, report: String?) = SourceDiagnostics(
    sourceId = sourceId,
    lastReport = ImportReportCodec.decode(report),
    liveChannels = liveChannels,
    withoutLogo = withoutLogo,
    withoutGuide = withoutGuide,
    withoutCategory = withoutCategory,
    liveCategories = liveCategories,
    emptyCategories = emptyCategories,
    movies = movies,
    series = series,
    episodes = episodes,
    guideChannels = guideChannels,
    programmes = programmes,
)
