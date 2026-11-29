package com.yallapps.yalltv.core.player.timeshift

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.domain.model.PlaybackSource
import com.yallapps.yalltv.domain.model.StreamFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject

/**
 * Live pause for MPEG-TS streams (HLS already keeps a seekable window on the server).
 * While paused, the stream keeps being recorded to a circular buffer in the app cache; playback
 * then resumes from the buffer, behind live, until the user goes back to live.
 */
@OptIn(UnstableApi::class)
class TimeshiftRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val buildInfo: AppBuildInfo,
) {
    private val dir get() = File(context.cacheDir, "timeshift")

    fun supports(source: PlaybackSource): Boolean = source.format != StreamFormat.HLS

    /** Buffer size that fits on the device for the requested [maxBytes]; 0 when there is not enough free space. */
    fun capacityFor(maxBytes: Long): Long {
        if (maxBytes <= 0) return 0
        val free = dir.apply { mkdirs() }.usableSpace - RESERVED_BYTES
        val capacity = minOf(maxBytes, free)
        return if (capacity < MIN_BYTES) 0 else capacity
    }

    /** Starts recording [source]; the caller must have stopped its own connection first (one-connection providers). */
    fun start(source: PlaybackSource, maxBytes: Long, scope: CoroutineScope): TimeshiftSession {
        val buffer = TimeshiftBuffer(dir, maxBytes)
        val job = scope.launch(Dispatchers.IO) { record(source, buffer) }
        return TimeshiftSession(buffer, job)
    }

    private suspend fun record(source: PlaybackSource, buffer: TimeshiftBuffer) {
        val request = Request.Builder()
            .url(source.url)
            .header("User-Agent", source.userAgent ?: "YallTV/${buildInfo.versionName} (Android)")
            .apply { source.referrer?.let { header("Referer", it) } }
            .build()
        var failures = 0
        val chunk = ByteArray(READ_BYTES)
        val job = currentCoroutineContext()[Job]
        while (job?.isActive != false && failures < MAX_FAILURES) {
            val call = httpClient.newCall(request)
            val cancel = job?.invokeOnCompletion { call.cancel() }
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        failures++
                        return@use
                    }
                    val input = response.body?.byteStream() ?: return@use
                    while (true) {
                        val read = input.read(chunk)
                        if (read < 0) break
                        if (read > 0) {
                            buffer.write(chunk, 0, read)
                            failures = 0
                        }
                    }
                }
            } catch (_: java.io.IOException) {
                failures++
            } finally {
                cancel?.dispose()
            }
            if (job?.isActive == false) break
            delay(RETRY_DELAY_MS)
        }
        buffer.finish()
    }

    private companion object {
        const val RESERVED_BYTES = 512L * 1024 * 1024
        const val MIN_BYTES = 64L * 1024 * 1024
        const val READ_BYTES = 64 * 1024
        const val MAX_FAILURES = 3
        const val RETRY_DELAY_MS = 1_000L
    }
}

/** One live pause: the recording job and its buffer. [stop] deletes the recording. */
@OptIn(UnstableApi::class)
class TimeshiftSession internal constructor(private val buffer: TimeshiftBuffer, private val job: Job) {

    /** How far behind live playback is (or will be, once resumed). */
    val delayMillis: Long get() = buffer.delayMillis()

    /** Plays the recording from where the reader stands. */
    fun mediaSource(): MediaSource {
        val item = MediaItem.Builder().setUri(Uri.parse("timeshift://live")).setMimeType(MimeTypes.VIDEO_MP2T).build()
        return ProgressiveMediaSource.Factory { BufferDataSource(buffer) }.createMediaSource(item)
    }

    fun stop() {
        job.cancel()
        buffer.close()
    }
}

/** Reads the buffer sequentially; the stream has no known length and cannot be seeked. */
@OptIn(UnstableApi::class)
private class BufferDataSource(private val buffer: TimeshiftBuffer) : BaseDataSource(/* isNetwork = */ false) {
    private var uri: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        transferStarted(dataSpec)
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = this.buffer.reader.read(buffer, offset, length)
        if (read < 0) return C.RESULT_END_OF_INPUT
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        if (uri != null) transferEnded()
        uri = null
    }
}
