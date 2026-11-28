package com.yallapps.yalltv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelFilterCodecTest {
    @Test
    fun `round trips every filter and tolerates garbage`() {
        listOf(ChannelFilter.All, ChannelFilter.Favorites, ChannelFilter.Recent, ChannelFilter.Category(42))
            .forEach { assertEquals(it, ChannelFilterCodec.decode(ChannelFilterCodec.encode(it))) }
        assertEquals(ChannelFilter.All, ChannelFilterCodec.decode(null))
        assertEquals(ChannelFilter.All, ChannelFilterCodec.decode("category:abc"))
        assertEquals(ChannelFilter.All, ChannelFilterCodec.decode("???"))
    }
}
