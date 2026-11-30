package com.yallapps.yalltv.core.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.yallapps.yalltv.data.smb.SmbBrowser
import com.yallapps.yalltv.data.smb.SmbCredentialStore
import com.yallapps.yalltv.core.common.AppBuildInfo
import com.yallapps.yalltv.core.common.RuntimeSettings
import com.yallapps.yalltv.domain.model.PlaybackSource
import com.yallapps.yalltv.domain.model.StreamFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * Creates players configured for live IPTV on TV-class hardware:
 * hardware decoders first with automatic fallback to other decoders, audio focus handled by the
 * player, network wake lock while playing, shared OkHttp stack (per-stream User-Agent/Referer).
 */
@OptIn(UnstableApi::class)
class YallPlayerFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val buildInfo: AppBuildInfo,
    private val runtime: RuntimeSettings,
    private val profile: DeviceProfile,
    private val smbBrowser: SmbBrowser,
    private val smbCredentials: SmbCredentialStore,
) {
    fun create(): ExoPlayer {
        val renderers = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        return ExoPlayer.Builder(context, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .apply {
                // Memory-saving mode or a modest device: a shorter buffer (default holds up to 50 s of media in memory).
                if (runtime.memorySaver || profile.tier == com.yallapps.yalltv.domain.repository.DeviceTier.MODEST) {
                    setLoadControl(
                        androidx.media3.exoplayer.DefaultLoadControl.Builder()
                            .setBufferDurationsMs(SAVER_MIN_BUFFER_MS, SAVER_MAX_BUFFER_MS, SAVER_PLAYBACK_MS, SAVER_REBUFFER_MS)
                            .build(),
                    )
                }
            }
            .build()
            .also { player ->
                profile.maxVideoSize()?.let { (width, height) ->
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setMaxVideoSize(width, height).build()
                }
            }
    }

    fun mediaSource(source: PlaybackSource): MediaSource {
        if (source.url.startsWith("smb://")) {
            // Files of an SMB share: read with seeking by the SMB data source (credentials looked up by source id).
            return ProgressiveMediaSource.Factory(SmbDataSource.Factory(smbBrowser, smbCredentials)).createMediaSource(MediaItem.fromUri(source.url))
        }
        val dataSourceFactory = OkHttpDataSource.Factory(httpClient)
            .setUserAgent(source.userAgent ?: "YallTV/${buildInfo.versionName} (Android)")
            .apply { source.referrer?.let { setDefaultRequestProperties(mapOf("Referer" to it)) } }
        val item = MediaItem.Builder()
            .setUri(source.url)
            .apply { if (source.format == StreamFormat.HLS) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setMaxPlaybackSpeed(1.02f).build())
            .build()
        return DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(item)
    }

    private companion object {
        const val SAVER_MIN_BUFFER_MS = 10_000
        const val SAVER_MAX_BUFFER_MS = 20_000
        const val SAVER_PLAYBACK_MS = 1_500
        const val SAVER_REBUFFER_MS = 3_000
    }
}
