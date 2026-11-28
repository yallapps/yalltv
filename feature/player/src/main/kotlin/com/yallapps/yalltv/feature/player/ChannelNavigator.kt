package com.yallapps.yalltv.feature.player

/** Channel up/down within the list the user came from, wrapping around at both ends. */
class ChannelNavigator(private val ids: List<Long>) {

    val size: Int get() = ids.size

    /** 1-based position of [channelId], or null if it is not part of the list. */
    fun positionOf(channelId: Long): Int? = ids.indexOf(channelId).takeIf { it >= 0 }?.plus(1)

    fun next(channelId: Long): Long? = step(channelId, +1)

    fun previous(channelId: Long): Long? = step(channelId, -1)

    /** Channel at 1-based [position] (number zapping), or null outside the list. */
    fun at(position: Int): Long? = ids.getOrNull(position - 1)

    private fun step(channelId: Long, delta: Int): Long? {
        if (ids.size < 2) return null
        val index = ids.indexOf(channelId)
        if (index < 0) return ids.first()
        return ids[(index + delta).mod(ids.size)]
    }
}
