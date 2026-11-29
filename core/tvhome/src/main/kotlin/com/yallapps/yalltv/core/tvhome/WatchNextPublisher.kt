package com.yallapps.yalltv.core.tvhome

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.BaseColumns
import android.media.tv.TvContract
import androidx.annotation.RequiresApi
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.core.common.Dispatcher
import com.yallapps.yalltv.core.common.YallDispatcher
import com.yallapps.yalltv.domain.model.ContentType
import com.yallapps.yalltv.domain.model.ContinueWatchingItem
import com.yallapps.yalltv.domain.repository.VodRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mirrors the active profile's "Continue watching" list into the Android TV / Google TV home screen
 * ("Play next" / "Continue watching" row) through the TV provider. Entries open YallTV with a
 * `yalltv://play/<type>/<id>` link. TV devices on Android 8+ only; elsewhere it does nothing.
 * Only titles and artwork already shown in the app are written, and only on this device.
 */
@Singleton
class WatchNextPublisher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vodRepository: VodRepository,
    @ApplicationScope private val scope: CoroutineScope,
    @Dispatcher(YallDispatcher.IO) private val io: CoroutineDispatcher,
) {
    private var started = false

    fun start() {
        if (started || !isSupported()) return
        started = true
        scope.launch(io) {
            vodRepository.observeContinueWatching(MAX_ITEMS).distinctUntilChanged().collectLatest { items ->
                // The TV provider can be missing or refuse writes on some devices.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) runCatching { sync(items) }
            }
        }
    }

    private fun isSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    @RequiresApi(Build.VERSION_CODES.O)
    private fun sync(items: List<ContinueWatchingItem>) {
        val resolver = context.contentResolver
        // The provider only returns this app's own rows.
        val existing = mutableMapOf<String, Long>()
        // Columns are read directly: WatchNextProgram's getter for the internal id is library-private.
        val projection = arrayOf(BaseColumns._ID, TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID)
        resolver.query(TvContractCompat.WatchNextPrograms.CONTENT_URI, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val key = cursor.getString(1) ?: continue
                existing[key] = cursor.getLong(0)
            }
        }
        val now = System.currentTimeMillis()
        items.filter { it.type != ContentType.LIVE && it.progress.resumable }.forEachIndexed { index, item ->
            val key = keyOf(item)
            val values = WatchNextProgram.Builder()
                .setType(if (item.type == ContentType.MOVIE) TvContractCompat.PreviewPrograms.TYPE_MOVIE else TvContractCompat.PreviewPrograms.TYPE_TV_EPISODE)
                .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                // Keeps the app's order: the most recent first.
                .setLastEngagementTimeUtcMillis(now - index * 1_000L)
                .setTitle(item.title)
                .setDescription(item.subtitle)
                .apply { item.posterUrl?.takeIf { it.startsWith("http") }?.let { setPosterArtUri(Uri.parse(it)) } }
                .setDurationMillis(item.progress.durationMillis.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
                .setLastPlaybackPositionMillis(item.progress.positionMillis.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
                .setInternalProviderId(key)
                .setIntentUri(DeepLink.playUri(item.type, item.contentId))
                .build()
                .toContentValues()
            val id = existing.remove(key)
            if (id != null) {
                resolver.update(TvContractCompat.buildWatchNextProgramUri(id), values, null, null)
            } else {
                resolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
            }
        }
        // Finished, removed or from another profile: take them off the home screen.
        existing.values.forEach { resolver.delete(TvContractCompat.buildWatchNextProgramUri(it), null, null) }
    }

    private fun keyOf(item: ContinueWatchingItem) = "yalltv-${item.type.name.lowercase()}-${item.contentId}"

    private companion object {
        const val MAX_ITEMS = 20
    }
}

/** `yalltv://play/<movie|episode>/<id>` links used by the TV home screen. */
object DeepLink {
    const val SCHEME = "yalltv"
    private const val HOST_PLAY = "play"

    fun playUri(type: ContentType, contentId: Long): Uri = Uri.Builder()
        .scheme(SCHEME)
        .authority(HOST_PLAY)
        .appendPath(type.name.lowercase())
        .appendPath(contentId.toString())
        .build()

    /** The content a link points to, or null when it is not a YallTV play link. */
    fun parsePlay(uri: Uri?): Pair<ContentType, Long>? {
        if (uri == null || uri.scheme != SCHEME || uri.host != HOST_PLAY) return null
        val segments = uri.pathSegments
        if (segments.size != 2) return null
        val type = when (segments[0]) {
            "movie" -> ContentType.MOVIE
            "episode" -> ContentType.EPISODE
            else -> return null
        }
        val id = segments[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
        return type to id
    }
}
