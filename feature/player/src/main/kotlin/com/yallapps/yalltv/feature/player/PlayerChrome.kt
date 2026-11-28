package com.yallapps.yalltv.feature.player

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.compose.material3.Text
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme
import kotlinx.coroutines.delay
import java.util.Date

/** One control of the player's button bar. */
internal class PlayerControl(
    val label: String,
    @DrawableRes val icon: Int,
    val onClick: () -> Unit,
    val primary: Boolean = false,
    val modifier: Modifier = Modifier,
)

/**
 * Round icon buttons; on TV the focused button's name is written under the bar, so the bar stays
 * light without losing what each button does. Every button keeps its name for accessibility.
 */
@Composable
internal fun PlayerControlBar(controls: List<PlayerControl>, isTv: Boolean, modifier: Modifier = Modifier) {
    var focusedLabel by remember { mutableStateOf<String?>(null) }
    Column(modifier, horizontalAlignment = Alignment.Start) {
        Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            controls.forEach { control ->
                PlayerIconButton(
                    control = control,
                    isTv = isTv,
                    onFocused = { focused -> if (focused) focusedLabel = control.label else if (focusedLabel == control.label) focusedLabel = null },
                )
            }
        }
        if (isTv) {
            Spacer(Modifier.height(YallSpacing.xs))
            Text(focusedLabel.orEmpty(), style = YallTheme.typography.caption, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
        }
    }
}

@Composable
private fun PlayerIconButton(control: PlayerControl, isTv: Boolean, onFocused: (Boolean) -> Unit) {
    val c = YallTheme.colors
    val size: Dp = if (control.primary) 60.dp else 48.dp
    val iconSize: Dp = if (control.primary) 28.dp else 22.dp
    val rest = if (control.primary) c.accent else Color.White.copy(alpha = 0.14f)
    val modifier = control.modifier
        .size(size)
        .semantics {
            contentDescription = control.label
            role = Role.Button
        }
    if (isTv) {
        Surface(
            onClick = control.onClick,
            modifier = modifier.onFocusChanged { onFocused(it.isFocused) },
            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = rest,
                contentColor = Color.White,
                focusedContainerColor = Color.White,
                focusedContentColor = c.background,
                pressedContainerColor = Color.White,
                pressedContentColor = c.background,
            ),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ControlIcon(control.icon, iconSize, LocalContentColor.current)
            }
        }
    } else {
        Box(
            modifier
                .clip(CircleShape)
                .background(rest)
                .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                .clickable(onClick = control.onClick),
            contentAlignment = Alignment.Center,
        ) {
            ControlIcon(control.icon, iconSize, Color.White)
        }
    }
}

@Composable
private fun ControlIcon(@DrawableRes icon: Int, size: Dp, tint: Color) {
    Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** Red "LIVE" pill. */
@Composable
internal fun LiveBadge(label: String) {
    Box(
        Modifier
            .background(YallTheme.colors.live, YallShapes.pill)
            .padding(horizontal = YallSpacing.xs, vertical = 2.dp),
    ) {
        Text(label, style = YallTheme.typography.overline, color = Color.White, maxLines = 1)
    }
}

/** Wall clock in the user's 12/24 h preference. */
@Composable
internal fun PlayerClock(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val format = remember(context) { DateFormat.getTimeFormat(context) }
    val time by produceState(initialValue = format.format(Date())) {
        while (true) {
            value = format.format(Date())
            delay(5_000)
        }
    }
    Text(time, style = YallTheme.typography.title, color = Color.White, modifier = modifier)
}

/** Progress bar on video: white-ish track, accent fill. */
@Composable
internal fun PlayerProgress(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(YallShapes.pill)
            .background(Color.White.copy(alpha = 0.22f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(height)
                .background(Brush.horizontalGradient(listOf(YallTheme.colors.accent, YallTheme.colors.accentBright)), YallShapes.pill),
        )
    }
}

/** Dark gradients behind the top and bottom chrome, so text reads on any picture. */
internal val TopScrim = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent))
internal val BottomScrim = Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black.copy(alpha = 0.92f))

/** Local "20:30" (or "8:30 PM") in the device timezone and locale. */
internal fun formatTimeOfDay(epochMillis: Long): String =
    java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(Date(epochMillis))
