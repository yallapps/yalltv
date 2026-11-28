package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.data.playlist.M3uCatchup
import com.yallapps.yalltv.domain.model.Catchup
import com.yallapps.yalltv.domain.model.CatchupType
import com.yallapps.yalltv.domain.model.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Synthetic URLs only. Programme: 2026-11-28 20:30 → 22:00 UTC, replayed at 23:00 UTC. */
class CatchupUrlsTest {

    private val start = 1_795_897_800_000L // 2026-11-28 20:30:00 UTC
    private val stop = start + 90 * 60_000L // 22:00
    private val now = start + 150 * 60_000L // 23:00
    private val paris = TimeZone.getTimeZone("Europe/Paris")

    private fun url(type: CatchupType, live: String, source: String? = null) =
        CatchupUrls.m3u(type, live, source, start, stop, now, paris)

    @Test
    fun `default fills a complete template`() {
        assertEquals(
            "https://example.invalid/arch/1795897800-5400.ts?end=1795903200&now=1795906800",
            url(CatchupType.DEFAULT, "https://example.invalid/live.ts", "https://example.invalid/arch/{utc}-{duration}.ts?end={utcend}&now={lutc}"),
        )
    }

    @Test
    fun `dollar placeholders, divisors and offsets`() {
        assertEquals(
            "https://example.invalid/a?s=1795897800&e=1795903200&n=1795906800&t=1795906800&min=90&off=150",
            url(
                CatchupType.DEFAULT,
                "https://example.invalid/live",
                "https://example.invalid/a?s=\${start}&e=\${end}&n=\${now}&t=\${timestamp}&min={duration:60}&off={offset:60}",
            ),
        )
    }

    @Test
    fun `date parts use the device zone, formatted times use UTC`() {
        assertEquals(
            "https://example.invalid/2026/11/28/21-30-00?utc=2026-11-28 20:30:00",
            url(CatchupType.DEFAULT, "https://example.invalid/live", "https://example.invalid/{Y}/{m}/{d}/{H}-{M}-{S}?utc={utc:Y-m-d H:M:S}"),
        )
    }

    @Test
    fun `unknown placeholders are kept`() {
        assertEquals(
            "https://example.invalid/x?a={foo}",
            url(CatchupType.DEFAULT, "https://example.invalid/live", "https://example.invalid/x?a={foo}"),
        )
    }

    @Test
    fun `append adds the template to the live url`() {
        assertEquals(
            "https://example.invalid/live.m3u8?utc=1795897800&lutc=1795906800",
            url(CatchupType.APPEND, "https://example.invalid/live.m3u8", "?utc={utc}&lutc={lutc}"),
        )
    }

    @Test
    fun `shift adds utc and lutc, keeping an existing query`() {
        assertEquals("https://example.invalid/live.ts?utc=1795897800&lutc=1795906800", url(CatchupType.SHIFT, "https://example.invalid/live.ts"))
        assertEquals(
            "https://example.invalid/live.ts?token=a&utc=1795897800&lutc=1795906800",
            url(CatchupType.SHIFT, "https://example.invalid/live.ts?token=a"),
        )
    }

    @Test
    fun `flussonic hls and mpegts paths`() {
        assertEquals(
            "https://example.invalid/ch1/index-1795897800-5400.m3u8?token=a",
            url(CatchupType.FLUSSONIC, "https://example.invalid/ch1/index.m3u8?token=a"),
        )
        assertEquals(
            "https://example.invalid/ch1/mono-1795897800-5400.m3u8",
            url(CatchupType.FLUSSONIC, "https://example.invalid/ch1/mono.m3u8"),
        )
        assertEquals(
            "https://example.invalid/ch1/timeshift_abs-1795897800.ts?token=a",
            url(CatchupType.FLUSSONIC, "https://example.invalid/ch1/mpegts?token=a"),
        )
        assertNull(url(CatchupType.FLUSSONIC, "https://example.invalid/ch1/stream.mp4"))
    }

