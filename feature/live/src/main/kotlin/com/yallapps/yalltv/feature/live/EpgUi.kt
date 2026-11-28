package com.yallapps.yalltv.feature.live

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.designsystem.component.ProgressLine
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import com.yallapps.yalltv.domain.model.NowNext
import com.yallapps.yalltv.domain.model.Programme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Emits the current time now and every [periodMillis]; drives "on now" and progress bars. */
internal fun minuteTicker(clock: Clock, periodMillis: Long = 30_000): Flow<Long> = flow {
    while (true) {
        emit(clock.nowEpochMillis())
        delay(periodMillis)
    }
}

/** Start of the local day [dayOffset] days after the day containing [now] (device timezone). */
internal fun localDayStart(now: Long, dayOffset: Int): Long = Calendar.getInstance().run {
    timeInMillis = now
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    add(Calendar.DAY_OF_YEAR, dayOffset)
    timeInMillis
}

/** Local "20:30" (or "8:30 PM") in the device timezone and locale. */
internal fun formatTime(epochMillis: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(epochMillis))

internal fun formatTimeRange(programme: Programme): String = "${formatTime(programme.startMillis)} – ${formatTime(programme.stopMillis)}"

/** "Now: title" with a progress bar, then "Next: title"; nothing when the channel has no guide. */
@Composable
internal fun NowNextLines(nowNext: NowNext, now: Long, modifier: Modifier = Modifier) {
    val current = nowNext.now
    val next = nowNext.next
    if (current == null && next == null) return
    Column(modifier) {
        if (current != null) {
            Text(
                stringResource(R.string.feature_live_now, current.title),
                style = YallTheme.typography.caption,
                color = YallTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(YallSpacing.xxs))
            ProgressLine(current.progressAt(now), Modifier.widthIn(max = 240.dp))
        }
        if (next != null) {
            Text(
                stringResource(R.string.feature_live_next, formatTime(next.startMillis), next.title),
                style = YallTheme.typography.caption,
                color = YallTheme.colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Now/next of a channel at time [at] (for progress bars). */
internal data class OnAir(val nowNext: NowNext, val at: Long) {
    companion object {
        val Empty = OnAir(NowNext.Empty, 0)
    }
}
