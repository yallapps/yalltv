package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.data.smb.SmbException
import com.yallapps.yalltv.data.smb.SmbCredentials
import com.yallapps.yalltv.data.smb.SmbBrowser
import com.yallapps.yalltv.core.data.sync.toAddSourceError
import com.yallapps.yalltv.data.jellyfin.JellyfinException
import com.yallapps.yalltv.data.jellyfin.JellyfinClient
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.data.sync.DefaultEpgSyncManager
import com.yallapps.yalltv.core.data.sync.DefaultSourceSyncManager
import com.yallapps.yalltv.core.data.sync.LocalFileAccess
import com.yallapps.yalltv.core.database.dao.SourceDao
import com.yallapps.yalltv.core.database.entity.SourceEntity
import com.yallapps.yalltv.core.security.Redactor
import com.yallapps.yalltv.core.security.UrlValidation
import com.yallapps.yalltv.core.security.UrlValidator
import com.yallapps.yalltv.data.stalker.StalkerClient
import com.yallapps.yalltv.data.stalker.StalkerCredentials
import com.yallapps.yalltv.data.stalker.StalkerErrorKind
import com.yallapps.yalltv.data.stalker.StalkerException
import com.yallapps.yalltv.data.xtream.XtreamClient
import com.yallapps.yalltv.data.xtream.XtreamCredentials
import com.yallapps.yalltv.data.xtream.XtreamErrorKind
import com.yallapps.yalltv.data.xtream.XtreamException
import com.yallapps.yalltv.domain.model.AddSourceError
import com.yallapps.yalltv.domain.model.AddSourceRequest
import com.yallapps.yalltv.domain.model.AddSourceResult
import com.yallapps.yalltv.domain.model.ImportError
import com.yallapps.yalltv.domain.model.Source
import com.yallapps.yalltv.domain.model.SourceCredentials
import com.yallapps.yalltv.domain.model.SourceType
import com.yallapps.yalltv.domain.repository.CredentialRepository
import com.yallapps.yalltv.domain.repository.SourceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject

class OfflineSourceRepository @Inject constructor(
    private val sourceDao: SourceDao,
    private val credentialRepository: CredentialRepository,
    private val syncManager: DefaultSourceSyncManager,
    private val xtreamClient: XtreamClient,
    private val localFileAccess: LocalFileAccess,
    private val clock: Clock,
    private val epgSync: DefaultEpgSyncManager? = null,
    /** Null in tests that do not add Stalker portals. */
    private val stalkerClient: StalkerClient? = null,
    /** Null in tests that do not add media servers. */
    private val jellyfinClient: JellyfinClient? = null,
    /** Null in tests that do not add shares. */
    private val smbBrowser: SmbBrowser? = null,
) : SourceRepository {

    override fun observeSources(): Flow<List<Source>> =
        sourceDao.observeAll().map { entities -> entities.mapNotNull { it.toDomainOrNull() } }

    override suspend fun count(): Int = sourceDao.count()

    override suspend fun add(request: AddSourceRequest): AddSourceResult {
        val name = request.name.trim()
        if (name.isEmpty()) return AddSourceResult.Invalid(AddSourceError.NAME_REQUIRED)

        val entity = when (request) {
            is AddSourceRequest.M3uUrl -> when (val validation = UrlValidator.validate(request.url)) {
                is UrlValidation.Invalid -> return AddSourceResult.Invalid(
                    if (validation.reason == UrlValidation.Reason.UNSUPPORTED_SCHEME) AddSourceError.UNSUPPORTED_URL else AddSourceError.INVALID_URL,
                )
                is UrlValidation.Valid -> newEntity(name, SourceType.M3U_URL, validation.url, credentialRef = null)
            }

            is AddSourceRequest.M3uFile -> {
                if (!request.contentUri.startsWith("content://")) return AddSourceResult.Invalid(AddSourceError.INVALID_URL)
                localFileAccess.persistReadPermission(request.contentUri)
                newEntity(name, SourceType.M3U_FILE, request.contentUri, credentialRef = null)
            }

            is AddSourceRequest.Xtream -> {
                val server = XtreamClient.normalizeServerUrl(request.serverUrl)
                    ?: return AddSourceResult.Invalid(AddSourceError.INVALID_SERVER)
                val username = request.username.trim()
                if (username.isEmpty() || request.password.isEmpty()) return AddSourceResult.Invalid(AddSourceError.CREDENTIALS_REQUIRED)
                try {
                    xtreamClient.authenticate(XtreamCredentials(server, username, request.password))
                } catch (e: XtreamException) {
                    return AddSourceResult.Invalid(e.kind.toAddSourceError())
                }
                val ref = UUID.randomUUID().toString()
                credentialRepository.store(ref, SourceCredentials(username, request.password))
                newEntity(name, SourceType.XTREAM, server, credentialRef = ref)
            }

            is AddSourceRequest.Stalker -> {
                val portal = StalkerClient.normalizePortalUrl(request.portalUrl)
                    ?: return AddSourceResult.Invalid(AddSourceError.INVALID_SERVER)
                val mac = StalkerClient.normalizeMac(request.mac) ?: return AddSourceResult.Invalid(AddSourceError.INVALID_MAC)
                val client = stalkerClient ?: return AddSourceResult.Invalid(AddSourceError.SERVER_UNREACHABLE)
                try {
                    client.authenticate(StalkerCredentials(portal, mac))
                } catch (e: StalkerException) {
                    return AddSourceResult.Invalid(e.kind.toAddSourceError())
                }
                val ref = UUID.randomUUID().toString()
                credentialRepository.store(ref, SourceCredentials(mac, ""))
                newEntity(name, SourceType.STALKER, portal, credentialRef = ref)
            }

            is AddSourceRequest.MediaServer -> {
                val client = jellyfinClient ?: return AddSourceResult.Invalid(AddSourceError.SERVER_UNREACHABLE)
                if (JellyfinClient.normalizeServerUrl(request.serverUrl) == null) return AddSourceResult.Invalid(AddSourceError.INVALID_SERVER)
                val username = request.username.trim()
                if (username.isEmpty()) return AddSourceResult.Invalid(AddSourceError.CREDENTIALS_REQUIRED)
                val session = try {
                    client.authenticate(request.serverUrl, username, request.password)
                } catch (e: JellyfinException) {
                    return AddSourceResult.Invalid(e.kind.toAddSourceError())
                }
                val ref = UUID.randomUUID().toString()
                credentialRepository.store(ref, SourceCredentials(session.userId, session.token))
                newEntity(name, SourceType.JELLYFIN, session.serverUrl, credentialRef = ref)
            }

            is AddSourceRequest.Share -> {
                val browser = smbBrowser ?: return AddSourceResult.Invalid(AddSourceError.SERVER_UNREACHABLE)
                val share = SmbBrowser.normalizeShareUrl(request.shareUrl) ?: return AddSourceResult.Invalid(AddSourceError.INVALID_SERVER)
                val username = request.username.trim()
                try {
                    browser.check(SmbCredentials(share, username, request.password))
                } catch (e: SmbException) {
                    return AddSourceResult.Invalid(e.kind.toAddSourceError())
                }
                val ref = if (username.isEmpty()) {
                    null
                } else {
                    UUID.randomUUID().toString().also { credentialRepository.store(it, SourceCredentials(username, request.password)) }
                }
                newEntity(name, SourceType.SMB, share, credentialRef = ref)
            }
        }
        val id = sourceDao.insert(entity)
        syncManager.refresh(id)
        return AddSourceResult.Added(id)
    }

    override suspend fun delete(sourceId: Long) {
        val source = sourceDao.get(sourceId) ?: return
        syncManager.forget(sourceId)
        epgSync?.forget(sourceId)
        sourceDao.deleteById(sourceId) // cascades to channels, categories, favorites, history
        source.credentialRef?.let { credentialRepository.remove(it) }
        if (source.type == SourceType.M3U_FILE.name) localFileAccess.releaseReadPermission(source.location)
        source.epgUrlOverride?.takeIf { it.startsWith("content://") }?.let(localFileAccess::releaseReadPermission)
    }

    override suspend fun deleteAll() {
        val all = sourceDao.allOnce()
        all.forEach {
            syncManager.forget(it.id)
            epgSync?.forget(it.id)
        }
        sourceDao.deleteAll()
        all.filter { it.type == SourceType.M3U_FILE.name }.forEach { localFileAccess.releaseReadPermission(it.location) }
        all.mapNotNull { it.epgUrlOverride?.takeIf { url -> url.startsWith("content://") } }.forEach(localFileAccess::releaseReadPermission)
    }

    private fun newEntity(name: String, type: SourceType, location: String, credentialRef: String?) = SourceEntity(
        name = name,
        type = type.name,
        location = location,
        credentialRef = credentialRef,
        createdAtEpochMillis = clock.nowEpochMillis(),
    )
}

