package com.yallapps.yalltv.core.updates

import com.yallapps.yalltv.domain.model.AppUpdate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

/** Shape of `<site>/yalltv/latest.json` written by the release workflow (unknown fields are ignored). */
@Serializable
internal data class UpdateManifest(
    val app: String,
    val version: String,
    val versionCode: Int,
    val minSupportedVersionCode: Int = 0,
    val assets: Map<String, ManifestAsset> = emptyMap(),
    val notes: String = "",
)

@Serializable
internal data class ManifestAsset(val name: String, val url: String, val sha256: String)

internal object UpdateManifestParser {
    const val APP_ID = "yalltv"
    private const val ASSET = "universal"
    private val SHA256 = Regex("^[0-9a-f]{64}$")
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Returns the update described by [text], or null when the file is not a valid YallTV manifest.
     * Only an HTTPS download on github.com with a well-formed checksum is accepted.
     */
    fun parse(text: String): AppUpdate? {
        val manifest = runCatching { json.decodeFromString(UpdateManifest.serializer(), text) }.getOrNull() ?: return null
        if (manifest.app != APP_ID || manifest.versionCode <= 0 || manifest.version.isBlank()) return null
        val asset = manifest.assets[ASSET] ?: return null
        val sha = asset.sha256.lowercase()
        if (!SHA256.matches(sha) || !isTrustedDownload(asset.url)) return null
        return AppUpdate(
            versionName = manifest.version,
            versionCode = manifest.versionCode,
            notes = manifest.notes.trim(),
            apkUrl = asset.url,
            sha256 = sha,
            minSupportedVersionCode = manifest.minSupportedVersionCode.coerceAtLeast(0),
        )
    }

    /** Marks [update] as required when the installed build is below the manifest's minimum supported versionCode. */
    fun forInstalled(update: AppUpdate, installedVersionCode: Int): AppUpdate =
        update.copy(required = installedVersionCode < update.minSupportedVersionCode)

    fun isTrustedDownload(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme == "https" && uri.host == "github.com" && uri.path.orEmpty().startsWith("/yallapps/")
    }
}
