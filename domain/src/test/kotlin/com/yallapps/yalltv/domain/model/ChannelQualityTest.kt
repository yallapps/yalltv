package com.yallapps.yalltv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelQualityTest {

    @Test
    fun resolutionAndCodecAreReadFromTheName() {
        assertEquals(listOf("FHD"), ChannelQuality.badges("Arena Sport FHD"))
        assertEquals(listOf("4K", "HEVC"), ChannelQuality.badges("Cinema 4K HEVC"))
        assertEquals(listOf("4K"), ChannelQuality.badges("FR | Nature UHD"))
        assertEquals(listOf("HD"), ChannelQuality.badges("News|HD"))
        assertEquals(listOf("FHD", "HEVC"), ChannelQuality.badges("Movies 1080p H265"))
        assertEquals(listOf("SD"), ChannelQuality.badges("Kids (SD)"))
    }

    @Test
    fun wordsThatMerelyContainTheLettersAreIgnored() {
        assertEquals(emptyList<String>(), ChannelQuality.badges("Shadow TV"))
        assertEquals(emptyList<String>(), ChannelQuality.badges("Hudson News"))
        assertEquals(emptyList<String>(), ChannelQuality.badges("Horizon"))
    }

    @Test
    fun theHighestResolutionWins() {
        assertEquals(listOf("4K"), ChannelQuality.badges("Sport HD / 4K"))
    }
}
