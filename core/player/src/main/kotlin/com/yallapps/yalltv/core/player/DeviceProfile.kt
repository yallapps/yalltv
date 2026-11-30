package com.yallapps.yalltv.core.player

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import com.yallapps.yalltv.domain.repository.DeviceCapabilities
import com.yallapps.yalltv.domain.repository.DeviceTier
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

/**
 * Adaptive profile: the device tier (memory, cores) and the network decide how much the player buffers and the
 * largest picture it picks. On phones the picture is capped to the screen the app draws on, not the panel's
 * native resolution, and to 720p on metered (mobile) data.
 */
@Singleton
class DeviceProfile @Inject constructor(@ApplicationContext private val context: Context) : DeviceCapabilities {

    override val tier: DeviceTier = run {
        val manager = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { info -> manager?.getMemoryInfo(info) }
        tierOf(
            totalMemoryBytes = memory.totalMem,
            lowRamDevice = manager?.isLowRamDevice == true,
            cores = Runtime.getRuntime().availableProcessors(),
        )
    }

    private val isTv: Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    /** Largest video (width to height, landscape) worth decoding now; null for no cap. */
    fun maxVideoSize(): Pair<Int, Int>? {
        val caps = buildList {
            if (tier == DeviceTier.MODEST) add(FULL_HD)
            if (!isTv) {
                val metrics = context.resources.displayMetrics
                add(max(metrics.widthPixels, metrics.heightPixels) to min(metrics.widthPixels, metrics.heightPixels))
                if (isMetered()) add(HD)
            }
        }
        return caps.minByOrNull { it.first * it.second }
    }

    private fun isMetered(): Boolean =
        runCatching { context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true }.getOrDefault(false)

    companion object {
        private val FULL_HD = 1920 to 1080
        private val HD = 1280 to 720
        private const val GB = 1024L * 1024 * 1024

        fun tierOf(totalMemoryBytes: Long, lowRamDevice: Boolean, cores: Int): DeviceTier = when {
            lowRamDevice || totalMemoryBytes in 1 until (3 * GB / 2) || cores <= 2 -> DeviceTier.MODEST
            totalMemoryBytes >= 3 * GB && cores >= 6 -> DeviceTier.POWERFUL
            else -> DeviceTier.STANDARD
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DeviceProfileModule {
    @Binds
    abstract fun bindDeviceCapabilities(impl: DeviceProfile): DeviceCapabilities
}
