package com.yallapps.yalltv.data.playlist

/** What an entry points to, inferred from Xtream-style paths (`/movie/`, `/series/`); everything else is live. */
enum class M3uContentKind { LIVE, MOVIE, SERIES }

data class M3uEntry(
    val name: String,
    val url: String,
    val groupTitle: String?,
    val tvgId: String?,
    val tvgName: String?,
    val tvgLogo: String?,
    val userAgent: String?,
    val referrer: String?,
    val kind: M3uContentKind,
    val lineNumber: Int,
    /** Replay (catch-up) settings, from the entry or the header defaults; null when not announced. */
    val catchup: M3uCatchup? = null,
)

/**
 * Raw catch-up attributes (`catchup` / `catchup-type`, `catchup-days` / `tvg-rec` / `timeshift`,
 * `catchup-source`). [type] is kept as written; the app maps it to a known replay scheme.
 */
data class M3uCatchup(val type: String?, val days: Int, val source: String?)

/** Data from the `#EXTM3U` header line. */
data class M3uHeader(val epgUrls: List<String>, val catchup: M3uCatchup? = null)

enum class M3uIssueType {
    /** The file does not start with `#EXTM3U` (parsed anyway). */
    MISSING_HEADER,

    /** `#EXTINF` not followed by a URL. */
    ENTRY_WITHOUT_URL,

    /** URL line without a preceding `#EXTINF` (kept, name derived from the URL). */
    URL_WITHOUT_METADATA,

    /** Protocol YallTV cannot play (only http/https are supported). */
    UNSUPPORTED_URL,

    /** Line longer than the safety limit (skipped). */
    LINE_TOO_LONG,

    /** Entry without any usable name (a fallback name is used). */
    MISSING_NAME,
}

data class M3uIssue(val type: M3uIssueType, val lineNumber: Int)

data class M3uParseSummary(
    val header: M3uHeader?,
    val entries: Int,
    val issues: Map<M3uIssueType, Int>,
) {
    val invalidEntries: Int
        get() = (issues[M3uIssueType.ENTRY_WITHOUT_URL] ?: 0) +
            (issues[M3uIssueType.UNSUPPORTED_URL] ?: 0) +
            (issues[M3uIssueType.LINE_TOO_LONG] ?: 0)
}
