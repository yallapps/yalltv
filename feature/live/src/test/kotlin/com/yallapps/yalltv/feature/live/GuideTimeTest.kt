package com.yallapps.yalltv.feature.live

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

/** Guide days follow the device timezone, whatever the offsets used by the XMLTV file. */
class GuideTimeTest {

    private val original = TimeZone.getDefault()

    @Before
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))

    @After
    fun tearDown() = TimeZone.setDefault(original)

    @Test
    fun `local day starts at local midnight`() {
        val now = 1_700_000_000_000L // 2023-11-14 22:13:20 UTC = 23:13:20 in Paris
        assertEquals(1_699_916_400_000L, localDayStart(now, 0)) // 2023-11-14 00:00 Paris
        assertEquals(1_700_002_800_000L, localDayStart(now, 1)) // 2023-11-15 00:00 Paris
    }

    @Test
    fun `days across a daylight saving change are still midnight to midnight`() {
        val beforeDst = 1_711_800_000_000L // 2024-03-30 12:00 UTC (13:00 Paris, winter time)
        val start = localDayStart(beforeDst, 1) // 2024-03-31: 23-hour day
        assertEquals(1_711_839_600_000L, start) // 2024-03-31 00:00 +01:00
        assertEquals(23 * 3_600_000L, localDayStart(beforeDst, 2) - start)
    }
}
