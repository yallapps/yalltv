package com.yallapps.yalltv.core.updates

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.domain.model.AppUpdate
import com.yallapps.yalltv.domain.model.UpdateCheckResult
import com.yallapps.yalltv.domain.model.UpdateDownloadResult
import com.yallapps.yalltv.domain.repository.UpdateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the release manifest from the YallApps site (GitHub Pages) and downloads the APK from GitHub
 * Releases. Test builds (`-rc`) follow `beta.json`, every other build `latest.json`.
 */
@Singleton
class SiteUpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val buildInfo: AppBuildInfo,
    private val clock: Clock,
    @Dispatcher(YallDispatcher.IO) private val io: CoroutineDispatcher,
) : UpdateRepository {

    private val prefs: SharedPreferences = context.getSharedPreferences("yalltv_updates", Context.MODE_PRIVATE)
    private val autoCheckState = MutableStateFlow(prefs.getBoolean(KEY_AUTO, true))

    override val autoCheck: Flow<Boolean> = autoCheckState.asStateFlow()

    override suspend fun setAutoCheck(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO, enabled) }
        autoCheckState.value = enabled
    }

    override suspend fun isAutoCheckDue(): Boolean {
        if (!autoCheckState.value || buildInfo.isDebug) return false
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        val now = clock.nowEpochMillis()
        return now - last >= CHECK_INTERVAL_MILLIS || now < last
    }

    override suspend fun check(): UpdateCheckResult = withContext(io) {
        // Debug builds have their own application id: a release APK would install as a second app.
        if (buildInfo.isDebug) return@withContext UpdateCheckResult.UpToDate
        val channel = if (buildInfo.versionName.contains("-rc")) "beta.json" else "latest.json"
        val request = Request.Builder()
            .url("$SITE_BASE/$channel")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .build()
        try {
            val body = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext UpdateCheckResult.Failed
                response.body?.string() ?: return@withContext UpdateCheckResult.Failed
            }
            prefs.edit { putLong(KEY_LAST_CHECK, clock.nowEpochMillis()) }
            val update = UpdateManifestParser.parse(body) ?: return@withContext UpdateCheckResult.Failed
            if (update.versionCode > buildInfo.versionCode) {
                UpdateCheckResult.Available(UpdateManifestParser.forInstalled(update, buildInfo.versionCode))
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            UpdateCheckResult.Failed
        }
    }

    override suspend fun download(update: AppUpdate, onProgress: (Float) -> Unit): UpdateDownloadResult = withContext(io) {
        if (!UpdateManifestParser.isTrustedDownload(update.apkUrl)) return@withContext UpdateDownloadResult.Failed
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only one update kept at a time
        val target = File(dir, "yalltv-${update.versionCode}.apk")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            client.newCall(Request.Builder().url(update.apkUrl).build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext UpdateDownloadResult.Failed
                val body = response.body ?: return@withContext UpdateDownloadResult.Failed
                val total = body.contentLength()
                var done = 0L
                var lastPercent = -1
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            done += read
                            if (total > 0) {
                                val percent = (done * 100 / total).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent / 100f)
                                }
                            }
                        }
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (actual != update.sha256) {
                target.delete()
                UpdateDownloadResult.ChecksumMismatch
            } else {
                UpdateDownloadResult.Ready(target.absolutePath)
            }
        } catch (e: CancellationException) {
            target.delete()
            throw e
        } catch (_: IOException) {
            target.delete()
            UpdateDownloadResult.Failed
        }
    }

    override suspend fun dismissedVersionCode(): Int = prefs.getInt(KEY_DISMISSED, 0)

    override suspend fun dismiss(versionCode: Int) {
        prefs.edit { putInt(KEY_DISMISSED, versionCode) }
    }

    private companion object {
        const val SITE_BASE = "https://yallapps.github.io/yalltv"
        const val CHECK_INTERVAL_MILLIS = 24L * 60 * 60 * 1000
        const val KEY_AUTO = "auto_check"
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_DISMISSED = "dismissed_version_code"
    }
}
