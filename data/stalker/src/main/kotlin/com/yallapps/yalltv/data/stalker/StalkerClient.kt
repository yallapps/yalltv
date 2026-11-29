package com.yallapps.yalltv.data.stalker

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException

/** A portal and the MAC address registered with the provider. The MAC acts as the password: never log it. */
class StalkerCredentials(val portalUrl: String, val mac: String) {
    override fun toString() = "StalkerCredentials(portalUrl=$portalUrl, mac=***)"
}

data class StalkerAccount(val expiresAtEpochMillis: Long?)

data class StalkerGenre(val id: String, val title: String)

data class StalkerChannel(
    val id: String,
    val name: String,
    val number: Int?,
    /** Opaque command exchanged for a playable URL at play time ([StalkerClient.createLink]). */
    val cmd: String,
    val logoUrl: String?,
    val genreId: String?,
    val xmltvId: String?,
)

enum class StalkerErrorKind { INVALID_PORTAL, INVALID_MAC, NETWORK, TIMEOUT, HTTP_ERROR, AUTHENTICATION_FAILED, INVALID_RESPONSE }

class StalkerException(val kind: StalkerErrorKind, cause: Throwable? = null) : Exception(kind.name, cause)

/**
 * Client for Stalker / Ministra middleware (`portal.php` or `stalker_portal/server/load.php`), as used by MAG set-top
 * boxes. Each session starts with a handshake that returns a token; the MAC address identifies the subscriber.
 * Portals differ: fields arrive as strings or numbers, the endpoint path varies, so everything is read defensively.
 */
