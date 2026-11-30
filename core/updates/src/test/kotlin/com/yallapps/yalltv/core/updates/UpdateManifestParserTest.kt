package com.yallapps.yalltv.core.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestParserTest {

    private val sha = "04a9b24c931013d141ce8fa9c6e6bf003524fc94feba5c46b9f3b7b793b27a5a"

    private fun manifest(
        app: String = "yalltv",
        url: String = "https://github.com/yallapps/yalltv/releases/download/v0.7.0/yalltv-0.7.0.apk",
        hash: String = sha,
        code: Int = 70099,
        min: Int = 0,
    ) = """
        {
          "app": "$app", "name": "YallTV", "channel": "stable", "version": "0.7.0", "versionCode": $code,
          "minSupportedVersionCode": $min, "published": "2026-12-01T10:00:00Z",
          "assets": { "universal": { "name": "yalltv-0.7.0.apk", "url": "$url", "sha256": "$hash" } },
          "notes": "  - Faster guide\n"
        }
    """.trimIndent()

    @Test
    fun validManifestIsParsed() {
        val update = UpdateManifestParser.parse(manifest())!!
        assertEquals("0.7.0", update.versionName)
        assertEquals(70099, update.versionCode)
        assertEquals(sha, update.sha256)
        assertEquals("- Faster guide", update.notes)
    }

    @Test
    fun minimumSupportedVersionMakesTheUpdateRequiredForOlderBuilds() {
        val update = UpdateManifestParser.parse(manifest(min = 60099))!!
        assertEquals(60099, update.minSupportedVersionCode)
        assertFalse(update.required)
        assertTrue(UpdateManifestParser.forInstalled(update, installedVersionCode = 60004).required)
        assertFalse(UpdateManifestParser.forInstalled(update, installedVersionCode = 60099).required)
        assertFalse(UpdateManifestParser.forInstalled(update, installedVersionCode = 70000).required)
    }

    @Test
    fun missingOrNegativeMinimumMeansNoMinimum() {
        assertEquals(0, UpdateManifestParser.parse(manifest(min = -5))!!.minSupportedVersionCode)
        val withoutField = manifest().replace("\"minSupportedVersionCode\": 0,", "")
        val update = UpdateManifestParser.parse(withoutField)!!
        assertEquals(0, update.minSupportedVersionCode)
        assertFalse(UpdateManifestParser.forInstalled(update, installedVersionCode = 1).required)
    }

    @Test
    fun checksumIsNormalisedToLowerCase() {
        assertEquals(sha, UpdateManifestParser.parse(manifest(hash = sha.uppercase()))!!.sha256)
    }

    @Test
    fun otherAppsBadChecksumsAndForeignHostsAreRejected() {
        assertNull(UpdateManifestParser.parse(manifest(app = "nexnum")))
        assertNull(UpdateManifestParser.parse(manifest(hash = "abc")))
        assertNull(UpdateManifestParser.parse(manifest(url = "http://github.com/yallapps/yalltv/x.apk")))
        assertNull(UpdateManifestParser.parse(manifest(url = "https://evil.example/yallapps/x.apk")))
        assertNull(UpdateManifestParser.parse(manifest(url = "https://github.com/someone/else/x.apk")))
        assertNull(UpdateManifestParser.parse(manifest(code = 0)))
        assertNull(UpdateManifestParser.parse("<html>not json</html>"))
    }

    @Test
    fun trustedDownloadsAreHttpsGithubYallapps() {
        assertTrue(UpdateManifestParser.isTrustedDownload("https://github.com/yallapps/yalltv/releases/download/v1/a.apk"))
        assertFalse(UpdateManifestParser.isTrustedDownload("https://github.com.evil.example/yallapps/a.apk"))
        assertFalse(UpdateManifestParser.isTrustedDownload("not a url"))
    }
}