    @Test
    fun `xc rewrites an xtream live url to its timeshift path`() {
        assertEquals(
            "http://example.invalid:8080/timeshift/user/pass/90/2026-11-28:21-30/42.ts",
            url(CatchupType.XC, "http://example.invalid:8080/live/user/pass/42.m3u8"),
        )
        assertEquals(
            "http://example.invalid:8080/timeshift/user/pass/90/2026-11-28:21-30/42.ts",
            url(CatchupType.XC, "http://example.invalid:8080/user/pass/42"),
        )
        assertNull(url(CatchupType.XC, "https://example.invalid/hls/news.m3u8"))
    }

    @Test
    fun `missing template and xtream scheme give no url`() {
        assertNull(url(CatchupType.DEFAULT, "https://example.invalid/live"))
        assertNull(url(CatchupType.APPEND, "https://example.invalid/live"))
        assertNull(url(CatchupType.XTREAM, "https://example.invalid/live"))
    }

    @Test
    fun `scheme of an m3u channel`() {
        fun type(type: String?, source: String?) = CatchupUrls.typeForM3u(M3uCatchup(type, 3, source))
        assertEquals(CatchupType.DEFAULT, type("default", "https://example.invalid/{utc}"))
        assertEquals(CatchupType.APPEND, type("default", "?utc={utc}"))
        assertNull(type("default", null))
        assertEquals(CatchupType.APPEND, type("append", "?utc={utc}"))
        assertNull(type("append", null))
        assertEquals(CatchupType.SHIFT, type("shift", null))
        assertEquals(CatchupType.SHIFT, type("timeshift", null))
        assertEquals(CatchupType.FLUSSONIC, type("fs", null))
        assertEquals(CatchupType.XC, type("xc", null))
        assertEquals(CatchupType.DEFAULT, type(null, "https://example.invalid/{utc}"))
        assertEquals(CatchupType.APPEND, type("vod", "&utc={utc}"))
        assertNull(type("vod", null))
    }

    @Test
    fun `channel entity keeps the replay settings`() {
        val channel = ChannelEntity(
            sourceId = 1, generation = 1, categoryId = null, stableKey = "k", kind = "LIVE", name = "A", normalizedName = "a",
            logoUrl = null, tvgId = null, tvgName = null, number = null, streamUrl = "https://example.invalid/a.ts",
            xtreamStreamId = null, containerExtension = null, userAgent = null, referrer = null, position = 0,
        )
        val replay = channel.withCatchup(M3uCatchup("append", 4, "?utc={utc}"))
        assertEquals(CatchupType.APPEND.name, replay.catchupType)
        assertEquals(4, replay.catchupDays)
        assertEquals("?utc={utc}", replay.catchupSource)
        assertEquals(channel, channel.withCatchup(null))
        assertEquals(channel, channel.withCatchup(M3uCatchup("append", 4, null)))
    }

    @Test
    fun `programmes are replayable once started and within the window`() {
        val day = 24L * 60 * 60 * 1000
        fun programme(startAt: Long, stopAt: Long) = Programme(1, "P", null, null, null, startAt, stopAt)
        assertTrue(Catchup.isAvailable(programme(start, stop), 1, now))
        assertTrue("on air: replay from the start", Catchup.isAvailable(programme(now - 60_000, now + 60_000), 1, now))
        assertFalse("not started", Catchup.isAvailable(programme(now + 60_000, now + 120_000), 7, now))
        assertFalse("no replay", Catchup.isAvailable(programme(start, stop), 0, now))
        assertFalse("older than the window", Catchup.isAvailable(programme(now - 3 * day, now - 3 * day + 60_000), 2, now))
        assertFalse("capped to the guide's past days", Catchup.isAvailable(programme(now - 10 * day, now - 10 * day + 60_000), 30, now))
        assertFalse("broken times", Catchup.isAvailable(programme(start, start), 7, now))
    }
}
