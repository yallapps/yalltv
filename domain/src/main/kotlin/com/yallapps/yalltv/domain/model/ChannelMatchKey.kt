package com.yallapps.yalltv.domain.model

/**
 * Tolerant identity of a channel name for guide matching: "FR | TF1 HD", "TF1 FHD" and "tf1" all
 * give "tf1". Country prefixes, quality/codec tags and punctuation are ignored; "+1" is kept
 * because a time-shifted channel is a different programme schedule.
 */
object ChannelMatchKey {
    private val countryPrefix = Regex("""^\s*[\[(|]?\s*[a-z]{2,3}\s*[\])|:]\s*""")
    private val qualityTokens = Regex(
        """\b(hd|fhd|uhd|sd|hq|lq|4k|8k|hevc|h265|h\.265|h264|h\.264|1080p|1080i|720p|576p|50fps|60fps|backup|vip|raw|multi|hdr)\b""",
    )
    private val bracketed = Regex("""[\[(][^\])]*[\])]""")

    fun of(name: String): String? {
        var text = SearchText.normalize(name)
        text = countryPrefix.replace(text, "")
        text = bracketed.replace(text, " ")
        text = qualityTokens.replace(text, " ")
        text = text.replace("+", " plus ")
        val key = text.filter { it.isLetterOrDigit() }
        return key.ifEmpty { null }
    }
}
