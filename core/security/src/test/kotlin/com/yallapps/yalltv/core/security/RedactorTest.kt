package com.yallapps.yalltv.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RedactorTest {

    @Test
    fun `masks credential query parameters`() {
        val raw = "GET http://example.invalid:8080/player_api.php?username=demo&password=s3cr3t&action=get_live_streams"
        assertEquals(
            "GET http://example.invalid:8080/player_api.php?username=***&password=***&action=get_live_streams",
            Redactor.redact(raw),
        )
    }

    @Test
    fun `masks user info`() {
        assertEquals("https://***@example.invalid/list.m3u", Redactor.redact("https://demo:s3cr3t@example.invalid/list.m3u"))
    }

    @Test
    fun `masks xtream stream paths`() {
        assertEquals(
            "http://example.invalid/live/***/***/1234.ts",
            Redactor.redact("http://example.invalid/live/demo/s3cr3t/1234.ts"),
        )
        assertEquals(
            "http://example.invalid/movie/***/***/99.mkv",
            Redactor.redact("http://example.invalid/movie/demo/s3cr3t/99.mkv"),
        )
    }

    @Test
    fun `secret never survives in any form`() {
        val raw = "error loading https://demo:s3cr3t@example.invalid/series/demo/s3cr3t/1.mp4?token=s3cr3t"
        assertFalse(Redactor.redact(raw).contains("s3cr3t"))
    }

    @Test
    fun `plain text is untouched`() {
        val raw = "Playlist imported: 1200 channels, 3 invalid entries"
        assertEquals(raw, Redactor.redact(raw))
    }
}
