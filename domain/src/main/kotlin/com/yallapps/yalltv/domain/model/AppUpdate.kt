package com.yallapps.yalltv.domain.model

/** A newer YallTV build published on the YallApps site (`latest.json`, or `beta.json` for test builds). */
data class AppUpdate(
    val versionName: String,
    val versionCode: Int,
    val notes: String,
    val apkUrl: String,
    /** Lower-case hex SHA-256 of the APK, checked before the installer is opened. */
    val sha256: String,
    /** Builds below this versionCode are no longer supported (`minSupportedVersionCode` of the manifest). */
    val minSupportedVersionCode: Int = 0,
    /** The installed build is below [minSupportedVersionCode]: the update cannot be postponed. */
    val required: Boolean = false,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class Available(val update: AppUpdate) : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

sealed interface UpdateDownloadResult {
    /** Verified APK in app-private storage, ready for the system installer. */
    data class Ready(val path: String) : UpdateDownloadResult
    data object ChecksumMismatch : UpdateDownloadResult
    data object Failed : UpdateDownloadResult
}
