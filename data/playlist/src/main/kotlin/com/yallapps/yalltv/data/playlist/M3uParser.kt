package com.yallapps.yalltv.data.playlist

import java.io.Reader

/**
 * Streaming M3U / M3U8 (extended) playlist parser.
 *
 * - Reads line by line through a bounded line reader: memory stays flat for 100k+ entries and a
 *   hostile file with a gigantic line cannot exhaust memory.
 * - Never throws on malformed content: problems are reported through [onIssue] and counted.
 * - Supports `#EXTINF` attributes (`tvg-id`, `tvg-name`, `tvg-logo`, `group-title`, any quoting),
 *   `#EXTGRP`, `#EXTVLCOPT:http-user-agent/http-referrer`, Kodi-style `url|User-Agent=..&Referer=..`
 *   and header EPG URLs (`url-tvg`, `x-tvg-url`).
 *
 * The parser is `suspend` only so callers can persist entries (and honour cancellation) as they come.
 */
class M3uParser(private val maxLineLength: Int = DEFAULT_MAX_LINE_LENGTH) {

    suspend fun parse(
        reader: Reader,
        onIssue: (M3uIssue) -> Unit = {},
        onEntry: suspend (M3uEntry) -> Unit,
    ): M3uParseSummary {
        val lines = BoundedLineReader(reader, maxLineLength)
        val issues = mutableMapOf<M3uIssueType, Int>()
        fun report(type: M3uIssueType, line: Int) {
            issues[type] = (issues[type] ?: 0) + 1
            onIssue(M3uIssue(type, line))
        }

        var header: M3uHeader? = null
        var entries = 0
        var pending: PendingEntry? = null
        var lineNumber = 0
        var sawContent = false

        while (true) {
            val raw = lines.next() ?: break
            lineNumber++
            if (raw === BoundedLineReader.TOO_LONG) {
                report(M3uIssueType.LINE_TOO_LONG, lineNumber)
                continue
            }
            val line = (if (lineNumber == 1) raw.removePrefix("﻿") else raw).trim()
            if (line.isEmpty()) continue

            if (!sawContent) {
                sawContent = true
                if (line.startsWith("#EXTM3U", ignoreCase = true)) {
                    val attributes = parseAttributes(line.drop("#EXTM3U".length))
                    header = M3uHeader(headerEpgUrls(attributes), catchupOf(attributes, defaults = null))
                    continue
                }
                report(M3uIssueType.MISSING_HEADER, lineNumber)
            }

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    if (pending != null) report(M3uIssueType.ENTRY_WITHOUT_URL, pending.lineNumber)
                    pending = parseExtInf(line, lineNumber)
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) ->
                    pending?.let { it.extGroup = line.substringAfter(':').trim().ifEmpty { null } }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> pending?.applyVlcOption(line.substringAfter(':'))
                line.startsWith("#") -> Unit // #EXTM3U repeats, #KODIPROP, comments: ignored
                else -> {
                    val entry = buildEntry(line, pending, lineNumber, header?.catchup, ::report)
                    pending = null
                    if (entry != null) {
                        entries++
                        onEntry(entry)
                    }
                }
            }
        }
        if (pending != null) report(M3uIssueType.ENTRY_WITHOUT_URL, pending.lineNumber)
        return M3uParseSummary(header, entries, issues.toMap())
    }

    private class PendingEntry(
        val lineNumber: Int,
        val title: String?,
        val attributes: Map<String, String>,
    ) {
        var extGroup: String? = null
        var userAgent: String? = null
        var referrer: String? = null

        fun applyVlcOption(option: String) {
            val key = option.substringBefore('=').trim().lowercase()
            val value = option.substringAfter('=', "").trim().ifEmpty { return }
            when (key) {
                "http-user-agent" -> userAgent = value
                "http-referrer", "http-referer" -> referrer = value
            }
        }
    }

    private fun buildEntry(
        urlLine: String,
        pending: PendingEntry?,
        lineNumber: Int,
        catchupDefaults: M3uCatchup?,
        report: (M3uIssueType, Int) -> Unit,
    ): M3uEntry? {
        // Kodi syntax: "http://host/stream|User-Agent=Foo&Referer=http://bar"
        val url = urlLine.substringBefore('|').trim()
        val pipeHeaders = urlLine.substringAfter('|', "").split('&').associate {
            it.substringBefore('=').trim().lowercase() to it.substringAfter('=', "").trim()
        }
        val entryLine = pending?.lineNumber ?: lineNumber
        if (!isPlayableUrl(url)) {
            report(M3uIssueType.UNSUPPORTED_URL, entryLine)
            return null
        }
        if (pending == null) report(M3uIssueType.URL_WITHOUT_METADATA, lineNumber)

        val attributes = pending?.attributes.orEmpty()
        val tvgName = attributes["tvg-name"]?.ifBlank { null }
        val name = pending?.title?.ifBlank { null }
            ?: tvgName
            ?: url.substringAfterLast('/').substringBefore('?').ifBlank { null }?.also {
                if (pending != null) report(M3uIssueType.MISSING_NAME, entryLine)
            }
            ?: FALLBACK_NAME.also { report(M3uIssueType.MISSING_NAME, entryLine) }

        return M3uEntry(
            name = name,
            url = url,
            groupTitle = attributes["group-title"]?.ifBlank { null } ?: pending?.extGroup,
            tvgId = attributes["tvg-id"]?.ifBlank { null },
            tvgName = tvgName,
            tvgLogo = attributes["tvg-logo"]?.ifBlank { null }?.takeIf { isPlayableUrl(it) },
            userAgent = pending?.userAgent ?: pipeHeaders["user-agent"]?.ifBlank { null },
            referrer = pending?.referrer ?: (pipeHeaders["referer"] ?: pipeHeaders["referrer"])?.ifBlank { null },
            kind = kindOf(url, name),
            lineNumber = entryLine,
            catchup = catchupOf(attributes, catchupDefaults),
        )
    }

    private fun parseExtInf(line: String, lineNumber: Int): PendingEntry {
        val body = line.substringAfter(':', "")
        val separator = firstUnquotedComma(body)
        val attributesPart = if (separator >= 0) body.substring(0, separator) else body
        val title = if (separator >= 0) body.substring(separator + 1).trim() else null
        return PendingEntry(lineNumber, title, parseAttributes(attributesPart))
    }

    private fun headerEpgUrls(attributes: Map<String, String>): List<String> {
        return listOfNotNull(attributes["url-tvg"], attributes["x-tvg-url"])
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { isPlayableUrl(it) }
            .distinct()
    }

    internal companion object {
        const val DEFAULT_MAX_LINE_LENGTH = 32 * 1024
        const val FALLBACK_NAME = "Unnamed"

        /** Longest replay window read from a playlist. */
        const val MAX_CATCHUP_DAYS = 30

        /**
         * Catch-up attributes of an entry, entry values winning over the header [defaults]. A replay
         * is only announced when some type or source is given and the window is at least one day
         * (`catchup-days` absent = one day, as Kodi does).
         */
        fun catchupOf(attributes: Map<String, String>, defaults: M3uCatchup?): M3uCatchup? {
            val type = (attributes["catchup"] ?: attributes["catchup-type"])?.trim()?.ifEmpty { null } ?: defaults?.type
            val source = attributes["catchup-source"]?.trim()?.ifEmpty { null } ?: defaults?.source
            val days = (attributes["catchup-days"] ?: attributes["tvg-rec"] ?: attributes["timeshift"])
                ?.trim()?.toIntOrNull() ?: defaults?.days
            // tvg-rec / timeshift alone mean "shift" replay on the live URL.
            val effectiveType = type ?: if (source == null && attributes.keys.any { it == "tvg-rec" || it == "timeshift" }) "shift" else null
            if (effectiveType == null && source == null) return null
            val window = (days ?: 1).coerceIn(0, MAX_CATCHUP_DAYS)
            return if (window == 0) null else M3uCatchup(effectiveType, window, source)
        }

        private val attributeRegex =Regex("""([A-Za-z0-9_\-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"',]+))""")

        fun parseAttributes(text: String): Map<String, String> =
            attributeRegex.findAll(text).associate { match ->
                val (key, doubleQuoted, singleQuoted, bare) = match.destructured
                key.lowercase() to (doubleQuoted.ifEmpty { singleQuoted.ifEmpty { bare } }).trim()
            }

        fun firstUnquotedComma(text: String): Int {
            var quote: Char? = null
            text.forEachIndexed { index, c ->
                when {
                    quote != null -> if (c == quote) quote = null
                    c == '"' || c == '\'' -> quote = c
                    c == ',' -> return index
                }
            }
            return -1
        }

        fun isPlayableUrl(url: String): Boolean {
            val lower = url.lowercase()
            val rest = when {
                lower.startsWith("http://") -> url.substring(7)
                lower.startsWith("https://") -> url.substring(8)
                else -> return false
            }
            return rest.isNotEmpty() && !rest.startsWith("/") && rest.none { it.isWhitespace() }
        }

        private val vodExtensions = setOf("mp4", "mkv", "avi", "mov", "m4v", "wmv", "webm", "flv")

        /**
         * Xtream-style paths decide first; otherwise a video-file extension means on-demand content
         * (an episode when the name follows an episode convention, else a movie); anything else is live.
         */
        fun kindOf(url: String, name: String = ""): M3uContentKind {
            val path = url.substringAfter("://").substringAfter('/', "").substringBefore('?').lowercase()
            val extension = path.substringAfterLast('/').substringAfterLast('.', "")
            return when {
                path.startsWith("movie/") || path.contains("/movie/") -> M3uContentKind.MOVIE
                path.startsWith("series/") || path.contains("/series/") -> M3uContentKind.SERIES
                extension in vodExtensions -> if (EpisodeNames.parse(name) != null) M3uContentKind.SERIES else M3uContentKind.MOVIE
                else -> M3uContentKind.LIVE
            }
        }
    }
}

