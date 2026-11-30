package com.yallapps.yalltv.core.data.sync

import com.yallapps.yalltv.data.jellyfin.JellyfinErrorKind
import com.yallapps.yalltv.data.jellyfin.JellyfinSession
import com.yallapps.yalltv.domain.model.AddSourceError
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.SourceCredentials

/** Stream URL placeholder of a Jellyfin item; the playable URL (with the token) is built at play time. */
internal const val JELLYFIN_ITEM_PREFIX = "jellyfin-item:"

/** Stable keys of Jellyfin items: they also tell which resume points to send back to the server. */
internal const val JELLYFIN_MOVIE_KEY = "jf:"
internal const val JELLYFIN_EPISODE_KEY = "jf-ep:"
internal const val JELLYFIN_SERIES_KEY = "jf-series:"

/** The stored credentials of a Jellyfin source are the user id and the access token. */
internal fun SourceCredentials.toJellyfinSession(serverUrl: String) = JellyfinSession(serverUrl, username, password)

internal fun JellyfinErrorKind.toImportError(): ImportError = when (this) {
    JellyfinErrorKind.INVALID_SERVER -> ImportError.NOT_FOUND
    JellyfinErrorKind.NETWORK -> ImportError.NETWORK
    JellyfinErrorKind.TIMEOUT -> ImportError.TIMEOUT
    JellyfinErrorKind.HTTP_ERROR -> ImportError.SERVER_ERROR
    JellyfinErrorKind.AUTHENTICATION_FAILED -> ImportError.AUTHENTICATION_FAILED
    JellyfinErrorKind.INVALID_RESPONSE -> ImportError.INVALID_RESPONSE
}

internal fun JellyfinErrorKind.toAddSourceError(): AddSourceError = when (this) {
    JellyfinErrorKind.INVALID_SERVER, JellyfinErrorKind.HTTP_ERROR -> AddSourceError.INVALID_SERVER
    JellyfinErrorKind.NETWORK, JellyfinErrorKind.TIMEOUT -> AddSourceError.SERVER_UNREACHABLE
    JellyfinErrorKind.AUTHENTICATION_FAILED -> AddSourceError.AUTHENTICATION_FAILED
    JellyfinErrorKind.INVALID_RESPONSE -> AddSourceError.INVALID_SERVER_RESPONSE
}
