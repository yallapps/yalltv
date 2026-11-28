package com.yallapps.yalltv.core.security

import java.net.URI
import java.net.URISyntaxException

sealed interface UrlValidation {
    data class Valid(
        val url: String,
        /** False for plain HTTP: the UI should warn, many IPTV providers still only offer HTTP. */
        val isSecure: Boolean,
        /** True when the URL carries credentials (user-info or Xtream-style query): never log it raw. */
        val hasEmbeddedCredentials: Boolean,
    ) : UrlValidation

    data class Invalid(val reason: Reason) : UrlValidation

    enum class Reason { EMPTY, TOO_LONG, MALFORMED, MISSING_SCHEME, UNSUPPORTED_SCHEME, MISSING_HOST, INVALID_PORT }
}

/**
 * Validates user-entered remote URLs (playlists, Xtream servers, EPG).
 * Only `http` and `https` are accepted: `file:`, `content:`, `javascript:` and others are rejected.
 */
object UrlValidator {

    const val MAX_LENGTH = 4096
    private val allowedSchemes = setOf("http", "https")
    private val credentialParams = setOf("username", "user", "password", "pass", "pwd", "token")

    fun validate(raw: String): UrlValidation {
        val candidate = raw.trim()
        if (candidate.isEmpty()) return invalid(UrlValidation.Reason.EMPTY)
        if (candidate.length > MAX_LENGTH) return invalid(UrlValidation.Reason.TOO_LONG)
        if (candidate.any { it.isWhitespace() || it.isISOControl() }) return invalid(UrlValidation.Reason.MALFORMED)
        if (!candidate.contains("://")) {
            val scheme = candidate.substringBefore(':', missingDelimiterValue = "").lowercase()
            return invalid(
                if (scheme.isNotEmpty() && scheme.all { it.isLetter() } && scheme !in allowedSchemes) {
                    UrlValidation.Reason.UNSUPPORTED_SCHEME
                } else {
                    UrlValidation.Reason.MISSING_SCHEME
                },
            )
        }

        val uri = try {
            URI(candidate)
        } catch (_: URISyntaxException) {
            return invalid(UrlValidation.Reason.MALFORMED)
        }

        val scheme = uri.scheme?.lowercase() ?: return invalid(UrlValidation.Reason.MISSING_SCHEME)
        if (scheme !in allowedSchemes) return invalid(UrlValidation.Reason.UNSUPPORTED_SCHEME)
        if (uri.host.isNullOrBlank()) return invalid(UrlValidation.Reason.MISSING_HOST)
        if (uri.port != -1 && uri.port !in 1..65535) return invalid(UrlValidation.Reason.INVALID_PORT)

        val queryKeys = uri.rawQuery.orEmpty()
            .split('&')
            .map { it.substringBefore('=').lowercase() }
            .toSet()
        return UrlValidation.Valid(
            url = candidate,
            isSecure = scheme == "https",
            hasEmbeddedCredentials = uri.rawUserInfo != null || queryKeys.any { it in credentialParams },
        )
    }

    private fun invalid(reason: UrlValidation.Reason) = UrlValidation.Invalid(reason)
}