class StalkerClient(
    private val httpClient: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private class Session(val endpoint: HttpUrl, val token: String, val credentials: StalkerCredentials)

    /** Checks that the portal answers and knows this MAC address; throws [StalkerException]. */
    suspend fun authenticate(credentials: StalkerCredentials): StalkerAccount {
        val session = open(credentials)
        val info = (call(session, "account_info", "get_main_info") as? JsonObject)
        val expires = info?.get("end_date").string() ?: info?.get("expire_billing_date").string()
        return StalkerAccount(expiresAtEpochMillis = expires?.let(::parseDate))
    }

    suspend fun genres(credentials: StalkerCredentials): List<StalkerGenre> {
        val session = open(credentials)
        val list = call(session, "itv", "get_genres") as? JsonArray ?: return emptyList()
        return list.mapNotNull { element ->
            val genre = element as? JsonObject ?: return@mapNotNull null
            val id = genre["id"].string() ?: return@mapNotNull null
            val title = genre["title"].string() ?: return@mapNotNull null
            if (id == "*") null else StalkerGenre(id, title)
        }
    }

    suspend fun channels(credentials: StalkerCredentials): List<StalkerChannel> {
        val session = open(credentials)
        val root = call(session, "itv", "get_all_channels")
        val data = when (root) {
            is JsonObject -> root["data"] as? JsonArray
            is JsonArray -> root
            else -> null
        } ?: throw StalkerException(StalkerErrorKind.INVALID_RESPONSE)
        return data.mapNotNull { element ->
            val channel = element as? JsonObject ?: return@mapNotNull null
            val id = channel["id"].string() ?: return@mapNotNull null
            val name = channel["name"].string()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val cmd = channel["cmd"].string()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            StalkerChannel(
                id = id,
                name = name,
                number = channel["number"].string()?.toIntOrNull(),
                cmd = cmd,
                logoUrl = channel["logo"].string()?.takeIf { it.startsWith("http") },
                genreId = channel["tv_genre_id"].string(),
                xmltvId = channel["xmltv_id"].string()?.takeIf { it.isNotBlank() },
            )
        }
    }

    /** Exchanges a channel command for a playable URL (tokens are short-lived, so a fresh session is opened). */
    suspend fun createLink(credentials: StalkerCredentials, cmd: String): String {
        val session = open(credentials)
        val result = call(session, "itv", "create_link", mapOf("cmd" to cmd, "series" to "", "forced_storage" to "0", "disable_ad" to "0", "download" to "0"))
        val link = (result as? JsonObject)?.get("cmd").string() ?: throw StalkerException(StalkerErrorKind.INVALID_RESPONSE)
        return streamUrlOf(link) ?: throw StalkerException(StalkerErrorKind.INVALID_RESPONSE)
    }

    private suspend fun open(credentials: StalkerCredentials): Session {
        val mac = normalizeMac(credentials.mac) ?: throw StalkerException(StalkerErrorKind.INVALID_MAC)
        val normalized = StalkerCredentials(credentials.portalUrl, mac)
        val candidates = endpointsOf(credentials.portalUrl).ifEmpty { throw StalkerException(StalkerErrorKind.INVALID_PORTAL) }
        var last: StalkerException? = null
        for (endpoint in candidates) {
            try {
                val handshake = request(endpoint, normalized, token = null, type = "stb", action = "handshake", extra = mapOf("token" to "", "prehash" to "0"))
                val token = (handshake as? JsonObject)?.get("token").string()?.takeIf { it.isNotEmpty() }
                    ?: throw StalkerException(StalkerErrorKind.INVALID_RESPONSE)
                val session = Session(endpoint, token, normalized)
                val profile = call(session, "stb", "get_profile", mapOf("hd" to "1", "auth_second_step" to "1"))
                // Unknown MACs get no profile, or one without an id and a non-zero status ("not registered").
                val known = profile is JsonObject && (profile["id"].string() != null || profile["status"].string() == "0")
                if (!known) throw StalkerException(StalkerErrorKind.AUTHENTICATION_FAILED)
                return session
            } catch (e: StalkerException) {
                if (e.kind == StalkerErrorKind.AUTHENTICATION_FAILED) throw e
                last = e
            }
        }
        throw last ?: StalkerException(StalkerErrorKind.INVALID_PORTAL)
    }

    private suspend fun call(session: Session, type: String, action: String, extra: Map<String, String> = emptyMap()): JsonElement? =
        request(session.endpoint, session.credentials, session.token, type, action, extra)

    /** Returns the `js` member of the answer. */
    private suspend fun request(
        endpoint: HttpUrl,
        credentials: StalkerCredentials,
        token: String?,
        type: String,
        action: String,
        extra: Map<String, String>,
    ): JsonElement? = withContext(ioDispatcher) {
        val url = endpoint.newBuilder()
            .addQueryParameter("type", type)
            .addQueryParameter("action", action)
            .apply { extra.forEach { (key, value) -> addQueryParameter(key, value) } }
            .addQueryParameter("JsHttpRequest", "1-xml")
            .build()
        val portalRoot = endpoint.newBuilder().encodedPath("/").build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("X-User-Agent", "Model: MAG250; Link: WiFi")
            .header("Referer", portalRoot.resolve("c/")?.toString() ?: portalRoot.toString())
            .header("Cookie", "mac=${credentials.mac}; stb_lang=en; timezone=UTC")
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (response.code == 401 || response.code == 403) throw StalkerException(StalkerErrorKind.AUTHENTICATION_FAILED)
                if (!response.isSuccessful) throw StalkerException(StalkerErrorKind.HTTP_ERROR)
                val text = response.body?.string().orEmpty()
                val root = try {
                    json.parseToJsonElement(text)
                } catch (e: IllegalArgumentException) {
                    throw StalkerException(StalkerErrorKind.INVALID_RESPONSE, e)
                }
                (root as? JsonObject)?.get("js")?.takeUnless { it is JsonNull }
            }
        } catch (e: InterruptedIOException) {
            throw StalkerException(StalkerErrorKind.TIMEOUT, e)
        } catch (e: IOException) {
            throw StalkerException(StalkerErrorKind.NETWORK, e)
        }
    }

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3"
        private val MAC = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$")

        /** "00-1a-79-…" or "001A79…" → "00:1A:79:…"; null when it is not a MAC address. */
        fun normalizeMac(input: String): String? {
            val hex = input.trim().uppercase().filter { it.isLetterOrDigit() }
            if (hex.length != 12 || hex.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
            return hex.chunked(2).joinToString(":").takeIf { MAC.matches(it) }
        }

        /** The portal address as entered ("http://host:8080/c/") → its root ("http://host:8080/"); null when unusable. */
        fun normalizePortalUrl(input: String): String? {
            val trimmed = input.trim().let { if ("://" in it) it else "http://$it" }
            val url = trimmed.toHttpUrlOrNull() ?: return null
            if (url.host.isBlank()) return null
            val path = url.encodedPath.removeSuffix("/").removeSuffix("/c").removeSuffix("/portal.php").removeSuffix("/server/load.php")
            return url.newBuilder().encodedPath(if (path.isEmpty()) "/" else "$path/").query(null).build().toString()
        }

        /** API endpoints to try, most common first. */
        internal fun endpointsOf(portalUrl: String): List<HttpUrl> {
            val root = normalizePortalUrl(portalUrl)?.toHttpUrlOrNull() ?: return emptyList()
            val base = root.encodedPath.removeSuffix("/")
            val paths = if (base.endsWith("/stalker_portal")) {
                listOf("$base/server/load.php", "$base/portal.php")
            } else {
                listOf("$base/portal.php", "$base/stalker_portal/server/load.php", "$base/server/load.php")
            }
            return paths.distinct().map { root.newBuilder().encodedPath(it).build() }
        }

        /** "ffmpeg http://…" or "ffrt http://…" → "http://…". */
        internal fun streamUrlOf(cmd: String): String? =
            cmd.trim().split(' ').lastOrNull { it.startsWith("http://") || it.startsWith("https://") }

        /** "2026-12-31 23:59:59" (portal time, taken as UTC) → epoch millis. */
        internal fun parseDate(value: String): Long? = runCatching {
            java.time.LocalDateTime.parse(value.trim().replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()

        private fun JsonElement?.string(): String? = when (this) {
            is JsonPrimitive -> if (this is JsonNull) null else content
            else -> null
        }
    }
}
