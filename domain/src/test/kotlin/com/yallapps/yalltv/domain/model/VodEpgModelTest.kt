package com.yallapps.yalltv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VodEpgModelTest {

    @Test
    fun `progress is completed at 95 percent and resumable only once started`() {
        assertTrue(WatchProgress.of(95_000, 100_000).completed)
        assertFalse(WatchProgress.of(94_000, 100_000).completed)
        assertFalse(WatchProgress.of(20_000, 100_000).resumable) // < 30 s
        assertTrue(WatchProgress.of(40_000, 100_000).resumable)
        assertFalse(WatchProgress.of(99_000, 100_000).resumable)
        assertEquals(0.5f, WatchProgress.of(50_000, 100_000).fraction)
        assertFalse(WatchProgress.of(10, 0).completed) // unknown duration (live-like)
    }

    private fun programme(id: Long, start: Long, stop: Long) = Programme(id, "P$id", null, null, null, start, stop)

    @Test
    fun `now and next are picked from the schedule`() {
        val schedule = listOf(programme(1, 0, 100), programme(2, 100, 200), programme(3, 200, 300))
        assertEquals(NowNext(schedule[1], schedule[2]), NowNext.from(schedule, 150))
        assertEquals(NowNext(schedule[0], schedule[1]), NowNext.from(schedule, 0))
        assertEquals(NowNext(null, null), NowNext.from(schedule, 400))
    }

    @Test
    fun `gap in the schedule shows only the next programme`() {
        val schedule = listOf(programme(1, 0, 100), programme(2, 200, 300))
        val result = NowNext.from(schedule, 150)
        assertNull(result.now)
        assertEquals(schedule[1], result.next)
        assertEquals(0.5f, schedule[0].progressAt(50))
    }
}
