package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.database.entity.ChannelEntity
import com.yallapps.yalltv.data.playlist.M3uCatchup
import com.yallapps.yalltv.domain.model.CatchupType
import java.util.Calendar
import java.util.TimeZone

/**
 * Builds replay (catch-up) URLs for M3U channels, following the conventions of Kodi IPTV Simple
 * that most providers target. Pure functions: no I/O, times are passed in.
 *
 * Template placeholders (in `catchup-source`):
 * - `{utc}`, `${start}`, `{start}`: start time, epoch seconds; `{utcend}`, `${end}`, `{end}`: end;
 *   `{lutc}`, `${now}`, `{now}`, `${timestamp}`, `{timestamp}`: current time;
 * - `{duration}` (seconds) and `{duration:N}` (divided by N, e.g. 60 for minutes);
 *   `{offset}` / `${offset}` (seconds since the start) and `{offset:N}`;
 * - `{Y}`, `{m}`, `{d}`, `{H}`, `{M}`, `{S}`: start time in the device zone;
 * - `{utc:FMT}`, `{start:FMT}`, `{utcend:FMT}`, `{end:FMT}`, `{lutc:FMT}`, `{now:FMT}`: time formatted in
 *   UTC with the letters Y m d H M S (e.g. `{utc:Y-m-d H:M:S}`).
 */
internal object CatchupUrls {

    /** Scheme of an M3U channel: the declared type, else guessed from the source template. */
    fun typeForM3u(catchup: M3uCatchup): CatchupType? {
        val source = catchup.source
        val absolute = source != null && (source.startsWith("http://", true) || source.startsWith("https://", true))
        return when (val declared = CatchupType.fromM3u(catchup.type)) {
            // "default" with a relative template is how many playlists write "append".
            CatchupType.DEFAULT -> when {
                source == null -> null
                absolute -> CatchupType.DEFAULT
                else -> CatchupType.APPEND
            }
            CatchupType.APPEND -> if (source == null) null else CatchupType.APPEND
            null -> when {
                source == null -> null
                absolute -> CatchupType.DEFAULT
                else -> CatchupType.APPEND
            }
            else -> declared
        }
    }

    /**
     * Replay URL for an M3U channel, or null when this scheme cannot address the stream.
     * [startMillis]/[stopMillis] bound the programme; [nowMillis] is the current time.
     */
    fun m3u(
        type: CatchupType,
        liveUrl: String,
        source: String?,
        startMillis: Long,
        stopMillis: Long,
        nowMillis: Long,
        deviceZone: TimeZone = TimeZone.getDefault(),
    ): String? {
        val times = Times(startMillis, stopMillis, nowMillis, deviceZone)
        return when (type) {
            CatchupType.DEFAULT -> source?.let { fill(it, times) }
            CatchupType.APPEND -> source?.let { liveUrl + fill(it, times) }
            CatchupType.SHIFT -> liveUrl + (if ('?' in liveUrl) "&" else "?") + "utc=${times.start}&lutc=${times.now}"
            CatchupType.FLUSSONIC -> flussonic(liveUrl, times)
            CatchupType.XC -> xc(liveUrl, times)
            CatchupType.XTREAM -> null // built from the Xtream credentials, see XtreamClient.timeshiftUrl
        }
    }

    private class Times(startMillis: Long, stopMillis: Long, nowMillis: Long, val zone: TimeZone) {
        val start = startMillis / 1000
        val end = maxOf(stopMillis, startMillis) / 1000
        val now = nowMillis / 1000
        val duration = end - start
        val offset = (now - start).coerceAtLeast(0)
    }

    private val placeholder = Regex("""\$?\{([A-Za-z]+)(?::([^}]*))?\}""")

    private fun fill(template: String, t: Times): String = placeholder.replace(template) { match ->
        val name = match.groupValues[1]
        val arg = match.groupValues[2].ifEmpty { null }
        when (name.lowercase().takeIf { name.length > 1 } ?: name) {
            "utc", "start" -> arg?.let { format(t.start, it) } ?: t.start.toString()
            "utcend", "end" -> arg?.let { format(t.end, it) } ?: t.end.toString()
            "lutc", "now", "timestamp" -> arg?.let { format(t.now, it) } ?: t.now.toString()
            "duration" -> divide(t.duration, arg)
            "offset" -> divide(t.offset, arg)
            "Y" -> local(t, Calendar.YEAR)
            "m" -> local(t, Calendar.MONTH)
            "d" -> local(t, Calendar.DAY_OF_MONTH)
            "H" -> local(t, Calendar.HOUR_OF_DAY)
            "M" -> local(t, Calendar.MINUTE)
            "S" -> local(t, Calendar.SECOND)
            else -> match.value
        }
    }

