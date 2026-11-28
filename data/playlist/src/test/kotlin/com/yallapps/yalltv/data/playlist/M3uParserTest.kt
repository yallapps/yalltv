package com.yallapps.yalltv.data.playlist

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Reader
import java.io.StringReader

class M3uParserTest {

    private suspend fun parse(text: String, parser: M3uParser = M3uParser()): Pair<List<M3uEntry>, M3uParseSummary> {
        val entries = mutableListOf<M3uEntry>()
        val summary = parser.parse(StringReader(text)) { entries += it }
        return entries to summary
    }

    @Test
    fun `parses standard extended playlist with attributes`() = runTest {
        val (entries, summary) = parse(
            """
            #EXTM3U url-tvg="https://example.invalid/epg.xml.gz"
            #EXTINF:-1 tvg-id="news.example" tvg-name="News HD" tvg-logo="https://example.invalid/news.png" group-title="News",News HD
            https://example.invalid/live/news.m3u8
            #EXTINF:0 tvg-id='sport.example' group-title=Sports,Sport 1, Live
            http://example.invalid:8080/sport.ts
            """.trimIndent(),
        )

        assertEquals(2, summary.entries)
        assertEquals(listOf("https://example.invalid/epg.xml.gz"), summary.header?.epgUrls)
        assertTrue(summary.issues.isEmpty())

        val news = entries[0]
        assertEquals("News HD", news.name)
        assertEquals("news.example", news.tvgId)
        assertEquals("News HD", news.tvgName)
        assertEquals("https://example.invalid/news.png", news.tvgLogo)
        assertEquals("News", news.groupTitle)
        assertEquals(M3uContentKind.LIVE, news.kind)
        assertEquals(2, news.lineNumber)

        val sport = entries[1]
        assertEquals("Sport 1, Live", sport.name) // commas in titles are preserved
        assertEquals("sport.example", sport.tvgId)
        assertEquals("Sports", sport.groupTitle)
    }

    @Test
    fun `commas inside quoted attributes do not split the title`() = runTest {
        val (entries, _) = parse(
            "#EXTM3U\n#EXTINF:-1 group-title=\"Movies, Kids\" tvg-name=\"A, B\",Real Title\nhttps://example.invalid/a.ts",
        )
        assertEquals("Real Title", entries.single().name)
        assertEquals("Movies, Kids", entries.single().groupTitle)
    }

    @Test
    fun `supports EXTGRP, VLC options and Kodi pipe headers`() = runTest {
        val (entries, _) = parse(
            """
            #EXTM3U
            #EXTINF:-1,Channel A
            #EXTGRP:Documentaries
            #EXTVLCOPT:http-user-agent=SyntheticAgent/1.0
            #EXTVLCOPT:http-referrer=https://example.invalid/
            https://example.invalid/a.m3u8
            #EXTINF:-1,Channel B
            https://example.invalid/b.m3u8|User-Agent=PipeAgent&Referer=https://ref.invalid/
            """.trimIndent(),
        )
        assertEquals("Documentaries", entries[0].groupTitle)
        assertEquals("SyntheticAgent/1.0", entries[0].userAgent)
        assertEquals("https://example.invalid/", entries[0].referrer)
        assertEquals("https://example.invalid/b.m3u8", entries[1].url)
        assertEquals("PipeAgent", entries[1].userAgent)
        assertEquals("https://ref.invalid/", entries[1].referrer)
    }

    @Test
    fun `detects movies and series from xtream style paths`() = runTest {
        val (entries, _) = parse(
            """
            #EXTM3U
            #EXTINF:-1,Live
            http://example.invalid:8080/live/u/p/1.ts
            #EXTINF:-1,Film
            http://example.invalid:8080/movie/u/p/2.mkv
            #EXTINF:-1,Episode
            http://example.invalid:8080/series/u/p/3.mp4
            """.trimIndent(),
        )
        assertEquals(listOf(M3uContentKind.LIVE, M3uContentKind.MOVIE, M3uContentKind.SERIES), entries.map { it.kind })
    }

    @Test
    fun `malformed playlist is parsed as far as possible and issues are reported`() = runTest {
        val issues = mutableListOf<M3uIssue>()
        val entries = mutableListOf<M3uEntry>()
        val summary = M3uParser().parse(
            StringReader(
                """
                #EXTINF:-1,No header but valid
                https://example.invalid/1.ts
                #EXTINF:-1,Orphan metadata
                #EXTINF:-1,Unsupported protocol
                rtmp://example.invalid/live
                #EXTINF:-1,
                https://example.invalid/stream-name.ts
                https://example.invalid/bare-url.ts
                not a url at all
                #EXTINF:-1,Trailing without url
                """.trimIndent(),
            ),
            onIssue = { issues += it },
        ) { entries += it }

        assertEquals(listOf("No header but valid", "stream-name.ts", "bare-url.ts"), entries.map { it.name })
        assertEquals(1, summary.issues[M3uIssueType.MISSING_HEADER])
        assertEquals(2, summary.issues[M3uIssueType.ENTRY_WITHOUT_URL])
        assertEquals(2, summary.issues[M3uIssueType.UNSUPPORTED_URL])
        assertEquals(1, summary.issues[M3uIssueType.URL_WITHOUT_METADATA])
        assertEquals(1, summary.issues[M3uIssueType.MISSING_NAME])
        assertEquals(4, summary.invalidEntries)
        assertEquals(summary.issues.values.sum(), issues.size)
    }

