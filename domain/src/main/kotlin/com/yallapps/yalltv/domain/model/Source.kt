package com.yallapps.yalltv.domain.model

/** The kind of user-provided source. YallTV never ships or suggests sources. */
enum class SourceType {
    /** Remote M3U / M3U8 playlist URL. */
    M3U_URL,

    /** M3U / M3U8 playlist file picked from local storage. */
    M3U_FILE,

    /** Xtream Codes compatible server (URL + username + password). */
    XTREAM,

    /** Stalker / Ministra portal identified by a MAC address (live TV). */
    STALKER,

    /** The user's own Jellyfin or Emby server (movies and series, resume points synced). */
    JELLYFIN,

    /** A shared folder on the local network (SMB: NAS, Windows share): its video files. */
    SMB,
}

/**
 * A content source added by the user.
 *
 * Secrets are never part of this model: [credentialRef] points to an entry in the encrypted
 * [com.yallapps.yalltv.domain.repository.CredentialRepository].
 */
data class Source(
    val id: Long,
    val name: String,
    val type: SourceType,
    /** Remote URL, local content URI or Xtream server base URL. */
    val location: String,
    /** Safe to display: credentials masked, file sources shown by name. */
    val displayLocation: String = location,
    val credentialRef: String?,
    val createdAtEpochMillis: Long,
    val lastSyncAtEpochMillis: Long? = null,
    /** Last failed import, if the most recent attempt failed (previous content is kept). */
    val lastSyncError: ImportError? = null,
    /** EPG URL announced by the playlist header (used by the guide in a later phase). */
    val epgUrl: String? = null,
    /** Account expiry reported by an Xtream server, informational only. */
    val accountExpiresAtEpochMillis: Long? = null,
    /** XMLTV URL or file chosen by the user, replacing the automatic guide. */
    val customEpgUrl: String? = null,
    val epgSyncedAtEpochMillis: Long? = null,
    val epgError: ImportError? = null,
)

/** Username/password pair for an Xtream source. [toString] never reveals the values. */
class SourceCredentials(val username: String, val password: String) {
    override fun toString(): String = "SourceCredentials(username=***, password=***)"
    override fun equals(other: Any?): Boolean =
        other is SourceCredentials && other.username == username && other.password == password
    override fun hashCode(): Int = 31 * username.hashCode() + password.hashCode()
}

/** What the user asks to add. Validation happens in the repository, never in the UI only. */
sealed interface AddSourceRequest {
    val name: String

    data class M3uUrl(override val name: String, val url: String) : AddSourceRequest
    data class M3uFile(override val name: String, val contentUri: String) : AddSourceRequest
    class Xtream(override val name: String, val serverUrl: String, val username: String, val password: String) : AddSourceRequest {
        override fun toString() = "Xtream(name=$name, serverUrl=$serverUrl, username=***, password=***)"
    }

    /** The MAC address is the subscriber's secret: never logged. */
    class Stalker(override val name: String, val portalUrl: String, val mac: String) : AddSourceRequest {
        override fun toString() = "Stalker(name=$name, portalUrl=$portalUrl, mac=***)"
    }

    /** Jellyfin or Emby: the password is used once to get a token and is not stored. */
    class MediaServer(override val name: String, val serverUrl: String, val username: String, val password: String) : AddSourceRequest {
        override fun toString() = "MediaServer(name=$name, serverUrl=$serverUrl, username=***, password=***)"
    }

    /** SMB share; an empty username signs in as guest. */
    class Share(override val name: String, val shareUrl: String, val username: String, val password: String) : AddSourceRequest {
        override fun toString() = "Share(name=$name, shareUrl=$shareUrl, username=***, password=***)"
    }
}

sealed interface AddSourceResult {
    data class Added(val sourceId: Long) : AddSourceResult
    data class Invalid(val reason: AddSourceError) : AddSourceResult
}

enum class AddSourceError {
    NAME_REQUIRED,
    INVALID_URL,
    UNSUPPORTED_URL,
    INVALID_SERVER,
    CREDENTIALS_REQUIRED,
    AUTHENTICATION_FAILED,
    ACCOUNT_EXPIRED,
    ACCOUNT_DISABLED,
    SERVER_UNREACHABLE,
    INVALID_SERVER_RESPONSE,
    INVALID_MAC,
}
