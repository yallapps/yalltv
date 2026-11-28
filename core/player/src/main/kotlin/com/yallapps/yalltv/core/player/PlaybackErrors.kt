package com.yallapps.yalltv.core.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource

/** User-meaningful playback failure categories. */
enum class PlaybackErrorKind(val retryable: Boolean) {
    /** Connection lost, timeout, DNS: worth retrying automatically. */
    NETWORK(retryable = true),

    /** HTTP 401/403: credentials, subscription or connection limit at the provider. */
    ACCESS_DENIED(retryable = false),

    /** HTTP 404/410: the stream no longer exists at the provider. */
    NOT_FOUND(retryable = false),

    /** HTTP 5xx: provider-side problem, may recover. */
    SERVER(retryable = true),

    /** Container or codec this device cannot decode. Retrying will not help. */
    UNSUPPORTED_FORMAT(retryable = false),

    /** Live window moved past our position: resume at the live edge. */
    BEHIND_LIVE_WINDOW(retryable = true),

    UNKNOWN(retryable = true),
}

@OptIn(UnstableApi::class)
object PlaybackErrorClassifier {

    fun classify(error: PlaybackException): PlaybackErrorKind {
        httpCode(error)?.let { code ->
            return when (code) {
                401, 403 -> PlaybackErrorKind.ACCESS_DENIED
                404, 410 -> PlaybackErrorKind.NOT_FOUND
                in 500..599 -> PlaybackErrorKind.SERVER
                else -> PlaybackErrorKind.UNKNOWN
            }
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> PlaybackErrorKind.BEHIND_LIVE_WINDOW

            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_TIMEOUT,
            -> PlaybackErrorKind.NETWORK

            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PlaybackErrorKind.NOT_FOUND
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> PlaybackErrorKind.ACCESS_DENIED

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
            PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
            -> PlaybackErrorKind.UNSUPPORTED_FORMAT

            else -> PlaybackErrorKind.UNKNOWN
        }
    }

    private fun httpCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) return cause.responseCode
            cause = cause.cause
        }
        return null
    }
}

/** Exponential backoff for automatic retries: 1s, 2s, 4s; then the user decides. */
object RetryPolicy {
    const val MAX_AUTOMATIC_RETRIES = 3

    fun delayMillis(attempt: Int): Long = 1_000L shl (attempt - 1).coerceIn(0, 4)
}
