package com.yallapps.yalltv.data.jellyfin

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InterruptedIOException

/** A signed-in user of a Jellyfin or Emby server. The token is a secret: never log it. */
class JellyfinSession(val serverUrl: String, val userId: String, val token: String) {
    override fun toString() = "JellyfinSession(serverUrl=$serverUrl, userId=$userId, token=***)"
}

data class JellyfinLibrary(val id: String, val name: String, val collectionType: String?)

/** Watch state kept by the server for this user. */
data class JellyfinUserData(val positionTicks: Long, val played: Boolean, val lastPlayedMillis: Long?)

data class JellyfinItem(
    val id: String,
    val type: String,
    val name: String,
    val overview: String?,
    val year: Int?,
    /** 0-10 scale. */
    val rating: Double?,
    val runTimeTicks: Long?,
    val imageUrl: String?,
    val seriesId: String?,
    val season: Int?,
    val episode: Int?,
    val userData: JellyfinUserData?,
)

enum class JellyfinErrorKind { INVALID_SERVER, NETWORK, TIMEOUT, HTTP_ERROR, AUTHENTICATION_FAILED, INVALID_RESPONSE }

class JellyfinException(val kind: JellyfinErrorKind, cause: Throwable? = null) : Exception(kind.name, cause)

/**
 * Client for the user's own Jellyfin or Emby server (both speak the same REST API). Signs in with a username and
 * password once; afterwards only the access token is used. Reads libraries, movies, series and episodes with the
 * user's watch state, builds direct-play URLs and reports progress back so resume points follow the user.
 */
