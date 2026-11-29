package com.yallapps.yalltv.core.player.timeshift

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class TimeshiftBufferTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_000L

    private fun buffer(max: Long = 1_000, chunk: Long = 10) = TimeshiftBuffer(folder.newFolder(), max, chunk) { now }

    private fun TimeshiftBuffer.readAll(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val bytes = ByteArray(7)
        while (true) {
            val n = reader.read(bytes, 0, bytes.size)
            if (n < 0) return out.toByteArray()
            out.write(bytes, 0, n)
        }
    }

    @Test
    fun `reads back everything written across chunks, then ends once finished`() {
        val buffer = buffer()
        val data = ByteArray(35) { it.toByte() }
        buffer.write(data, 0, 20)
        buffer.write(data, 20, 15)
        buffer.finish()
        assertArrayEquals(data, buffer.readAll())
    }

    @Test
    fun `oldest chunks are dropped beyond the size limit and the reader skips to the oldest data left`() {
        val buffer = buffer(max = 30, chunk = 10)
        val data = ByteArray(60) { it.toByte() }
        for (start in 0 until 60 step 10) buffer.write(data, start, 10)
        buffer.finish()
        assertTrue(buffer.storedBytes() <= 30)
        assertArrayEquals(data.copyOfRange(30, 60), buffer.readAll())
    }

    @Test
    fun `a reader waiting for data wakes up when the recorder writes`() {
        val buffer = buffer()
        val pool = Executors.newSingleThreadExecutor()
        val pending = pool.submit<Int> { buffer.reader.read(ByteArray(8), 0, 8) }
        Thread.sleep(100)
        buffer.write(byteArrayOf(1, 2, 3), 0, 3)
        assertEquals(3, pending.get(2, TimeUnit.SECONDS))
        buffer.close()
        assertEquals(-1, buffer.reader.read(ByteArray(8), 0, 8))
        pool.shutdown()
    }

    @Test
    fun `delay is the age of the chunk being read`() {
        val buffer = buffer(chunk = 10)
        buffer.write(ByteArray(10), 0, 10)
        now += 30_000
        buffer.write(ByteArray(10), 0, 10)
        now += 5_000
        assertEquals(35_000, buffer.delayMillis())
        buffer.reader.read(ByteArray(10), 0, 10)
        buffer.reader.read(ByteArray(10), 0, 10) // now on the second chunk
        assertEquals(5_000, buffer.delayMillis())
    }
}
