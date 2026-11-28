package com.yallapps.yalltv.feature.live

import com.yallapps.yalltv.domain.model.Programme
import com.yallapps.yalltv.feature.live.GuideTimeline.SLOT_MILLIS
import com.yallapps.yalltv.feature.live.GuideTimeline.WINDOW_MILLIS
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

class GuideTimelineTest {

    private val original = TimeZone.getDefault()
    private val minute = 60_000L

    // 2023-11-14 00:00 in Paris.
    private val midnight = 1_699_916_400_000L

    @Before
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))

    @After
    fun tearDown() = TimeZone.setDefault(original)

    private fun programme(id: Long, startMin: Long, stopMin: Long) =
        Programme(id, "P$id", null, null, null, midnight + startMin * minute, midnight + stopMin * minute)

    @Test
    fun `windows start on local half hours`() {
        assertEquals(midnight + 20 * 60 * minute, GuideTimeline.floorSlot(midnight + (20 * 60 + 17) * minute))
        assertEquals(midnight + 20 * 60 * minute + SLOT_MILLIS, GuideTimeline.floorSlot(midnight + (20 * 60 + 30) * minute))
    }

    @Test
    fun `a target already in view keeps the window`() {
        val window = midnight + 20 * 60 * minute // 20:00-22:00
        assertEquals(window, GuideTimeline.revealForward(window, programme(1, 21 * 60, 21 * 60 + 30)))
        assertEquals(window, GuideTimeline.revealBackward(window, programme(1, 19 * 60, 20 * 60 + 30)))
    }

    @Test
    fun `moving right slides the window by whole slots, just enough to reveal the target`() {
        val window = midnight + 20 * 60 * minute // ends 22:00
        // Starts at 22:00: its first half hour needs one more slot.
        assertEquals(window + SLOT_MILLIS, GuideTimeline.revealForward(window, programme(1, 22 * 60, 23 * 60)))
        // Starts at 22:40: its first half hour ends 23:10, so the window must end 23:30 (three slots).
        assertEquals(window + 3 * SLOT_MILLIS, GuideTimeline.revealForward(window, programme(2, 22 * 60 + 40, 24 * 60)))
        // A 10-minute short only needs its 10 minutes in view.
        assertEquals(window + SLOT_MILLIS, GuideTimeline.revealForward(window, programme(3, 22 * 60, 22 * 60 + 10)))
    }

    @Test
    fun `moving left reveals the last half hour of the target`() {
        val window = midnight + 20 * 60 * minute
        // 17:00-19:45: last 30 minutes start 19:15, so the window starts 19:00.
        assertEquals(midnight + 19 * 60 * minute, GuideTimeline.revealBackward(window, programme(1, 17 * 60, 19 * 60 + 45)))
    }

    @Test
    fun `neighbours follow the row's order`() {
        val row = listOf(programme(1, 0, 60), programme(2, 60, 90), programme(3, 120, 180))
        assertEquals(2L, GuideTimeline.next(row, row[0])?.id)
        assertEquals(3L, GuideTimeline.next(row, row[1])?.id) // gap of 30 minutes is skipped
        assertNull(GuideTimeline.next(row, row[2]))
        assertEquals(2L, GuideTimeline.previous(row, row[2])?.id)
        assertNull(GuideTimeline.previous(row, row[0]))
    }

    @Test
    fun `only programmes overlapping the window are visible`() {
        val row = listOf(programme(1, 0, 60), programme(2, 60, 90), programme(3, 90, 300))
        val visible = GuideTimeline.visible(row, midnight + 60 * minute)
        assertEquals(listOf(2L, 3L), visible.map { it.id })
    }

    @Test
    fun `the window stays within the replay days and the stored guide`() {
        val now = midnight + 15 * 60 * minute
        val bounds = GuideTimeline.bounds(now)
        assertEquals(localDayStart(now, -7), bounds.first)
        assertEquals(localDayStart(now, GuideViewModel.MAX_DAY_OFFSET + 1) - WINDOW_MILLIS, bounds.last)
    }
}