class JellyfinClient(
    private val httpClient: OkHttpClient,
    private val appVersion: String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun authenticate(serverUrl: String, username: String, password: String): JellyfinSession {
        val base = normalizeServerUrl(serverUrl)?.toHttpUrlOrNull() ?: throw JellyfinException(JellyfinErrorKind.INVALID_SERVER)
        val body = buildJsonObject {
            put("Username", username)
            put("Pw", password)
        }.toString()
        val root = send(base, "Users/AuthenticateByName", token = null, deviceKey = username, method = "POST", body = body) as? JsonObject
            ?: throw JellyfinException(JellyfinErrorKind.INVALID_RESPONSE)
        val token = root["AccessToken"].string() ?: throw JellyfinException(JellyfinErrorKind.INVALID_RESPONSE)
        val userId = (root["User"] as? JsonObject)?.get("Id").string() ?: throw JellyfinException(JellyfinErrorKind.INVALID_RESPONSE)
        return JellyfinSession(base.toString(), userId, token)
    }

    suspend fun libraries(session: JellyfinSession): List<JellyfinLibrary> {
        val root = get(session, "Users/${session.userId}/Views") as? JsonObject ?: return emptyList()
        return (root["Items"] as? JsonArray).orEmpty().mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item["Id"].string() ?: return@mapNotNull null
            JellyfinLibrary(id, item["Name"].string() ?: id, item["CollectionType"].string()?.lowercase())
        }
    }

    /** Every item of [types] (Movie, Series, Episode) under [libraryId], page by page. */
    suspend fun forEachItem(session: JellyfinSession, libraryId: String, types: String, onItem: suspend (JellyfinItem) -> Unit) {
        var start = 0
        while (true) {
            val root = get(
                session,
                "Users/${session.userId}/Items",
                mapOf(
                    "ParentId" to libraryId,
                    "Recursive" to "true",
                    "IncludeItemTypes" to types,
                    "Fields" to "Overview,ProductionYear,CommunityRating,RunTimeTicks",
                    "EnableUserData" to "true",
                    "SortBy" to "SortName",
                    "StartIndex" to start.toString(),
                    "Limit" to PAGE_SIZE.toString(),
                ),
            ) as? JsonObject ?: throw JellyfinException(JellyfinErrorKind.INVALID_RESPONSE)
            val items = (root["Items"] as? JsonArray).orEmpty()
            items.forEach { element -> (element as? JsonObject)?.let { parseItem(session, it) }?.let { onItem(it) } }
            start += items.size
            val total = root["TotalRecordCount"].string()?.toIntOrNull() ?: start
            if (items.isEmpty() || start >= total) return
        }
    }

    /** Direct play of the original file; the token goes in the URL because players cannot add headers to every request. */
    fun streamUrl(session: JellyfinSession, itemId: String): String =
        session.serverUrl.toHttpUrlOrNull()!!.newBuilder()
            .addPathSegments("Videos/$itemId/stream")
            .addQueryParameter("static", "true")
            .addQueryParameter("api_key", session.token)
            .build()
            .toString()

    /** Sends the resume point to the server; [played] marks the item watched. */
    suspend fun reportProgress(session: JellyfinSession, itemId: String, positionTicks: Long, played: Boolean) {
        val base = session.serverUrl.toHttpUrlOrNull() ?: throw JellyfinException(JellyfinErrorKind.INVALID_SERVER)
        if (played) {
            send(base, "Users/${session.userId}/PlayedItems/$itemId", session.token, session.userId, method = "POST", body = "")
        } else {
            val body = buildJsonObject {
                put("ItemId", itemId)
                put("PositionTicks", positionTicks)
                put("IsPaused", true)
            }.toString()
            send(base, "Sessions/Playing/Progress", session.token, session.userId, method = "POST", body = body)
        }
    }

    private fun parseItem(session: JellyfinSession, item: JsonObject): JellyfinItem? {
        val id = item["Id"].string() ?: return null
        val name = item["Name"].string()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val userData = (item["UserData"] as? JsonObject)?.let { data ->
            JellyfinUserData(
                positionTicks = data["PlaybackPositionTicks"].string()?.toLongOrNull() ?: 0,
                played = data["Played"].string() == "true",
                lastPlayedMillis = data["LastPlayedDate"].string()?.let(::parseDate),
            )
        }
        val imageTag = (item["ImageTags"] as? JsonObject)?.get("Primary").string()
        val imageUrl = imageTag?.let {
            session.serverUrl.toHttpUrlOrNull()?.newBuilder()
                ?.addPathSegments("Items/$id/Images/Primary")
                ?.addQueryParameter("maxHeight", "480")
                ?.addQueryParameter("tag", it)
                ?.build()?.toString()
        }
        return JellyfinItem(
            id = id,
            type = item["Type"].string().orEmpty(),
            name = name,
            overview = item["Overview"].string()?.takeIf { it.isNotBlank() },
            year = item["ProductionYear"].string()?.toIntOrNull(),
            rating = item["CommunityRating"].string()?.toDoubleOrNull()?.takeIf { it in 0.0..10.0 },
            runTimeTicks = item["RunTimeTicks"].string()?.toLongOrNull(),
            imageUrl = imageUrl,
            seriesId = item["SeriesId"].string(),
            season = item["ParentIndexNumber"].string()?.toIntOrNull(),
            episode = item["IndexNumber"].string()?.toIntOrNull(),
            userData = userData,
        )
    }

    private suspend fun get(session: JellyfinSession, path: String, query: Map<String, String> = emptyMap()): JsonElement? {
        val base = session.serverUrl.toHttpUrlOrNull() ?: throw JellyfinException(JellyfinErrorKind.INVALID_SERVER)
        return send(base, path, session.token, session.userId, method = "GET", body = null, query = query)
    }

    private suspend fun send(
        base: HttpUrl,
        path: String,
        token: String?,
        deviceKey: String,
        method: String,
        body: String?,
        query: Map<String, String> = emptyMap(),
    ): JsonElement? = withContext(ioDispatcher) {
        val url = base.newBuilder().addPathSegments(path).apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val auth = buildString {
            append("MediaBrowser Client=\"YallTV\", Device=\"Android\", DeviceId=\"yalltv-")
            append(deviceKey.hashCode().toUInt().toString(16))
            append("\", Version=\"").append(appVersion.replace("\"", "")).append('"')
            if (token != null) append(", Token=\"").append(token).append('"')
        }
        val request = Request.Builder()
            .url(url)
            .header("Authorization", auth)
            .header("X-Emby-Authorization", auth)
            .header("Accept", "application/json")
            .apply {
                if (method == "POST") post((body ?: "").toRequestBody("application/json".toMediaType())) else get()
            }
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (response.code == 401 || response.code == 403) throw JellyfinException(JellyfinErrorKind.AUTHENTICATION_FAILED)
                if (response.code == 404 && token == null) throw JellyfinException(JellyfinErrorKind.INVALID_SERVER)
                if (!response.isSuccessful) throw JellyfinException(JellyfinErrorKind.HTTP_ERROR)
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) return@use null
                try {
                    json.parseToJsonElement(text)
                } catch (e: IllegalArgumentException) {
                    throw JellyfinException(JellyfinErrorKind.INVALID_RESPONSE, e)
                }
            }
        } catch (e: InterruptedIOException) {
            throw JellyfinException(JellyfinErrorKind.TIMEOUT, e)
        } catch (e: IOException) {
            throw JellyfinException(JellyfinErrorKind.NETWORK, e)
        }
    }

    companion object {
        const val PAGE_SIZE = 500
        const val TICKS_PER_MILLI = 10_000L

        /** "192.168.1.10:8096/" → "http://192.168.1.10:8096/"; keeps a sub-path such as "/emby/". */
        fun normalizeServerUrl(input: String): String? {
            val trimmed = input.trim().let { if ("://" in it) it else "http://$it" }
            val url = trimmed.toHttpUrlOrNull() ?: return null
            if (url.host.isBlank()) return null
            val path = url.encodedPath.removeSuffix("/web/index.html").removeSuffix("/web/").removeSuffix("/web").trimEnd('/')
            return url.newBuilder().encodedPath("$path/").query(null).fragment(null).build().toString()
        }

        internal fun parseDate(value: String): Long? = runCatching { java.time.Instant.parse(value).toEpochMilli() }.getOrNull()

        private fun JsonElement?.string(): String? = when (this) {
            is JsonPrimitive -> if (this is JsonNull) null else content
            else -> null
        }
    }
}
