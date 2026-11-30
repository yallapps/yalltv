package com.yallapps.yalltv.core.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SmbSupportTest {

    @Test
    fun `titles and years are read from file names`() {
        assertEquals("Film Name" to 2020, titleAndYear("Film Name (2020).mkv"))
        assertEquals("Film Name" to 2019, titleAndYear("Film.Name.2019.1080p.WEB.mp4"))
        assertEquals("Home video" to null, titleAndYear("Home video.mp4"))
        assertEquals("smb://src7@nas/videos/A%20B.mkv", smbPlaybackUrl(7, "smb://nas/videos/", "A B.mkv"))
    }
}
