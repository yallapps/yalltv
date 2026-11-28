package com.yallapps.yalltv.data.epg

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.GZIPOutputStream

class XmltvParserTest {

    private val sample = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE tv SYSTEM "xmltv.dtd">
        <tv generator-info-name="synthetic">
          <channel id="news.synthetic">
            <display-name lang="en">Synthetic News</display-name>
            <display-name>SYN NEWS</display-name>
            <icon src="https://example.invalid/news.png"/>
          </channel>
          <channel><display-name>No id</display-name></channel>
          <programme start="20261126180000 +0100" stop="20261126190000 +0100" channel="news.synthetic">
            <title lang="fr">Journal</title>
            <title lang="en">News</title>
            <sub-title>Evening edition</sub-title>
            <desc>Daily synthetic news.</desc>
            <category>News</category>
            <unknown-element><nested>ignored</nested></unknown-element>
          </programme>
          <programme start="20261126190000" channel="news.synthetic"><title>No stop, UTC</title></programme>
          <programme start="garbage" stop="20261126200000 +0000" channel="news.synthetic"><title>Bad time</title></programme>
          <programme start="20261126200000 +0000" stop="20261126210000 +0000"><title>No channel</title></programme>
          <programme start="20261126200000 +0000" stop="20261126210000 +0000" channel="news.synthetic"></programme>
        </tv>
    """.trimIndent()

    private suspend fun parse(input: InputStream, parser: XmltvParser = XmltvParser()): Triple<List<XmltvChannel>, List<XmltvProgramme>, XmltvSummary> {
        val channels = mutableListOf<XmltvChannel>()
        val programmes = mutableListOf<XmltvProgramme>()
        val summary = parser.parse(KXmlParser(), input, { channels += it }, { programmes += it })
        return Triple(channels, programmes, summary)
    }

    @Test
    fun `parses channels and programmes, skipping invalid ones`() = runTest {
        val (channels, programmes, summary) = parse(sample.byteInputStream())

        assertEquals(listOf(XmltvChannel("news.synthetic", listOf("Synthetic News", "SYN NEWS"), "https://example.invalid/news.png")), channels)
        assertEquals(2, programmes.size)
        assertEquals(3, summary.skippedProgrammes)

        val first = programmes[0]
        assertEquals("Journal", first.title) // first title wins
        assertEquals("Evening edition", first.subtitle)
        assertEquals("Daily synthetic news.", first.description)
        assertEquals("News", first.category)
        assertEquals(XmltvParser.parseTime("20261126170000 +0000"), first.startMillis) // 18:00 +01:00 == 17:00 UTC
        assertEquals(60 * 60_000L, first.stopMillis - first.startMillis)

        val noStop = programmes[1]
        assertEquals(XmltvParser.DEFAULT_DURATION_MILLIS, noStop.stopMillis - noStop.startMillis)
    }

    @Test
    fun `time parsing handles offsets, missing seconds and garbage`() {
        val utc = XmltvParser.parseTime("20261126120000 +0000")!!
        assertEquals(1_795_694_400_000L, utc)
        assertEquals(utc, XmltvParser.parseTime("202611261200 +0000"))
        assertEquals(utc, XmltvParser.parseTime("20261126120000"))
        assertEquals(utc + 5 * 3_600_000L, XmltvParser.parseTime("20261126120000 -0500"))
        assertEquals(utc - 5_400_000L, XmltvParser.parseTime("20261126120000 +0130"))
        assertNull(XmltvParser.parseTime("2026-11-26"))
        assertNull(XmltvParser.parseTime("20261326120000 +0000"))
    }

    @Test
    fun `civil day computation matches the calendar`() {
        assertEquals(0L, XmltvParser.daysFromCivil(1970, 1, 1))
        assertEquals(11_016L, XmltvParser.daysFromCivil(2000, 2, 29))
        assertEquals(java.time.LocalDate.of(2026, 11, 26).toEpochDay(), XmltvParser.daysFromCivil(2026, 11, 26))
    }

    @Test
    fun `gzip compressed guides are detected by content`() = runTest {
        val gz = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(sample.toByteArray()) } }.toByteArray()
        val (channels, programmes, _) = parse(gz.inputStream())
        assertEquals(1, channels.size)
        assertEquals(2, programmes.size)
    }

    @Test
    fun `programmes outside the window are dropped`() = runTest {
        val start = XmltvParser.parseTime("20261126180000 +0000")!!
        val (_, programmes, summary) = parse(sample.byteInputStream(), XmltvParser(windowStart = start, windowEnd = Long.MAX_VALUE))
        assertEquals(listOf("No stop, UTC"), programmes.map { it.title })
        assertEquals(1, summary.outOfWindow)
    }

    @Test
    fun `truncated document keeps what was read`() = runTest {
        val truncated = sample.substringBefore("<programme start=\"garbage\"")
        val (_, programmes, _) = parse(truncated.byteInputStream())
        assertEquals(2, programmes.size)
    }

    @Test(expected = XmltvFormatException::class)
    fun `non xml content is rejected`() = runTest {
        parse("<html><body>Login</body".byteInputStream())
        // A page with no channel/programme and broken markup is not a guide.
    }

    @Test
    fun `large guide streams with constant memory`() = runTest {
        val count = 50_000
        val input = object : InputStream() {
            private var index = -1
            private var chunk = "<tv>".toByteArray()
            private var offset = 0
            override fun read(): Int {
                if (offset >= chunk.size) {
                    index++
                    chunk = when {
                        index < count -> "<programme start=\"20261126${"%02d".format(index % 24)}0000 +0000\" stop=\"20261126235900 +0000\" channel=\"c${index % 100}\"><title>P$index</title></programme>".toByteArray()
                        index == count -> "</tv>".toByteArray()
                        else -> return -1
                    }
                    offset = 0
                }
                return chunk[offset++].toInt() and 0xFF
            }
        }
        var seen = 0
        val summary = XmltvParser().parse(KXmlParser(), input, {}, { seen++ })
        assertEquals(count, seen)
        assertTrue(summary.programmes == count)
    }
}
