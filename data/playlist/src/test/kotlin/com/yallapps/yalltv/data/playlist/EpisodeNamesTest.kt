package com.yallapps.yalltv.data.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeNamesTest {

    @Test
    fun `recognises common episode conventions`() {
        assertEquals(EpisodeName("Synthetic Show", 1, 2, "Pilot part 2"), EpisodeNames.parse("Synthetic Show S01E02 - Pilot part 2"))
        assertEquals(EpisodeName("Synthetic Show", 10, 125, null), EpisodeNames.parse("Synthetic Show s10 e125"))
        assertEquals(EpisodeName("Synthetic.Show", 2, 3, null), EpisodeNames.parse("Synthetic.Show.S02E03"))
        assertEquals(EpisodeName("Other Show", 3, 7, "Title"), EpisodeNames.parse("Other Show 3x07 Title"))
        assertEquals(EpisodeName("Série Test", 1, 4, null), EpisodeNames.parse("Série Test Saison 1 Épisode 4"))
        assertEquals(EpisodeName("Show", 2, 1, null), EpisodeNames.parse("Show - Season 2 Episode 1"))
    }

    @Test
    fun `does not guess on ordinary titles`() {
        assertNull(EpisodeNames.parse("Synthetic Movie (2021)"))
        assertNull(EpisodeNames.parse("1080p News"))
        assertNull(EpisodeNames.parse("S01E02")) // no series name
    }

    @Test
    fun `classifies generic vod by extension and name`() {
        assertEquals(M3uContentKind.MOVIE, M3uParser.kindOf("https://example.invalid/vod/film.mkv", "Synthetic Movie"))
        assertEquals(M3uContentKind.SERIES, M3uParser.kindOf("https://example.invalid/vod/ep.mp4?token=x", "Show S01E01"))
        assertEquals(M3uContentKind.LIVE, M3uParser.kindOf("https://example.invalid/live/news.m3u8", "News S01E01"))
        assertEquals(M3uContentKind.LIVE, M3uParser.kindOf("http://example.invalid:8080/u/p/1234.ts", "Channel"))
    }
}
