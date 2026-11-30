package com.yallapps.yalltv.core.companion

import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.domain.model.SourceCredentials
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.PhoneRemoteService
import com.yallapps.yalltv.domain.repository.RemoteKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phone remote: a page on the local network only (private IPv4 address, never all interfaces), protected by a random
 * 128-bit key kept in the encrypted store. It runs while the app is in the foreground and the setting is on; too many
 * wrong keys stop it until the next start. Requests are tiny and answered with the same strict headers as the
 * "send from my phone" page.
 */
@Singleton
class LanPhoneRemoteService internal constructor(
    private val credentials: CredentialRepository,
    private val io: CoroutineDispatcher,
    private val addressProvider: () -> InetAddress?,
    private val preferredPort: Int,
) : PhoneRemoteService {

    @Inject
    constructor(
        credentials: CredentialRepository,
        @Dispatcher(YallDispatcher.IO) io: CoroutineDispatcher,
    ) : this(credentials, io, { LanPhoneTransferService.localNetworkAddress() }, PREFERRED_PORT)

    private val keyEvents = MutableSharedFlow<RemoteKey>(extraBufferCapacity = 16)
    override val keys: SharedFlow<RemoteKey> = keyEvents.asSharedFlow()

    private val search = MutableStateFlow<String?>(null)
    override val pendingSearch: StateFlow<String?> = search
    override fun consumeSearch() {
        search.value = null
    }

    private val address = MutableStateFlow<String?>(null)
    override val url: StateFlow<String?> = address

    private val scope = CoroutineScope(SupervisorJob() + io)
    private val lock = Mutex()
    private var server: ServerSocket? = null
    private var job: Job? = null

    override suspend fun start() = withContext(io) {
        lock.withLock {
            if (server != null) return@withLock
            val host = addressProvider() ?: return@withLock
            val socket = bind(host) ?: return@withLock
            val key = currentKey()
            server = socket
            address.value = "http://${host.hostAddress}:${socket.localPort}/?k=$key"
            job = scope.launch { serve(socket, key) }
        }
    }

    override fun stop() {
        synchronized(this) {
            runCatching { server?.close() }
            server = null
            job?.cancel()
            job = null
            address.value = null
        }
    }

    override suspend fun renewKey() {
        credentials.store(KEY_REF, SourceCredentials(KEY_USER, LanPhoneTransferService.newKey()))
        val wasRunning = server != null
        stop()
        if (wasRunning) start()
    }

    /** The preferred port keeps bookmarks working; another one is used when it is taken. */
    private fun bind(host: InetAddress): ServerSocket? {
        for (port in listOf(preferredPort, 0)) {
            try {
                return ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(host, port), LanPhoneTransferService.BACKLOG)
                }
            } catch (_: IOException) {
                // try the next port
            }
        }
        return null
    }

    private suspend fun currentKey(): String {
        credentials.get(KEY_REF)?.password?.takeIf { it.length == KEY_LENGTH }?.let { return it }
        val key = LanPhoneTransferService.newKey()
        credentials.store(KEY_REF, SourceCredentials(KEY_USER, key))
        return key
    }

    private suspend fun serve(socket: ServerSocket, key: String) {
        var wrongKeys = 0
        while (scope.isActive && !socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: IOException) {
                return
            }
            val accepted = client.use { handle(it, key) }
            if (!accepted && ++wrongKeys >= LanPhoneTransferService.MAX_WRONG_KEYS) return stop()
        }
    }

    /** False when the key was wrong. */
    private fun handle(client: Socket, key: String): Boolean {
        client.soTimeout = LanPhoneTransferService.READ_TIMEOUT_MILLIS
        return try {
            val request = LocalHttp.read(client.getInputStream())
            val output = client.getOutputStream()
            if (request == null) {
                LocalHttp.write(output, 400, "Bad request", TEXT)
                return true
            }
            if (request.path == "/favicon.ico") {
                LocalHttp.write(output, 404, "", TEXT)
                return true
            }
            if (!LanPhoneTransferService.sameKey(request.query["k"].orEmpty(), key)) {
                LocalHttp.write(output, 403, "Forbidden", TEXT)
                return false
            }
            when {
                request.method == "GET" && request.path == "/" -> {
                    LocalHttp.write(output, 200, RemotePage.html(RemotePage.Texts.forLanguage(request.headers["accept-language"]), key))
                }
                request.method == "POST" && request.path == "/key" -> {
                    val pressed = RemoteKey.entries.firstOrNull { it.name == request.form()["code"] }
                    if (pressed == null) {
                        LocalHttp.write(output, 400, "Unknown key", TEXT)
                    } else {
                        keyEvents.tryEmit(pressed)
                        LocalHttp.write(output, 204, "", TEXT)
                    }
                }
                request.method == "POST" && request.path == "/search" -> {
                    val query = request.form()["q"].orEmpty().trim().take(MAX_QUERY_LENGTH)
                    if (query.isNotEmpty()) search.value = query
                    LocalHttp.write(output, 204, "", TEXT)
                }
                else -> LocalHttp.write(output, 405, "Not allowed", TEXT)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            true
        }
    }

    internal companion object {
        const val PREFERRED_PORT = 8765
        const val KEY_REF = "phone-remote-key"
        const val KEY_USER = "remote"
        const val KEY_LENGTH = 32
        const val MAX_QUERY_LENGTH = 100
        const val TEXT = "text/plain; charset=utf-8"
    }
}
