package com.yallapps.yalltv.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelNavigatorTest {
    private val navigator = ChannelNavigator(listOf(10L, 20L, 30L))

    @Test
    fun `moves and wraps around`() {
        assertEquals(20L, navigator.next(10))
        assertEquals(10L, navigator.next(30))
        assertEquals(30L, navigator.previous(10))
        assertEquals(10L, navigator.previous(20))
    }

    @Test
    fun `positions are one based`() {
        assertEquals(1, navigator.positionOf(10))
        assertEquals(3, navigator.positionOf(30))
        assertNull(navigator.positionOf(99))
    }

    @Test
    fun `unknown channel jumps to the start, single channel cannot zap`() {
        assertEquals(10L, navigator.next(99))
        assertNull(ChannelNavigator(listOf(1L)).next(1))
        assertNull(ChannelNavigator(emptyList()).previous(1))
    }

    @Test
    fun `number zapping picks the channel at a one based position`() {
        assertEquals(10L, navigator.at(1))
        assertEquals(30L, navigator.at(3))
        assertNull(navigator.at(0))
        assertNull(navigator.at(4))
    }
}
