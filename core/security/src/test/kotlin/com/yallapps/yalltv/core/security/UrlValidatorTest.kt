package com.yallapps.yalltv.core.security

import com.yallapps.yalltv.core.security.UrlValidation.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    private fun reasonOf(raw: String) = (UrlValidator.validate(raw) as UrlValidation.Invalid).reason
    private fun valid(raw: String) = UrlValidator.validate(raw) as UrlValidation.Valid

    @Test
    fun `https playlist url is valid and secure`() {
        val result = valid("  https://example.invalid/list.m3u8  ")
        assertEquals("https://example.invalid/list.m3u8", result.url)
        assertTrue(result.isSecure)
        assertFalse(result.hasEmbeddedCredentials)
    }

    @Test
    fun `http url with port is valid but not secure`() {
        val result = valid("http://example.invalid:8080/playlist.m3u")
        assertFalse(result.isSecure)
    }

    @Test
    fun `xtream style query credentials are flagged`() {
        val result = valid("http://example.invalid:8080/get.php?username=demo&password=secret&type=m3u_plus")
        assertTrue(result.hasEmbeddedCredentials)
    }

    @Test
    fun `user info credentials are flagged`() {
        assertTrue(valid("https://demo:secret@example.invalid/list.m3u").hasEmbeddedCredentials)
    }

    @Test
    fun `rejects empty, too long and whitespace urls`() {
        assertEquals(Reason.EMPTY, reasonOf("   "))
        assertEquals(Reason.TOO_LONG, reasonOf("https://example.invalid/" + "a".repeat(UrlValidator.MAX_LENGTH)))
        assertEquals(Reason.MALFORMED, reasonOf("https://example.invalid/my list.m3u"))
    }

    @Test
    fun `rejects dangerous or unsupported schemes`() {
        assertEquals(Reason.UNSUPPORTED_SCHEME, reasonOf("file:///sdcard/list.m3u"))
        assertEquals(Reason.UNSUPPORTED_SCHEME, reasonOf("javascript:alert(1)"))
        assertEquals(Reason.UNSUPPORTED_SCHEME, reasonOf("ftp://example.invalid/list.m3u"))
        assertEquals(Reason.UNSUPPORTED_SCHEME, reasonOf("content://provider/list.m3u"))
    }

    @Test
    fun `missing scheme or host is reported`() {
        assertEquals(Reason.MISSING_SCHEME, reasonOf("example.invalid/list.m3u"))
        assertEquals(Reason.MISSING_HOST, reasonOf("http:///list.m3u"))
    }

    @Test
    fun `malformed syntax and bad port are rejected`() {
        assertEquals(Reason.MALFORMED, reasonOf("http://exa^mple.invalid/"))
        assertEquals(Reason.INVALID_PORT, reasonOf("http://example.invalid:70000/"))
    }
}
