package com.yallapps.yalltv.data.xtream

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeToSequence
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Client for the Xtream Codes compatible `player_api.php` API.
 *
 * Providers differ wildly: numbers arrive as strings, `null`, booleans or "0"/"1", lists can be
 * objects, errors can be HTTP 200 with an empty body. Every field is read defensively and
 * unusable records are skipped rather than failing the whole import.
 */
class XtreamClient(
    private val httpClient: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Validates the credentials and returns the account; throws [XtreamException]. */
    suspend fun authenticate(credentials: XtreamCredentials): XtreamAccount {
        val root = getJson(apiUrl(credentials, action = null)) as? JsonObject
            ?: throw XtreamException(XtreamErrorKind.INVALID_RESPONSE)
        val userInfo = root["user_info"] as? JsonObject
            ?: throw XtreamException(XtreamErrorKind.AUTHENTICATION_FAILED)
        if (userInfo["auth"].asIntOrNull() != 1) throw XtreamException(XtreamErrorKind.AUTHENTICATION_FAILED)

        val status = userInfo["status"].asStringOrNull()
        val expiresAt = userInfo["exp_date"].asLongOrNull()?.takeIf { it > 0 }?.let { it * 1000 }
        when {
            status.equals("Expired", ignoreCase = true) -> throw XtreamException(XtreamErrorKind.ACCOUNT_EXPIRED)
            status.equals("Disabled", ignoreCase = true) || status.equals("Banned", ignoreCase = true) ->
                throw XtreamException(XtreamErrorKind.ACCOUNT_DISABLED)
        }
        return XtreamAccount(
            status = status,
            expiresAtEpochMillis = expiresAt,
            isTrial = userInfo["is_trial"].asIntOrNull()?.let { it == 1 },
            activeConnections = userInfo["active_cons"].asIntOrNull(),
            maxConnections = userInfo["max_connections"].asIntOrNull(),
            allowedOutputFormats = (userInfo["allowed_output_formats"] as? JsonArray)
                ?.mapNotNull { it.asStringOrNull()?.lowercase() }
                .orEmpty(),
            serverTimeZone = (root["server_info"] as? JsonObject)?.get("timezone").asStringOrNull()?.trim()?.ifEmpty { null },
        )
    }

    suspend fun liveCategories(credentials: XtreamCredentials): List<XtreamCategory> =
        arrayItems(getJson(apiUrl(credentials, "get_live_categories"))).mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj["category_id"].asStringOrNull() ?: return@mapNotNull null
            XtreamCategory(id = id, name = obj["category_name"].asStringOrNull()?.trim().orEmpty().ifEmpty { id })
        }

    /**
     * Streams every live stream to [onStream] without materialising the (often huge) JSON array.
     * @return number of valid streams delivered; malformed records are counted in [onSkipped].
     */
    suspend fun forEachLiveStream(
        credentials: XtreamCredentials,
        onSkipped: () -> Unit = {},
        onStream: suspend (XtreamLiveStream) -> Unit,
    ): Int = forEachObject(credentials, "get_live_streams", onSkipped, { it.toLiveStream() }, onStream)

    suspend fun vodCategories(credentials: XtreamCredentials) = categories(credentials, "get_vod_categories")

    suspend fun seriesCategories(credentials: XtreamCredentials) = categories(credentials, "get_series_categories")

    /** Streams the movie catalogue (plot and duration come later from [vodInfo]). */
    suspend fun forEachVodStream(
        credentials: XtreamCredentials,
        onSkipped: () -> Unit = {},
        onMovie: suspend (XtreamVodStream) -> Unit,
    ): Int = forEachObject(credentials, "get_vod_streams", onSkipped, { it.toVodStream() }, onMovie)

    /** Streams the series catalogue (episodes come later from [seriesInfo]). */
    suspend fun forEachSeries(
        credentials: XtreamCredentials,
        onSkipped: () -> Unit = {},
        onSeries: suspend (XtreamSeries) -> Unit,
    ): Int = forEachObject(credentials, "get_series", onSkipped, { it.toSeries() }, onSeries)

    /** Movie details; null when the panel has none. */
    suspend fun vodInfo(credentials: XtreamCredentials, vodId: Long): XtreamVodInfo? {
        val root = getJson(apiUrl(credentials, "get_vod_info", "vod_id" to vodId.toString())) as? JsonObject ?: return null
        val info = root["info"] as? JsonObject ?: return null
        return XtreamVodInfo(
            plot = info["plot"].asStringOrNull()?.trim()?.take(4_000) ?: info["description"].asStringOrNull()?.trim()?.take(4_000),
            durationSeconds = info["duration_secs"].asLongOrNull()?.takeIf { it > 0 },
            year = (info["releasedate"].asStringOrNull() ?: info["release_date"].asStringOrNull())?.take(4)?.toIntOrNull(),
            genre = info["genre"].asStringOrNull()?.trim(),
        )
    }

    /** Seasons and episodes of one series (lazy: one request per opened series). */
    suspend fun seriesInfo(credentials: XtreamCredentials, seriesId: Long): List<XtreamEpisode> {
        val root = getJson(apiUrl(credentials, "get_series_info", "series_id" to seriesId.toString())) as? JsonObject ?: return emptyList()
        // Panels return either {"1": [...], "2": [...]} or a flat array.
        // In the grouped form the season may only be given by the group key.
        val groups: List<Pair<Int?, JsonElement>> = when (val episodes = root["episodes"]) {
            is JsonObject -> episodes.entries.flatMap { (key, list) -> (list as? JsonArray).orEmpty().map { key.toIntOrNull() to it } }
            is JsonArray -> episodes.flatMap { if (it is JsonArray) it.map { e -> null to e } else listOf(null to it) }
            else -> emptyList()
        }
        return groups.mapNotNull { (season, element) -> (element as? JsonObject)?.toEpisode(season) }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.season }, { it.episode }))
    }

    /** XMLTV guide URL of the panel (contains credentials: never log or persist it). */
    fun xmltvUrl(credentials: XtreamCredentials): String = baseUrl(credentials.serverUrl).newBuilder()
        .addPathSegment("xmltv.php")
        .addQueryParameter("username", credentials.username)
        .addQueryParameter("password", credentials.password)
        .build().toString()

    fun movieUrl(credentials: XtreamCredentials, streamId: Long, extension: String): String = mediaUrl(credentials, "movie", streamId, extension)

    fun episodeUrl(credentials: XtreamCredentials, episodeId: Long, extension: String): String = mediaUrl(credentials, "series", episodeId, extension)

    private fun mediaUrl(credentials: XtreamCredentials, kind: String, id: Long, extension: String) =
        baseUrl(credentials.serverUrl).newBuilder()
            .addPathSegment(kind).addPathSegment(credentials.username).addPathSegment(credentials.password)
            .addPathSegment("$id.$extension")
            .build().toString()

    private suspend fun categories(credentials: XtreamCredentials, action: String): List<XtreamCategory> =
        arrayItems(getJson(apiUrl(credentials, action))).mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj["category_id"].asStringOrNull() ?: return@mapNotNull null
            XtreamCategory(id = id, name = obj["category_name"].asStringOrNull()?.trim().orEmpty().ifEmpty { id })
        }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun <T> forEachObject(
        credentials: XtreamCredentials,
        action: String,
        onSkipped: () -> Unit,
        mapper: (JsonObject) -> T?,
        onItem: suspend (T) -> Unit,
    ): Int = withContext(ioDispatcher) {
        execute(apiUrl(credentials, action)).use { response ->
            val body = response.body ?: throw XtreamException(XtreamErrorKind.INVALID_RESPONSE)
            var delivered = 0
            val stream = body.byteStream().buffered()
            stream.mark(1)
            val first = stream.read()
            if (first == -1) return@use 0
            stream.reset()
            if (first.toChar() != '[') {
                // Some panels answer `{}` or an error object when there is nothing to list.
                return@use 0
            }
            try {
                for (element in json.decodeToSequence(stream, JsonElement.serializer(), DecodeSequenceMode.ARRAY_WRAPPED)) {
                    coroutineContext.ensureActive()
                    val parsed = (element as? JsonObject)?.let(mapper)
                    if (parsed == null) {
                        onSkipped()
                    } else {
                        delivered++
                        onItem(parsed)
                    }
                }
            } catch (e: IOException) {
                throw XtreamException(XtreamErrorKind.NETWORK, cause = e)
            } catch (e: IllegalArgumentException) {
                // Truncated/invalid JSON (SerializationException is an IllegalArgumentException).
                throw XtreamException(XtreamErrorKind.INVALID_RESPONSE, cause = e)
            }
            delivered
        }
    }

    /** Playback URL. Contains the credentials: never log or persist it. */
    fun liveStreamUrl(credentials: XtreamCredentials, streamId: Long, extension: String): String =
        baseUrl(credentials.serverUrl).newBuilder()
            .addPathSegment("live")
            .addPathSegment(credentials.username)
            .addPathSegment(credentials.password)
            .addPathSegment("$streamId.$extension")
            .build()
            .toString()

    /**
     * Replay URL: `/timeshift/<user>/<pass>/<minutes>/<yyyy-MM-dd:HH-mm>/<id>.ts`. Panels read the
     * start time in their own zone ([timeZoneId], from `server_info.timezone`; device zone when unknown).
     */
    fun timeshiftUrl(
        credentials: XtreamCredentials,
        streamId: Long,
        startMillis: Long,
        durationMinutes: Int,
        timeZoneId: String?,
    ): String {
        val zone = timeZoneId?.let { java.util.TimeZone.getTimeZone(it) }?.takeIf { it.id == timeZoneId } ?: java.util.TimeZone.getDefault()
        val start = java.text.SimpleDateFormat("yyyy-MM-dd:HH-mm", java.util.Locale.US).apply { timeZone = zone }.format(java.util.Date(startMillis))
        return baseUrl(credentials.serverUrl).newBuilder()
            .addPathSegment("timeshift")
            .addPathSegment(credentials.username)
            .addPathSegment(credentials.password)
            .addPathSegment(durationMinutes.coerceAtLeast(1).toString())
            .addPathSegment(start)
            .addPathSegment("$streamId.ts")
            .build()
            .toString()
    }

    private fun JsonObject.toLiveStream(): XtreamLiveStream? {
        val streamId = this["stream_id"].asLongOrNull() ?: return null
        val name = this["name"].asStringOrNull()?.trim().orEmpty().ifEmpty { return null }
        return XtreamLiveStream(
            streamId = streamId,
            name = name,
            iconUrl = this["stream_icon"].asStringOrNull()?.trim()
                ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) },
            categoryId = this["category_id"].asStringOrNull(),
            epgChannelId = this["epg_channel_id"].asStringOrNull()?.trim()?.ifEmpty { null },
            number = this["num"].asIntOrNull(),
            archiveDays = if (this["tv_archive"].asIntOrNull() == 1) {
                // Some panels flag the archive without a duration: assume one day rather than none.
                (this["tv_archive_duration"].asIntOrNull() ?: 1).coerceIn(0, MAX_ARCHIVE_DAYS)
            } else {
                0
            },
        )
    }

    private fun apiUrl(credentials: XtreamCredentials, action: String?, vararg extra: Pair<String, String>): HttpUrl =
        baseUrl(credentials.serverUrl).newBuilder()
            .addPathSegment("player_api.php")
            .addQueryParameter("username", credentials.username)
            .addQueryParameter("password", credentials.password)
            .apply { if (action != null) addQueryParameter("action", action) }
            .apply { extra.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()

    private fun baseUrl(serverUrl: String): HttpUrl =
        normalizeServerUrl(serverUrl)?.toHttpUrlOrNull() ?: throw XtreamException(XtreamErrorKind.INVALID_SERVER_URL)

    private suspend fun getJson(url: HttpUrl): JsonElement = withContext(ioDispatcher) {
        execute(url).use { response ->
            val text = response.body?.string().orEmpty().trim()
            if (text.isEmpty()) return@use JsonNull
            try {
                json.parseToJsonElement(text)
            } catch (e: IllegalArgumentException) {
                throw XtreamException(XtreamErrorKind.INVALID_RESPONSE, cause = e)
            }
        }
    }

    private suspend fun execute(url: HttpUrl): Response {
        val response = try {
            httpClient.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).await()
        } catch (e: InterruptedIOException) {
            throw XtreamException(XtreamErrorKind.TIMEOUT, cause = e)
        } catch (e: IOException) {
            throw XtreamException(XtreamErrorKind.NETWORK, cause = e)
        }
        if (!response.isSuccessful) {
            response.close()
            throw when (response.code) {
                401, 403 -> XtreamException(XtreamErrorKind.AUTHENTICATION_FAILED, response.code)
                else -> XtreamException(XtreamErrorKind.HTTP_ERROR, response.code)
            }
        }
        return response
    }

    companion object {
        /** Longest archive read from a panel; the guide keeps a week of past programmes. */
        const val MAX_ARCHIVE_DAYS = 30

        /**
         * Turns what users type into a base URL: adds `http://` when missing and strips API paths
         * (`player_api.php`, `get.php`, query strings) so pasted links also work.
         */
        fun normalizeServerUrl(input: String): String? {
            var text = input.trim()
            if (text.isEmpty() || text.any { it.isWhitespace() }) return null
            if (!text.contains("://")) text = "http://$text"
            val url = text.toHttpUrlOrNull() ?: return null
            val segments = url.pathSegments.filter { it.isNotEmpty() }
                .takeWhile { !it.endsWith(".php", ignoreCase = true) }
            return url.newBuilder()
                .query(null)
                .fragment(null)
                .encodedPath("/")
                .apply { segments.forEach { addPathSegment(it) } }
                .build()
                .toString()
                .trimEnd('/')
        }
    }
}

private fun arrayItems(element: JsonElement): List<JsonElement> = when (element) {
    is JsonArray -> element
    is JsonObject -> element.values.toList() // some panels return {"1": {...}, "2": {...}}
    else -> emptyList()
}

internal fun JsonElement?.asStringOrNull(): String? = when (this) {
    null, is JsonNull -> null
    is JsonPrimitive -> content.takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) }
    else -> null
}

internal fun JsonElement?.asLongOrNull(): Long? {
    val primitive = this as? JsonPrimitive ?: return null
    if (primitive is JsonNull) return null
    return primitive.content.trim().toLongOrNull() ?: primitive.content.trim().toDoubleOrNull()?.toLong()
        ?: primitive.content.trim().lowercase().let { if (it == "true") 1L else if (it == "false") 0L else null }
}

internal fun JsonElement?.asIntOrNull(): Int? = asLongOrNull()?.toInt()

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: Response) = continuation.resume(response) { _, _, _ -> response.close() }
            override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
        },
    )
}
