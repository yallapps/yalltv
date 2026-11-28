package com.yallapps.yalltv.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class HexTest {

    @Test
    fun `round trips all byte values`() {
        val bytes = ByteArray(256) { it.toByte() }
        assertArrayEquals(bytes, Hex.decode(Hex.encode(bytes)))
    }

    @Test
    fun `encodes lowercase`() {
        assertEquals("00ff7f80", Hex.encode(byteArrayOf(0, -1, 127, -128)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects odd length`() {
        Hex.decode("abc")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects non hex digits`() {
        Hex.decode("zz")
    }
}
