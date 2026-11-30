package com.yallapps.yalltv.core.data.sync

import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.data.smb.SMB_SOURCE_USER_PREFIX
import com.yallapps.yalltv.data.smb.SmbBrowser
import com.yallapps.yalltv.data.smb.SmbCredentialStore
import com.yallapps.yalltv.data.smb.SmbCredentials
import com.yallapps.yalltv.data.smb.SmbErrorKind
import com.yallapps.yalltv.domain.model.AddSourceError
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.repository.CredentialRepository
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/** Stream URL placeholder of a file on an SMB share: the path relative to the share. */
internal const val SMB_FILE_PREFIX = "smb-file:"
internal const val SMB_KEY = "smb:"

/** Playback URL of a share file: the source id stands in for the credentials ("smb://src12@nas/videos/film.mkv"). */
internal fun smbPlaybackUrl(sourceId: Long, shareUrl: String, path: String): String =
    SmbBrowser.fileUrl(shareUrl, path).replaceFirst("smb://", "smb://$SMB_SOURCE_USER_PREFIX$sourceId@")

/** Reads an SMB source's share and credentials for the player (blocking: called on a loader thread). */
class DataSmbCredentialStore @Inject constructor(
    private val sourceDao: SourceDao,
    private val credentialRepository: CredentialRepository,
) : SmbCredentialStore {
    override fun get(sourceId: Long): SmbCredentials? = runBlocking {
        val source = sourceDao.get(sourceId) ?: return@runBlocking null
        val secret = source.credentialRef?.let { credentialRepository.get(it) }
        SmbCredentials(source.location, secret?.username.orEmpty(), secret?.password.orEmpty())
    }
}

internal fun SmbErrorKind.toImportError(): ImportError = when (this) {
    SmbErrorKind.INVALID_URL, SmbErrorKind.NOT_FOUND -> ImportError.NOT_FOUND
    SmbErrorKind.AUTHENTICATION_FAILED -> ImportError.AUTHENTICATION_FAILED
    SmbErrorKind.NETWORK -> ImportError.NETWORK
}

internal fun SmbErrorKind.toAddSourceError(): AddSourceError = when (this) {
    SmbErrorKind.INVALID_URL, SmbErrorKind.NOT_FOUND -> AddSourceError.INVALID_SERVER
    SmbErrorKind.AUTHENTICATION_FAILED -> AddSourceError.AUTHENTICATION_FAILED
    SmbErrorKind.NETWORK -> AddSourceError.SERVER_UNREACHABLE
}

/** "Film.Name.2020.1080p" or "Film Name (2020)" → ("Film Name", 2020). */
internal fun titleAndYear(fileName: String): Pair<String, Int?> {
    val base = fileName.substringBeforeLast('.')
    val spaced = if (' ' !in base && base.count { it == '.' } >= 2) base.replace('.', ' ') else base.replace('_', ' ')
    val match = Regex("""^(.*?)[\s(\[]*((?:19|20)\d{2})(?:[)\]\s].*)?$""").find(spaced)
    val title = (match?.groupValues?.get(1) ?: spaced).trim().trimEnd('-', '(', '[').trim().ifEmpty { spaced.trim() }
    return title to match?.groupValues?.get(2)?.toIntOrNull()
}
