package com.yallapps.yalltv.core.companion

import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.domain.model.AddSourceResult
import com.yallapps.yalltv.domain.repository.PhoneTransferService
import com.yallapps.yalltv.domain.repository.PhoneTransferSession
import com.yallapps.yalltv.domain.repository.SourceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serves the "send from my phone" page on the local network only: bound to the device's private IPv4
 * address, one session at a time, a random one-time key in the URL, 10-minute lifetime, small requests,
 * and the session closes after the first source is added or after too many wrong keys.
 */
@Singleton
class LanPhoneTransferService internal constructor(
    private val sources: SourceRepository,
    private val clock: Clock,
    private val io: CoroutineDispatcher,
    private val addressProvider: () -> InetAddress?,
) : PhoneTransferService {

    @Inject
    constructor(
        sources: SourceRepository,
        clock: Clock,
        @Dispatcher(YallDispatcher.IO) io: CoroutineDispatcher,
    ) : this(sources, clock, io, ::localNetworkAddress)

    private val addedEvents = MutableSharedFlow<Long>(extraBufferCapacity = 4)
    override val added: SharedFlow<Long> = addedEvents.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + io)
    private var server: ServerSocket? = null
    private var job: Job? = null

    // Network interface lookup and binding block: keep them off the main thread.
    override suspend fun start(): PhoneTransferSession? = withContext(io) { open() }

    @Synchronized
    private fun open(): PhoneTransferSession? {
        stop()
        val address = addressProvider() ?: return null
        val socket = try {
            ServerSocket().apply { bind(InetSocketAddress(address, 0), BACKLOG) }
        } catch (_: IOException) {
            return null
        }
        val key = newKey()
        val expiresAt = clock.nowEpochMillis() + LIFETIME_MILLIS
        server = socket
        job = scope.launch {
            launch {
                delay(LIFETIME_MILLIS)
                stop()
            }
            serve(socket, key, expiresAt)
        }
        val host = address.hostAddress
        return PhoneTransferSession(url = "http://$host:${socket.localPort}/?k=$key", expiresAtEpochMillis = expiresAt)
    }

    @Synchronized
    override fun stop() {
        runCatching { server?.close() }
        server = null
        job?.cancel()
        job = null
    }

    private suspend fun serve(socket: ServerSocket, key: String, expiresAt: Long) {
        var wrongKeys = 0
        while (scope.isActive && !socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: IOException) {
                return // closed by stop()
            }
            val outcome = client.use { handle(it, key, expiresAt) }
            when (outcome) {
                Outcome.WRONG_KEY -> if (++wrongKeys >= MAX_WRONG_KEYS) return stop()
                Outcome.ADDED -> return stop()
                Outcome.OTHER -> Unit
            }
        }
    }

    private suspend fun handle(client: Socket, key: String, expiresAt: Long): Outcome {
        client.soTimeout = READ_TIMEOUT_MILLIS
        return try {
            val request = LocalHttp.read(client.getInputStream())
            val output = client.getOutputStream()
            if (request == null) {
                LocalHttp.write(output, 400, "Bad request", "text/plain; charset=utf-8")
                return Outcome.OTHER
            }
            val texts = PageTexts.forLanguage(request.headers["accept-language"])
            if (request.path == "/favicon.ico") {
                LocalHttp.write(output, 404, "", "text/plain; charset=utf-8")
                return Outcome.OTHER
            }
            if (!sameKey(request.query["k"].orEmpty(), key)) {
                LocalHttp.write(output, 403, CompanionPage.message(texts, texts.title, texts.expired))
                return Outcome.WRONG_KEY
            }
            if (clock.nowEpochMillis() > expiresAt) {
                LocalHttp.write(output, 403, CompanionPage.message(texts, texts.title, texts.expired))
                return Outcome.OTHER
            }
            when {
                request.method == "GET" && request.path == "/" -> {
                    LocalHttp.write(output, 200, CompanionPage.form(texts, key))
                    Outcome.OTHER
                }
                request.method == "POST" && request.path == "/add" -> {
                    val form = request.form()
                    val addRequest = formToRequest(form)
                    if (addRequest == null) {
                        LocalHttp.write(output, 400, CompanionPage.form(texts, key, texts.missingFields, form - "password"))
                        return Outcome.OTHER
                    }
                    when (val result = sources.add(addRequest)) {
                        is AddSourceResult.Added -> {
                            LocalHttp.write(output, 200, CompanionPage.message(texts, texts.doneTitle, texts.doneBody))
                            addedEvents.tryEmit(result.sourceId)
                            Outcome.ADDED
                        }
                        is AddSourceResult.Invalid -> {
                            val message = texts.errors[result.reason] ?: texts.missingFields
                            LocalHttp.write(output, 400, CompanionPage.form(texts, key, message, form - "password"))
                            Outcome.OTHER
                        }
                    }
                }
                else -> {
                    LocalHttp.write(output, 405, "Not allowed", "text/plain; charset=utf-8")
                    Outcome.OTHER
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            Outcome.OTHER
        }
    }

    private enum class Outcome { ADDED, WRONG_KEY, OTHER }

    internal companion object {
        const val LIFETIME_MILLIS = 10L * 60 * 1000
        const val MAX_WRONG_KEYS = 20
        const val READ_TIMEOUT_MILLIS = 10_000
        const val BACKLOG = 4

        private val random = SecureRandom()

        // Hex rather than java.util.Base64, which needs API 26 (minSdk is 24).
        fun newKey(): String = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }

        fun sameKey(given: String, expected: String): Boolean =
            MessageDigest.isEqual(given.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))

        /** First private (site-local) IPv4 address of an active interface: Wi-Fi or Ethernet. */
        fun localNetworkAddress(): InetAddress? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .sortedBy { iface -> if (iface.name.startsWith("wlan") || iface.name.startsWith("eth")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        }.getOrNull()
    }
}
