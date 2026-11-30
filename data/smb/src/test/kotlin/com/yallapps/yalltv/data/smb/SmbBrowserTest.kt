package com.yallapps.yalltv.data.smb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmbBrowserTest {

    @Test
    fun `share addresses are normalized`() {
        assertEquals("smb://nas/videos/", SmbBrowser.normalizeShareUrl("""\\nas\videos"""))
        assertEquals("smb://192.168.1.5/media/films/", SmbBrowser.normalizeShareUrl("smb://192.168.1.5/media/films"))
        assertEquals("smb://nas/videos/", SmbBrowser.normalizeShareUrl("nas/videos/"))
        assertNull(SmbBrowser.normalizeShareUrl("nas"))
        assertNull(SmbBrowser.normalizeShareUrl(""))
    }

    @Test
    fun `file paths are encoded under the share`() {
        assertEquals("smb://nas/videos/Films/Le%20Film%20%232%20(2020).mkv", SmbBrowser.fileUrl("smb://nas/videos/", "Films/Le Film #2 (2020).mkv"))
        assertEquals(12L, smbSourceIdOf("src12"))
        assertNull(smbSourceIdOf("guest"))
    }
}
