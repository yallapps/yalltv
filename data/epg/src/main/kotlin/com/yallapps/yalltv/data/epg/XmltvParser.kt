package com.yallapps.yalltv.data.epg

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

data class XmltvChannel(val id: String, val displayNames: List<String>, val iconUrl: String?)

data class XmltvProgramme(
    val channelId: String,
    val startMillis: Long,
    /** Missing `stop` attributes are replaced by start + [XmltvParser.DEFAULT_DURATION_MILLIS]. */
    val stopMillis: Long,
    val title: String,
    val subtitle: String?,
    val description: String?,
    val category: String?,
)

data class XmltvSummary(val channels: Int, val programmes: Int, val skippedProgrammes: Int, val outOfWindow: Int)

/**
 * Streaming XMLTV parser. Constant memory regardless of file size, tolerant of malformed
 * programmes (skipped and counted), honours per-programme timezone offsets.
 *
 * [windowStart]/[windowEnd] bound what is delivered (e.g. now-12h .. now+7d) so a 300 MB guide
 * does not fill the database with past or far-future data.
 */
class XmltvParser(
    private val windowStart: Long = Long.MIN_VALUE,
    private val windowEnd: Long = Long.MAX_VALUE,
) {

    suspend fun parse(
        parser: XmlPullParser,
        input: InputStream,
        onChannel: suspend (XmltvChannel) -> Unit,
        onProgramme: suspend (XmltvProgramme) -> Unit,
    ): XmltvSummary {
        parser.setInput(decompressIfNeeded(input), null)
        var channels = 0
        var programmes = 0
        var skipped = 0
        var outOfWindow = 0
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "channel" -> readChannel(parser)?.let {
                            channels++
                            onChannel(it)
                        }
                        "programme" -> when (val programme = readProgramme(parser)) {
                            null -> skipped++
                            else -> if (programme.stopMillis <= windowStart || programme.startMillis >= windowEnd) {
                                outOfWindow++
                            } else {
                                programmes++
                                onProgramme(programme)
                            }
                        }
                    }
                }
                event = parser.next()
            }
        } catch (e: XmlPullParserException) {
            // Truncated or broken document: keep what was read, report the rest as invalid.
            if (channels == 0 && programmes == 0) throw XmltvFormatException(e)
        }
        return XmltvSummary(channels, programmes, skipped, outOfWindow)
    }

    private fun readChannel(parser: XmlPullParser): XmltvChannel? {
        val id = parser.getAttributeValue(null, "id")?.trim()
        val names = mutableListOf<String>()
        var icon: String? = null
        forEachChild(parser, "channel") { tag ->
            when (tag) {
                "display-name" -> parser.nextText().trim().takeIf { it.isNotEmpty() }?.let(names::add)
                "icon" -> icon = parser.getAttributeValue(null, "src")?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                else -> skip(parser)
            }
        }
        return if (id.isNullOrEmpty()) null else XmltvChannel(id, names, icon)
    }

    private fun readProgramme(parser: XmlPullParser): XmltvProgramme? {
        val channel = parser.getAttributeValue(null, "channel")?.trim()
        val start = parser.getAttributeValue(null, "start")?.let(::parseTime)
        val stop = parser.getAttributeValue(null, "stop")?.let(::parseTime)
        var title: String? = null
        var subtitle: String? = null
        var description: String? = null
        var category: String? = null
        forEachChild(parser, "programme") { tag ->
            when (tag) {
                // The first occurrence wins (feeds often repeat elements per language).
                "title" -> parser.nextText().trim().let { if (title == null && it.isNotEmpty()) title = it }
                "sub-title" -> parser.nextText().trim().let { if (subtitle == null && it.isNotEmpty()) subtitle = it }
                "desc" -> parser.nextText().trim().let { if (description == null && it.isNotEmpty()) description = it.take(MAX_DESCRIPTION) }
                "category" -> parser.nextText().trim().let { if (category == null && it.isNotEmpty()) category = it }
                else -> skip(parser)
            }
        }
        if (channel.isNullOrEmpty() || start == null || title == null) return null
        val end = stop?.takeIf { it > start } ?: (start + DEFAULT_DURATION_MILLIS)
        return XmltvProgramme(channel, start, end, title!!, subtitle, description, category)
    }

    /** Iterates direct children of the current element; [block] must consume each child it receives. */
    private inline fun forEachChild(parser: XmlPullParser, element: String, block: (String) -> Unit) {
        val depth = parser.depth
        while (true) {
            val event = parser.next()
            if (event == XmlPullParser.END_DOCUMENT) return
            if (event == XmlPullParser.END_TAG && parser.depth == depth && parser.name == element) return
            if (event == XmlPullParser.START_TAG && parser.depth == depth + 1) block(parser.name)
        }
    }

    private fun skip(parser: XmlPullParser) {
        var depth = 1
        while (depth != 0) {
            when (parser.next()) {
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }

    companion object {
        const val DEFAULT_DURATION_MILLIS = 60 * 60_000L
        private const val MAX_DESCRIPTION = 2_000
        private val TIME = Regex("""^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})?\s*([+-]\d{4})?""")

        /**
         * XMLTV time: `YYYYMMDDhhmm[ss] [+-hhmm]`. Without an offset the time is taken as UTC
         * (the XMLTV default). Returns null when unparseable.
         */
        fun parseTime(value: String): Long? {
            val match = TIME.find(value.trim()) ?: return null
            val (y, mo, d, h, mi, s, offset) = match.destructured
            return runCatching {
                val month = mo.toInt()
                val day = d.toInt()
                require(month in 1..12 && day in 1..31)
                val epochDay = daysFromCivil(y.toInt(), month, day)
                val seconds = epochDay * 86_400 + h.toInt() * 3_600 + mi.toInt() * 60 + (s.ifEmpty { "0" }).toInt()
                val offsetSeconds = if (offset.isEmpty()) {
                    0
                } else {
                    val sign = if (offset[0] == '-') -1 else 1
                    sign * (offset.substring(1, 3).toInt() * 3_600 + offset.substring(3, 5).toInt() * 60)
                }
                (seconds - offsetSeconds) * 1000
            }.getOrNull()
        }

        /** Days since 1970-01-01 for a proleptic Gregorian date (java.time needs API 26; minSdk is 24). */
        internal fun daysFromCivil(year: Int, month: Int, day: Int): Long {
            val y = if (month <= 2) year - 1 else year
            val era = (if (y >= 0) y else y - 399) / 400
            val yoe = y - era * 400
            val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146_097L + doe - 719_468L
        }

        /** Accepts plain or gzip-compressed XMLTV (detected by magic bytes, not by file name). */
        fun decompressIfNeeded(input: InputStream): InputStream {
            val buffered = BufferedInputStream(input)
            buffered.mark(2)
            val b1 = buffered.read()
            val b2 = buffered.read()
            buffered.reset()
            return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(buffered) else buffered
        }
    }
}

class XmltvFormatException(cause: Throwable) : IOException("Not a readable XMLTV document", cause)