    @Test
    fun `handles BOM, CRLF line endings and blank lines`() = runTest {
        val (entries, summary) = parse("﻿#EXTM3U\r\n\r\n#EXTINF:-1,Windows\r\nhttps://example.invalid/w.ts\r\n")
        assertEquals("Windows", entries.single().name)
        assertEquals("https://example.invalid/w.ts", entries.single().url)
        assertTrue(summary.issues.isEmpty())
    }

    @Test
    fun `over long lines are skipped without exhausting memory`() = runTest {
        val parser = M3uParser(maxLineLength = 100)
        val (entries, summary) = parse(
            "#EXTM3U\n#EXTINF:-1,Huge\nhttps://example.invalid/" + "a".repeat(10_000) + "\n#EXTINF:-1,Ok\nhttps://example.invalid/ok.ts",
            parser,
        )
        assertEquals(listOf("Ok"), entries.map { it.name })
        assertEquals(1, summary.issues[M3uIssueType.LINE_TOO_LONG])
    }

    @Test
    fun `logo with unsupported scheme is dropped, not the entry`() = runTest {
        val (entries, _) = parse("#EXTM3U\n#EXTINF:-1 tvg-logo=\"javascript:alert(1)\",X\nhttps://example.invalid/x.ts")
        assertNull(entries.single().tvgLogo)
    }

    @Test
    fun `reads replay attributes of entries`() = runTest {
        val (entries, _) = parse(
            """
            #EXTM3U
            #EXTINF:-1 catchup="append" catchup-days="5" catchup-source="?utc={utc}&lutc={lutc}",A
            https://example.invalid/a.m3u8
            #EXTINF:-1 catchup-type="flussonic" catchup-days=3,B
            https://example.invalid/b/index.m3u8
            #EXTINF:-1 tvg-rec="2",C
            https://example.invalid/c.ts
            #EXTINF:-1 catchup-days="4",D
            https://example.invalid/d.ts
            #EXTINF:-1 catchup="shift" catchup-days="0",E
            https://example.invalid/e.ts
            """.trimIndent(),
        )
        assertEquals(M3uCatchup("append", 5, "?utc={utc}&lutc={lutc}"), entries[0].catchup)
        assertEquals(M3uCatchup("flussonic", 3, null), entries[1].catchup)
        assertEquals(M3uCatchup("shift", 2, null), entries[2].catchup)
        assertNull("days without any scheme announce nothing", entries[3].catchup)
        assertNull("a zero-day window is no replay", entries[4].catchup)
    }

    @Test
    fun `header replay settings apply to every entry unless overridden`() = runTest {
        val (entries, summary) = parse(
            """
            #EXTM3U catchup="default" catchup-days="7" catchup-source="https://example.invalid/arch/{utc}-{duration}.ts"
            #EXTINF:-1,A
            https://example.invalid/a.ts
            #EXTINF:-1 catchup-days="2",B
            https://example.invalid/b.ts
            """.trimIndent(),
        )
        val defaults = M3uCatchup("default", 7, "https://example.invalid/arch/{utc}-{duration}.ts")
        assertEquals(defaults, summary.header?.catchup)
        assertEquals(defaults, entries[0].catchup)
        assertEquals(defaults.copy(days = 2), entries[1].catchup)
    }

    @Test
    fun `entries without replay attributes have no replay`() = runTest {
        val (entries, _) = parse("#EXTM3U\n#EXTINF:-1 tvg-id=\"x\",X\nhttps://example.invalid/x.ts")
        assertNull(entries.single().catchup)
    }

    @Test
    fun `empty input yields no entries`() = runTest {
        val (entries, summary) = parse("")
        assertTrue(entries.isEmpty())
        assertNull(summary.header)
    }

    @Test
    fun `streams a large playlist with flat memory`() = runTest {
        val count = 100_000
        val reader = SyntheticPlaylistReader(count)
        var parsed = 0
        val start = System.nanoTime()
        val summary = M3uParser().parse(reader) { parsed++ }
        val millis = (System.nanoTime() - start) / 1_000_000
        assertEquals(count, parsed)
        assertEquals(count, summary.entries)
        assertTrue("Parsing $count entries took ${millis}ms", millis < 10_000)
    }

    /** Generates a playlist lazily so the test itself never holds it in memory. */
    private class SyntheticPlaylistReader(private val count: Int) : Reader() {
        private var index = -1
        private var current = "#EXTM3U\n"
        private var offset = 0
        override fun read(cbuf: CharArray, off: Int, len: Int): Int {
            if (offset >= current.length) {
                index++
                if (index >= count) return -1
                current = "#EXTINF:-1 tvg-id=\"ch$index\" group-title=\"Group ${index % 50}\",Channel $index\n" +
                    "https://example.invalid/live/$index.m3u8\n"
                offset = 0
            }
            val n = minOf(len, current.length - offset)
            current.toCharArray(offset, offset + n).copyInto(cbuf, off)
            offset += n
            return n
        }
        override fun close() = Unit
    }
}
