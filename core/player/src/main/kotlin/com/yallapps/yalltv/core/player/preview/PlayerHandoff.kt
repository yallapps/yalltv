package com.yallapps.yalltv.core.player.preview

import android.app.ActivityManager
import android.content.Context
import com.yallapps.yalltv.core.common.RuntimeSettings
import androidx.media3.exoplayer.ExoPlayer
import com.yallapps.yalltv.domain.model.PlaybackSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Passes a playing preview player from the channel list to the full-screen player, so OK goes full
 * screen without reconnecting. Only one player waits at a time; one that is not taken is released.
 */
@Singleton
class PlayerHandoff @Inject constructor() {

    class Handed(val channelId: Long, val player: ExoPlayer, val source: PlaybackSource)

    private var pending: Handed? = null

    @Synchronized
    fun put(handed: Handed) {
        pending?.takeIf { it.player !== handed.player }?.player?.release()
        pending = handed
    }

    /** The waiting player when it plays [channelId]; any other waiting player is released. */
    @Synchronized
    fun take(channelId: Long): Handed? {
        val handed = pending ?: return null
        pending = null
        if (handed.channelId == channelId) return handed
        handed.player.release()
        return null
    }
}

/** Whether the device can afford a second decoder and stream for list previews. */
class PreviewSupport @Inject constructor(
    @ApplicationContext context: Context,
    private val runtime: RuntimeSettings,
    private val profile: com.yallapps.yalltv.core.player.DeviceProfile,
) {
    /** Off in memory-saving mode and on modest devices too. */
    val enabled: Boolean get() = capable && !runtime.memorySaver && profile.tier != com.yallapps.yalltv.domain.repository.DeviceTier.MODEST

    private val capable: Boolean = run {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return@run false
        val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
        !manager.isLowRamDevice && memory.totalMem >= MIN_TOTAL_MEMORY
    }

    private companion object {
        const val MIN_TOTAL_MEMORY = 1_500L * 1024 * 1024
    }
}