/** Rows with an unknown type (e.g. written by a newer app version) are skipped instead of crashing. */
internal fun SourceEntity.toDomainOrNull(): Source? {
    val sourceType = SourceType.entries.firstOrNull { it.name == type } ?: return null
    return Source(
        id = id,
        name = name,
        type = sourceType,
        location = location,
        displayLocation = if (sourceType == SourceType.M3U_FILE) name else Redactor.redact(location),
        credentialRef = credentialRef,
        createdAtEpochMillis = createdAtEpochMillis,
        lastSyncAtEpochMillis = lastSyncAtEpochMillis,
        lastSyncError = lastSyncError?.let { error -> ImportError.entries.firstOrNull { it.name == error } ?: ImportError.UNKNOWN },
        epgUrl = epgUrl,
        accountExpiresAtEpochMillis = accountExpiresAtEpochMillis,
        customEpgUrl = epgUrlOverride?.let { if (it.startsWith("content://")) it else Redactor.redact(it) },
        epgSyncedAtEpochMillis = epgSyncedAtEpochMillis,
        epgError = epgError?.let { error -> ImportError.entries.firstOrNull { it.name == error } ?: ImportError.UNKNOWN },
    )
}

internal fun XtreamErrorKind.toAddSourceError(): AddSourceError = when (this) {
    XtreamErrorKind.INVALID_SERVER_URL -> AddSourceError.INVALID_SERVER
    XtreamErrorKind.NETWORK, XtreamErrorKind.TIMEOUT -> AddSourceError.SERVER_UNREACHABLE
    XtreamErrorKind.HTTP_ERROR, XtreamErrorKind.INVALID_RESPONSE -> AddSourceError.INVALID_SERVER_RESPONSE
    XtreamErrorKind.AUTHENTICATION_FAILED -> AddSourceError.AUTHENTICATION_FAILED
    XtreamErrorKind.ACCOUNT_EXPIRED -> AddSourceError.ACCOUNT_EXPIRED
    XtreamErrorKind.ACCOUNT_DISABLED -> AddSourceError.ACCOUNT_DISABLED
}

internal fun StalkerErrorKind.toAddSourceError(): AddSourceError = when (this) {
    StalkerErrorKind.INVALID_PORTAL, StalkerErrorKind.HTTP_ERROR -> AddSourceError.INVALID_SERVER
    StalkerErrorKind.INVALID_MAC -> AddSourceError.INVALID_MAC
    StalkerErrorKind.NETWORK, StalkerErrorKind.TIMEOUT -> AddSourceError.SERVER_UNREACHABLE
    StalkerErrorKind.AUTHENTICATION_FAILED -> AddSourceError.AUTHENTICATION_FAILED
    StalkerErrorKind.INVALID_RESPONSE -> AddSourceError.INVALID_SERVER_RESPONSE
}
