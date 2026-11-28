package com.yallapps.yalltv.feature.live

import com.yallapps.yalltv.domain.model.Programme

/**
 * Time maths of the TV guide grid. The grid shows a fixed window ([WINDOW_MILLIS]) that starts on a
 * local half-hour ([SLOT_MILLIS]); moving left/right through programmes slides the window by whole
 * slots, just enough to reveal the programme receiving focus.
 */
internal object GuideTimeline {
    const val SLOT_MILLIS = 30L * 60 * 1000
    const val WINDOW_MILLIS = 4 * SLOT_MILLIS

    /** Programmes are loaded this far around the window, so the neighbours of edge cells are known. */
    const val MARGIN_MILLIS = 6L * 60 * 60 * 1000

    /** Start of the local half-hour containing [time] (device timezone). */
    fun floorSlot(time: Long): Long {
        val dayStart = localDayStart(time, 0)
        return dayStart + (time - dayStart) / SLOT_MILLIS * SLOT_MILLIS
    }

    /** Earliest and latest window starts: the past days kept for replay to the end of the stored guide. */
    fun bounds(now: Long): LongRange =
        localDayStart(now, GuideViewModel.MIN_DAY_OFFSET)..(localDayStart(now, GuideViewModel.MAX_DAY_OFFSET + 1) - WINDOW_MILLIS)

    /** How much of a programme must be on screen for it to count as revealed. */
    private fun visiblePart(programme: Programme): Long =
        (programme.stopMillis - programme.startMillis).coerceIn(1, SLOT_MILLIS)

    /** Window start after moving right onto [target]: unchanged when its start is already in view. */
    fun revealForward(windowStart: Long, target: Programme): Long {
        val needed = target.startMillis + visiblePart(target) - (windowStart + WINDOW_MILLIS)
        if (needed <= 0) return windowStart
        return windowStart + (needed + SLOT_MILLIS - 1) / SLOT_MILLIS * SLOT_MILLIS
    }

    /** Window start after moving left onto [target]: unchanged when its end is already in view. */
    fun revealBackward(windowStart: Long, target: Programme): Long {
        val from = target.stopMillis - visiblePart(target)
        return if (from >= windowStart) windowStart else floorSlot(from)
    }

    /** Programme after [current] in a chronological row, or null. */
    fun next(row: List<Programme>, current: Programme): Programme? =
        row.firstOrNull { it.startMillis >= current.stopMillis && it.id != current.id }

    /** Programme before [current] in a chronological row, or null. */
    fun previous(row: List<Programme>, current: Programme): Programme? =
        row.lastOrNull { it.stopMillis <= current.startMillis && it.id != current.id }

    /** Programmes of [row] that overlap the window starting at [windowStart]. */
    fun visible(row: List<Programme>, windowStart: Long): List<Programme> =
        row.filter { it.stopMillis > windowStart && it.startMillis < windowStart + WINDOW_MILLIS }
}
