package com.yallapps.yalltv.core.data.sync

import android.content.Context
import androidx.core.net.toUri
import com.yallapps.yalltv.domain.model.ImportError
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.FileNotFoundException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.Reader
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Raised by import steps; carries a user-presentable [error]. Never contains URLs or secrets. */
class ImportFailure(val error: ImportError, cause: Throwable? = null) : Exception(error.name, cause)

/** An open playlist stream with byte-level progress. */
class PlaylistStream(
    private val input: CountingInputStream,
    val totalBytes: Long?,
) : AutoCloseable {
    /** Text access (M3U). Use either [reader] or [bytes], not both. */
    val reader: Reader by lazy { input.bufferedReader(Charsets.UTF_8) }

    /** Raw byte access (XMLTV, possibly gzip-compressed). */
    val bytes: InputStream get() = input
    val bytesRead: Long get() = input.count
    override fun close() = input.close()
}

interface PlaylistFetcher {
    /** @throws ImportFailure */
    suspend fun openUrl(url: String): PlaylistStream

    /** @throws ImportFailure */
    suspend fun openFile(contentUri: String): PlaylistStream
}

class AndroidPlaylistFetcher @Inject constructor(
    private val httpClient: OkHttpClient,
    @ApplicationContext private val context: Context,
) : PlaylistFetcher {

    override suspend fun openUrl(url: String): PlaylistStream {
        val response = try {
            httpClient.newCall(Request.Builder().url(url).build()).await()
        } catch (e: InterruptedIOException) {
            throw ImportFailure(ImportError.TIMEOUT, e)
        } catch (e: IOException) {
            throw ImportFailure(ImportError.NETWORK, e)
        } catch (e: IllegalArgumentException) {
            throw ImportFailure(ImportError.NOT_FOUND, e)
        }
        if (!response.isSuccessful) {
            response.close()
            throw ImportFailure(
                when (response.code) {
                    401, 403 -> ImportError.ACCESS_DENIED
                    404, 410 -> ImportError.NOT_FOUND
                    else -> ImportError.SERVER_ERROR
                },
            )
        }
        val body = response.body ?: throw ImportFailure(ImportError.EMPTY_PLAYLIST)
        val length = body.contentLength().takeIf { it > 0 }
        if (length != null && length > MAX_PLAYLIST_BYTES) {
            response.close()
            throw ImportFailure(ImportError.TOO_LARGE)
        }
        return PlaylistStream(CountingInputStream(body.byteStream(), MAX_PLAYLIST_BYTES), length)
    }

    override suspend fun openFile(contentUri: String): PlaylistStream {
        val uri = contentUri.toUri()
        val stream = try {
            context.contentResolver.openInputStream(uri)
        } catch (e: FileNotFoundException) {
            throw ImportFailure(ImportError.FILE_UNREADABLE, e)
        } catch (e: SecurityException) {
            throw ImportFailure(ImportError.FILE_UNREADABLE, e)
        } ?: throw ImportFailure(ImportError.FILE_UNREADABLE)
        val size = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.takeIf { len -> len > 0 } }
        }.getOrNull()
        return PlaylistStream(CountingInputStream(stream, MAX_PLAYLIST_BYTES), size)
    }

    companion object {
        /** Safety cap: no legitimate playlist comes close; protects storage and memory. */
        const val MAX_PLAYLIST_BYTES = 512L * 1024 * 1024
    }
}

/** Counts bytes and aborts past [limit] (servers may lie about or omit Content-Length). */
class CountingInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
    @Volatile
    var count = 0L
        private set

    override fun read(): Int = super.read().also { if (it >= 0) add(1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) add(it.toLong()) }

    private fun add(n: Long) {
        count += n
        if (count > limit) throw PlaylistTooLargeException()
    }
}

class PlaylistTooLargeException : IOException("Playlist exceeds size limit")

internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: Response) =
                continuation.resume(response) { _, _, _ -> response.close() }
            override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
        },
    )
}
