package com.yallapps.yalltv.domain.repository

/** How much the device can take, from its memory and processor. */
enum class DeviceTier { MODEST, STANDARD, POWERFUL }

/** Measured once per process; drives playback buffers, maximum resolution, previews and animations. */
interface DeviceCapabilities {
    val tier: DeviceTier
}
