package com.yallapps.yalltv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelMatchKeyTest {

    @Test
    fun `country prefixes, quality tags and punctuation are ignored`() {
        val expected = "synthetic1"
        listOf("Synthetic 1", "FR | Synthetic 1 HD", "fr: SYNTHETIC-1 FHD", "[FR] Synthetic 1 (Backup)", "Synthetic 1 4K HEVC")
            .forEach { assertEquals(it, expected, ChannelMatchKey.of(it)) }
    }

    @Test
    fun `time shifted channels stay distinct`() {
        assertEquals("syntheticplus1", ChannelMatchKey.of("Synthetic +1 HD"))
        assertFalse(ChannelMatchKey.of("Synthetic +1") == ChannelMatchKey.of("Synthetic 1"))
    }

    @Test
    fun `names made only of tags have no key`() {
        assertNull(ChannelMatchKey.of("HD"))
        assertNull(ChannelMatchKey.of(" | "))
        assertTrue(AdultContent.looksAdult("XXX Adults") && !AdultContent.looksAdult("Sussex News"))
    }
}