    private fun divide(seconds: Long, divisor: String?): String {
        val by = divisor?.toLongOrNull()?.takeIf { it > 0 } ?: 1
        return (seconds / by).toString()
    }

    private fun local(t: Times, field: Int): String {
        val calendar = Calendar.getInstance(t.zone).apply { timeInMillis = t.start * 1000 }
        return when (field) {
            Calendar.YEAR -> calendar.get(field).toString()
            Calendar.MONTH -> pad(calendar.get(field) + 1)
            else -> pad(calendar.get(field))
        }
    }

    /** Formats epoch [seconds] in UTC: Y = year, m d H M S = two digits, other characters kept. */
    private fun format(seconds: Long, pattern: String): String {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = seconds * 1000 }
        return buildString {
            pattern.forEach { ch ->
                append(
                    when (ch) {
                        'Y' -> c.get(Calendar.YEAR).toString()
                        'm' -> pad(c.get(Calendar.MONTH) + 1)
                        'd' -> pad(c.get(Calendar.DAY_OF_MONTH))
                        'H' -> pad(c.get(Calendar.HOUR_OF_DAY))
                        'M' -> pad(c.get(Calendar.MINUTE))
                        'S' -> pad(c.get(Calendar.SECOND))
                        else -> ch.toString()
                    },
                )
            }
        }
    }

    private fun pad(value: Int) = value.toString().padStart(2, '0')

    private val flussonicHls = Regex("""^(.*)/(index|video|mono)(\.m3u8|-[^/]*\.m3u8)(\?.*)?$""", RegexOption.IGNORE_CASE)
    private val flussonicTs = Regex("""^(.*)/mpegts(\?.*)?$""", RegexOption.IGNORE_CASE)

    /** `…/index.m3u8` → `…/index-<start>-<duration>.m3u8`; `…/mpegts` → `…/timeshift_abs-<start>.ts`. */
    private fun flussonic(url: String, t: Times): String? {
        flussonicHls.matchEntire(url)?.let { m ->
            val (base, kind, _, query) = m.destructured
            return "$base/$kind-${t.start}-${t.duration}.m3u8$query"
        }
        flussonicTs.matchEntire(url)?.let { m ->
            val (base, query) = m.destructured
            return "$base/timeshift_abs-${t.start}.ts$query"
        }
        return null
    }

    private val xcLive = Regex("""^(https?://[^/]+)/(?:live/)?([^/]+)/([^/]+)/(\d+)(?:\.[A-Za-z0-9]+)?(\?.*)?$""", RegexOption.IGNORE_CASE)

    /** Xtream-style live URL → `/timeshift/<user>/<pass>/<minutes>/<Y-m-d:H-M>/<id>.ts` (device zone). */
    private fun xc(url: String, t: Times): String? {
        val m = xcLive.matchEntire(url) ?: return null
        val (host, user, pass, id, query) = m.destructured
        val minutes = (t.duration / 60).coerceAtLeast(1)
        val c = Calendar.getInstance(t.zone).apply { timeInMillis = t.start * 1000 }
        val start = "${c.get(Calendar.YEAR)}-${pad(c.get(Calendar.MONTH) + 1)}-${pad(c.get(Calendar.DAY_OF_MONTH))}:" +
            "${pad(c.get(Calendar.HOUR_OF_DAY))}-${pad(c.get(Calendar.MINUTE))}"
        return "$host/timeshift/$user/$pass/$minutes/$start/$id.ts$query"
    }
}

/** Fills an M3U channel's replay columns; channels without a usable scheme keep none. */
internal fun ChannelEntity.withCatchup(catchup: M3uCatchup?): ChannelEntity {
    val type = catchup?.let(CatchupUrls::typeForM3u) ?: return this
    return copy(catchupType = type.name, catchupDays = catchup.days, catchupSource = catchup.source)
}
