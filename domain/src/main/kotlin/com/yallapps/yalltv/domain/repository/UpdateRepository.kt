package com.yallapps.yalltv.domain.repository

import com.yallapps.yalltv.domain.model.AppUpdate
import com.yallapps.yalltv.domain.model.UpdateCheckResult
import com.yallapps.yalltv.domain.model.UpdateDownloadResult
import kotlinx.coroutines.flow.Flow

/**
 * In-app updates for the sideloaded APK. The only request is a read of a public file on the YallApps site;
 * nothing about the user or the device is sent.
 */
interface UpdateRepository {
    /** Daily automatic check, on by default; the user can turn it off. */
    val autoCheck: Flow<Boolean>

    suspend fun setAutoCheck(enabled: Boolean)

    /** True when automatic checks are on and the last check is older than a day. */
    suspend fun isAutoCheckDue(): Boolean

    suspend fun check(): UpdateCheckResult

    suspend fun download(update: AppUpdate, onProgress: (Float) -> Unit): UpdateDownloadResult

    /** Version the user answered "Later" to in the startup prompt (0 = none). */
    suspend fun dismissedVersionCode(): Int

    suspend fun dismiss(versionCode: Int)
}

/** Hands a verified APK to the Android package installer. */
interface UpdateInstaller {
    /** Android 8+ asks the user once to allow YallTV to install apps. */
    fun canInstall(): Boolean

    /** Opens the system screen for that permission; false when the device has none. */
    fun openInstallPermissionSettings(): Boolean

    /** Opens the system installer for [path]; false when it cannot be started. */
    fun install(path: String): Boolean
}
