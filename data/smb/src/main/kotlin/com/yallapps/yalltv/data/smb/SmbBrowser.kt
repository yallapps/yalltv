package com.yallapps.yalltv.data.smb

import jcifs.CIFSContext
import jcifs.CIFSException
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.MalformedURLException
import java.net.URI
import java.util.Properties
import kotlin.coroutines.coroutineContext

/** A share and how to sign in; empty username = guest. The password is a secret: never log it. */
class SmbCredentials(val shareUrl: String, val username: String, val password: String) {
    override fun toString() = "SmbCredentials(shareUrl=$shareUrl, username=***, password=***)"
}

/** A video file found on the share; [path] is relative to the share URL ("Movies/Film (2020).mkv"). */
data class SmbVideo(val path: String, val folder: String?, val sizeBytes: Long)

enum class SmbErrorKind { INVALID_URL, AUTHENTICATION_FAILED, NOT_FOUND, NETWORK }

class SmbException(val kind: SmbErrorKind, cause: Throwable? = null) : Exception(kind.name, cause)

/** Lists the videos of an SMB share (SMB 2/3) and opens them for reading with seeking. */
class SmbBrowser(private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {

    private val base: CIFSContext by lazy {
        BaseContext(
            PropertyConfiguration(
                Properties().apply {
                    setProperty("jcifs.smb.client.minVersion", "SMB202")
                    setProperty("jcifs.smb.client.maxVersion", "SMB311")
                    setProperty("jcifs.smb.client.responseTimeout", "15000")
                    setProperty("jcifs.smb.client.connTimeout", "10000")
                    setProperty("jcifs.resolveOrder", "DNS,BCAST")
                },
            ),
        )
    }

    private fun context(credentials: SmbCredentials): CIFSContext =
        if (credentials.username.isBlank()) {
            base.withGuestCrendentials()
        } else {
            val user = credentials.username
            val domain = user.substringBefore('\\', "").ifEmpty { null }
            base.withCredentials(NtlmPasswordAuthenticator(domain, user.substringAfter('\\'), credentials.password))
        }

    /** Checks that the share opens with these credentials. */
    suspend fun check(credentials: SmbCredentials) = withContext(ioDispatcher) {
        guard { SmbFile(directoryUrl(credentials.shareUrl), context(credentials)).use { it.listFiles() } }
        Unit
    }

    /** Video files under the share, folders first visited breadth-first, at most [limit] files and [maxDepth] levels. */
    suspend fun videos(credentials: SmbCredentials, limit: Int = MAX_FILES, maxDepth: Int = MAX_DEPTH): List<SmbVideo> = withContext(ioDispatcher) {
        val context = context(credentials)
        val root = directoryUrl(credentials.shareUrl)
        val found = ArrayList<SmbVideo>()
        val queue = ArrayDeque(listOf(root to 0))
        guard {
            while (queue.isNotEmpty() && found.size < limit) {
                coroutineContext.ensureActive()
                val (url, depth) = queue.removeFirst()
                val children = try {
                    SmbFile(url, context).use { it.listFiles().toList() }
                } catch (e: SmbAuthException) {
                    if (url == root) throw e else continue // a private sub-folder: skip it
                }
                for (child in children.sortedBy { it.name.lowercase() }) {
                    child.use { file ->
                        val name = file.name
                        when {
                            name.startsWith(".") || name.startsWith("$") -> Unit
                            name.endsWith("/") -> if (depth < maxDepth) queue.addLast(file.url.toString() to depth + 1)
                            name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS && found.size < limit -> {
                                val path = file.url.toString().removePrefix(root)
                                found += SmbVideo(decode(path), decode(path).substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { null }, file.length())
                            }
                        }
                    }
                }
            }
        }
        found
    }

    /** Opens a file for reading from [offset]; the caller closes it. */
    fun open(credentials: SmbCredentials, path: String, offset: Long): SmbReader {
        val file = SmbFile(fileUrl(credentials.shareUrl, path), context(credentials))
        return try {
            val raf = SmbRandomAccessFile(file, "r")
            raf.seek(offset)
            SmbReader(file, raf)
        } catch (e: CIFSException) {
            file.close()
            throw map(e)
        }
    }

    class SmbReader internal constructor(private val file: SmbFile, private val raf: SmbRandomAccessFile) : AutoCloseable {
        val length: Long get() = raf.length()
        fun read(buffer: ByteArray, offset: Int, length: Int): Int = raf.read(buffer, offset, length)
        override fun close() {
            runCatching { raf.close() }
            runCatching { file.close() }
        }
    }

    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: CIFSException) {
        throw map(e)
    } catch (e: MalformedURLException) {
        throw SmbException(SmbErrorKind.INVALID_URL, e)
    }

    private fun map(e: CIFSException): SmbException = when {
        e is SmbAuthException -> SmbException(SmbErrorKind.AUTHENTICATION_FAILED, e)
        e.message.orEmpty().contains("cannot find", ignoreCase = true) -> SmbException(SmbErrorKind.NOT_FOUND, e)
        else -> SmbException(SmbErrorKind.NETWORK, e)
    }

    companion object {
        const val MAX_FILES = 20_000
        const val MAX_DEPTH = 6
        val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "m4v", "avi", "mov", "ts", "m2ts", "webm", "wmv", "mpg", "mpeg", "flv")

        /** "\\nas\videos" or "nas/videos" → "smb://nas/videos/"; null when there is no share name. */
        fun normalizeShareUrl(input: String): String? {
            var text = input.trim().replace('\\', '/')
            text = text.removePrefix("smb:").trimStart('/')
            val host = text.substringBefore('/')
            val path = text.substringAfter('/', "").trim('/')
            if (host.isBlank() || path.isBlank() || host.contains(' ')) return null
            return "smb://$host/$path/"
        }

        internal fun directoryUrl(shareUrl: String): String = normalizeShareUrl(shareUrl) ?: throw SmbException(SmbErrorKind.INVALID_URL)

        /** The share URL plus an encoded relative path. */
        fun fileUrl(shareUrl: String, path: String): String {
            val root = directoryUrl(shareUrl)
            return root + path.split('/').joinToString("/") { segment ->
                URI(null, null, segment, null).rawPath.replace("#", "%23")
            }
        }

        private fun decode(path: String): String = runCatching { java.net.URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") }.getOrDefault(path)
    }
}
