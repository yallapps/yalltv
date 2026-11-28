package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.yallapps.yalltv.core.designsystem.R
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/** Visual on/off indicator (non-interactive: the parent row handles the click/D-pad). */
@Composable
fun YallToggleIndicator(checked: Boolean, modifier: Modifier = Modifier) {
    val c = YallTheme.colors
    val reduceMotion = YallTheme.reduceMotion
    val stateText = stringResource(if (checked) R.string.yall_state_on else R.string.yall_state_off)
    val track by animateColorAsState(
        targetValue = if (checked) c.accent else c.surfaceHighlight,
        animationSpec = if (reduceMotion) snap() else tween(180),
        label = "track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = if (reduceMotion) snap() else tween(180),
        label = "thumb",
    )
    Box(
        modifier = modifier
            .semantics {
                role = Role.Switch
                stateDescription = stateText
            }
            .size(width = 48.dp, height = 28.dp)
            .background(track, YallShapes.pill)
            .padding(4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .size(20.dp)
                .background(if (checked) c.onAccent else c.textSecondary, CircleShape),
        )
    }
}
