package com.yallapps.yalltv.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.yallapps.yalltv.core.designsystem.R
import com.yallapps.yalltv.core.designsystem.icon.YallIcons
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/**
 * Centered message for screens without content yet. [action] receives a form-factor
 * specific button (TV or mobile) supplied by the caller; omit it when no real action exists.
 */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = YallIcons.Playlist,
    iconTint: Color = YallTheme.colors.accent,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = YallTheme.colors
    val typography = YallTheme.typography
    Column(
        modifier = modifier
            .widthIn(max = 560.dp)
            .padding(YallSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(iconTint.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(YallSpacing.lg))
        }
        Text(text = title, style = typography.headline, color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(YallSpacing.xs))
        Text(text = message, style = typography.body, color = colors.textSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(YallSpacing.lg))
            action()
        }
    }
}

/** Error variant of [EmptyState]. Messages must be actionable and never contain raw URLs or credentials. */
@Composable
fun ErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    EmptyState(
        title = title,
        message = message,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        icon = YallIcons.Warning,
        iconTint = YallTheme.colors.error,
        action = action,
    )
}

/** Three-dot loader in the accent colour; static when reduce-motion is on. */
@Composable
fun LoadingIndicator(
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val colors = YallTheme.colors
    val reduceMotion = YallTheme.reduceMotion
    val description = label ?: stringResource(R.string.yall_loading)
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.xs)) {
            val transition = rememberInfiniteTransition(label = "loading")
            repeat(3) { index ->
                val alpha by transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 600, delayMillis = index * 150),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "dot$index",
                )
                Box(
                    Modifier
                        .size(12.dp)
                        .alpha(if (reduceMotion) 0.8f else alpha)
                        .background(colors.accent, CircleShape),
                )
            }
        }
        if (label != null) {
            Spacer(Modifier.height(YallSpacing.md))
            Text(text = label, style = YallTheme.typography.label, color = colors.textSecondary)
        }
    }
}
