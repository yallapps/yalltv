package com.yallapps.yalltv.data.xtream

/** Credentials for one Xtream source. [toString] never reveals the password. */
class XtreamCredentials(val serverUrl: String, val username: String, val password: String) {
    override fun toString() = "XtreamCredentials(serverUrl=$serverUrl, username=***, password=***)"
}

data class XtreamAccount(
    val status: String?,
    val expiresAtEpochMillis: Long?,
    val isTrial: Boolean?,
    val activeConnections: Int?,
    val maxConnections: Int?,
    val allowedOutputFormats: List<String>,
    /** Server time zone (`server_info.timezone`, e.g. "Europe/Paris"): timeshift times are in this zone. */
    val serverTimeZone: String? = null,
) {
    /** HLS is preferred when allowed: it is the most reliable live format for Media3 on TV devices. */
    val preferredLiveExtension: String
        get() = when {
            allowedOutputFormats.isEmpty() || "m3u8" in allowedOutputFormats -> "m3u8"
            "ts" in allowedOutputFormats -> "ts"
            else -> allowedOutputFormats.first()
        }
}

data class XtreamCategory(val id: String, val name: String)

data class XtreamLiveStream(
    val streamId: Long,
    val name: String,
    val iconUrl: String?,
    val categoryId: String?,
    val epgChannelId: String?,
    val number: Int?,
    /** Days of replay kept by the panel (`tv_archive` + `tv_archive_duration`); 0 = none. */
    val archiveDays: Int = 0,
)

enum class XtreamErrorKind {
    INVALID_SERVER_URL,
    NETWORK,
    TIMEOUT,
    HTTP_ERROR,
    AUTHENTICATION_FAILED,
    ACCOUNT_EXPIRED,
    ACCOUNT_DISABLED,
    INVALID_RESPONSE,
}

/** Typed failure; messages never contain credentials. */
class XtreamException(val kind: XtreamErrorKind, val httpCode: Int? = null, cause: Throwable? = null) :
    Exception("Xtream error: $kind${httpCode?.let { " (HTTP $it)" } ?: ""}", cause)

data class XtreamVodStream(
    val streamId: Long,
    val name: String,
    val posterUrl: String?,
    val categoryId: String?,
    val containerExtension: String,
    /** Rating on a 0-10 scale when provided. */
    val rating: Double?,
    val addedAtEpochMillis: Long?,
)

data class XtreamVodInfo(val plot: String?, val durationSeconds: Long?, val year: Int?, val genre: String?)

data class XtreamSeries(
    val seriesId: Long,
    val name: String,
    val posterUrl: String?,
    val categoryId: String?,
    val plot: String?,
    val year: Int?,
    val rating: Double?,
)

data class XtreamEpisode(
    val id: Long,
    val season: Int,
    val episode: Int,
    val title: String,
    val plot: String?,
    val durationSeconds: Long?,
    val imageUrl: String?,
    val containerExtension: String,
)
