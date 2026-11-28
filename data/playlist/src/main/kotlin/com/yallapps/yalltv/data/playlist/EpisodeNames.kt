package com.yallapps.yalltv.data.playlist

/** "Show Name S01 E02 - Title" -> series "Show Name", season 1, episode 2, title "Title". */
data class EpisodeName(val seriesName: String, val season: Int, val episode: Int, val title: String?)

/**
 * Recognises episode naming conventions found in playlists: `S01E02`, `S1 E2`, `1x02`,
 * `Saison 1 Episode 2` / `Season 1 Episode 2`. Returns null for anything else (no guessing).
 */
object EpisodeNames {
    private val patterns = listOf(
        Regex("""^(.*?)[\s._\-]*\bS(\d{1,3})[\s._\-]*E(\d{1,4})\b(.*)$""", RegexOption.IGNORE_CASE),
        Regex("""^(.*?)[\s._\-]*\b(\d{1,2})x(\d{1,3})\b(.*)$""", RegexOption.IGNORE_CASE),
        Regex("""^(.*?)[\s._\-]*\b(?:Saison|Season|Temporada|Staffel)\s*(\d{1,3})[\s,._\-]*(?:[EÉé]pisode|Episode|Episodio|Folge|Ep\.?)\s*(\d{1,4})\b(.*)$""", RegexOption.IGNORE_CASE),
    )
    private val trimChars = charArrayOf(' ', '-', '_', '.', ':', '|', '–', '—')

    fun parse(name: String): EpisodeName? {
        for (pattern in patterns) {
            val match = pattern.find(name.trim()) ?: continue
            val (series, season, episode, rest) = match.destructured
            val seriesName = series.trim(*trimChars)
            if (seriesName.isEmpty()) continue
            return EpisodeName(
                seriesName = seriesName,
                season = season.toInt(),
                episode = episode.toInt(),
                title = rest.trim(*trimChars).ifEmpty { null },
            )
        }
        return null
    }
}