/** Reads lines without ever buffering more than [maxLength] characters of a single line. */
internal class BoundedLineReader(private val reader: Reader, private val maxLength: Int) {
    private val buffer = CharArray(8192)
    private var position = 0
    private var limit = 0
    private var eof = false

    /** Next line, [TOO_LONG] for an over-long line, or null at end of input. */
    fun next(): String? {
        if (eof && position >= limit) return null
        val line = StringBuilder()
        var tooLong = false
        var readAnything = false
        while (true) {
            if (position >= limit) {
                limit = reader.read(buffer)
                position = 0
                if (limit <= 0) {
                    eof = true
                    limit = 0
                    return if (readAnything) finish(line, tooLong) else null
                }
            }
            readAnything = true
            val c = buffer[position++]
            if (c == '\n') return finish(line, tooLong)
            if (c == '\r') continue
            if (!tooLong) {
                if (line.length >= maxLength) {
                    tooLong = true
                    line.setLength(0)
                } else {
                    line.append(c)
                }
            }
        }
    }

    private fun finish(line: StringBuilder, tooLong: Boolean): String = if (tooLong) TOO_LONG else line.toString()

    companion object {
        /** Identity sentinel (compare with ===). */
        @Suppress("StringShouldBeRawString")
        val TOO_LONG: String = String(charArrayOf('\u0000'))
    }
}
