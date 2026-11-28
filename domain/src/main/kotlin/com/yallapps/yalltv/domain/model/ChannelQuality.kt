package com.yallapps.yalltv.domain.model

/**
 * Quality badges read from a channel name ("Arena Sport FHD", "Cinema 4K HEVC", "News | HD"), so channels
 * with the same name can be told apart. At most one resolution badge, then the codec when it is named.
 */
object ChannelQuality {

    private val separators = Regex("[^A-Za-z0-9+]+")

    fun badges(name: String): List<String> {
        val tokens = name.uppercase().split(separators).filter { it.isNotEmpty() }.toSet()
        val resolution = when {
            "8K" in tokens || "4320P" in tokens -> "8K"
            "4K" in tokens || "UHD" in tokens || "2160P" in tokens -> "4K"
            "FHD" in tokens || "1080P" in tokens || "1080" in tokens || "FULLHD" in tokens -> "FHD"
            "HD" in tokens || "720P" in tokens || "720" in tokens -> "HD"
            "SD" in tokens || "480P" in tokens || "576P" in tokens -> "SD"
            else -> null
        }
        val codec = when {
            "HEVC" in tokens || "H265" in tokens || "X265" in tokens -> "HEVC"
            else -> null
        }
        return listOfNotNull(resolution, codec)
    }
}
