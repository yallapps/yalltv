package com.yallapps.yalltv.core.player

import com.yallapps.yalltv.domain.repository.DeviceTier
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceProfileTest {

    private val gb = 1024L * 1024 * 1024

    @Test
    fun `tiers follow memory and cores`() {
        assertEquals(DeviceTier.MODEST, DeviceProfile.tierOf(4 * gb, lowRamDevice = true, cores = 8))
        assertEquals(DeviceTier.MODEST, DeviceProfile.tierOf(1 * gb, lowRamDevice = false, cores = 4))
        assertEquals(DeviceTier.MODEST, DeviceProfile.tierOf(2 * gb, lowRamDevice = false, cores = 2))
        assertEquals(DeviceTier.STANDARD, DeviceProfile.tierOf(2 * gb, lowRamDevice = false, cores = 4))
        assertEquals(DeviceTier.POWERFUL, DeviceProfile.tierOf(4 * gb, lowRamDevice = false, cores = 8))
        assertEquals(DeviceTier.STANDARD, DeviceProfile.tierOf(0, lowRamDevice = false, cores = 4)) // unknown memory
    }
}
