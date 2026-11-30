package com.yallapps.yalltv.core.designsystem.component.tv

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.yallapps.yalltv.core.designsystem.component.YallToggleIndicator
import com.yallapps.yalltv.core.designsystem.theme.TvLayout
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

enum class TvButtonStyle { Primary, Secondary, Destructive }

/** Overscan-safe padding for full-screen TV content. */
fun Modifier.tvSafePadding(): Modifier = padding(TvLayout.contentPadding)

@Composable
internal fun focusedScale(): Float = if (YallTheme.reduceMotion) 1f else TvLayout.FOCUSED_SCALE

/** Tinted icon that follows the TV content colour (which changes on focus). */
@Composable
fun TvIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Image(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = modifier.size(24.dp),
        colorFilter = ColorFilter.tint(tint),
    )
}

/** D-pad button: tonal at rest, filled and slightly enlarged when focused. */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TvButtonStyle = TvButtonStyle.Primary,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val c = YallTheme.colors
    // Primary is always the strong call to action; focus brightens it. Secondary turns white on focus
    // (maximum contrast from the couch), Destructive turns red only when focused.
    val (rest, restContent, focus, focusContent) = when (style) {
        TvButtonStyle.Primary -> listOf(c.accent, c.onAccent, c.accentBright, c.onAccent)
        TvButtonStyle.Secondary -> listOf(c.textPrimary.copy(alpha = 0.10f), c.textPrimary, c.textPrimary, c.background)
        TvButtonStyle.Destructive -> listOf(c.textPrimary.copy(alpha = 0.06f), c.error, c.error, c.background)
    }
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        scale = ButtonDefaults.scale(focusedScale = focusedScale()),
        shape = ButtonDefaults.shape(shape = YallShapes.pill),
        glow = ButtonDefaults.glow(focusedGlow = Glow(elevationColor = c.accent.copy(alpha = 0.55f), elevation = 14.dp)),
        colors = ButtonDefaults.colors(
            containerColor = rest,
            contentColor = restContent,
            focusedContainerColor = focus,
            focusedContentColor = focusContent,
            pressedContainerColor = focus,
            pressedContentColor = focusContent,
        ),
        contentPadding = PaddingValues(horizontal = YallSpacing.lg, vertical = YallSpacing.sm),
    ) {
        if (icon != null) {
            TvIcon(icon, Modifier.size(20.dp))
            Spacer(Modifier.width(YallSpacing.xs))
        }
        Text(text, style = YallTheme.typography.label)
    }
}

/** Focusable card: accent ring, soft accent glow and zoom on focus (zoom disabled with reduce-motion). */
@Composable
fun TvFocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = YallShapes.large,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = YallTheme.colors
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = c.surfaceElevated,
            contentColor = c.textPrimary,
            focusedContainerColor = c.surfaceHighlight,
            focusedContentColor = c.textPrimary,
            pressedContainerColor = c.surfaceHighlight,
            pressedContentColor = c.textPrimary,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale()),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(elevationColor = c.accent.copy(alpha = 0.45f), elevation = 18.dp)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(TvLayout.focusBorderWidth, c.focusRing), shape = shape),
        ),
        content = content,
    )
}

/** Settings-style row: icon, title, optional subtitle and trailing content. */
@Composable
fun TvListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes icon: Int? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    TvFocusCard(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = YallShapes.medium) {
        Row(
            modifier = Modifier.padding(horizontal = YallSpacing.lg, vertical = YallSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                TvIcon(icon, tint = YallTheme.colors.accent)
                Spacer(Modifier.width(YallSpacing.md))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = YallTheme.typography.title, color = YallTheme.colors.textPrimary)
                if (subtitle != null) {
                    Text(subtitle, style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary)
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(YallSpacing.md))
                trailing()
            }
        }
    }
}

/** Toggle row for boolean preferences; the whole row is the D-pad target. */
@Composable
fun TvToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes icon: Int? = null,
) {
    TvListRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        trailing = { YallToggleIndicator(checked = checked) },
    )
}

/**
 * Confirmation dialog. Initial focus goes to the safe (dismiss) action; a null [dismissLabel] shows the confirm
 * button only, which then takes the focus.
 */
@Composable
fun TvConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    val initialFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .background(YallTheme.colors.surfaceElevated, YallShapes.large)
                .padding(YallSpacing.xl),
        ) {
            Text(title, style = YallTheme.typography.headline, color = YallTheme.colors.textPrimary)
            Spacer(Modifier.height(YallSpacing.sm))
            Text(message, style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
            Spacer(Modifier.height(YallSpacing.xl))
            Row(horizontalArrangement = Arrangement.spacedBy(YallSpacing.md)) {
                if (dismissLabel != null) {
                    TvButton(
                        text = dismissLabel,
                        onClick = onDismiss,
                        style = TvButtonStyle.Secondary,
                        modifier = Modifier.focusRequester(initialFocus),
                    )
                }
                TvButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    style = if (destructive) TvButtonStyle.Destructive else TvButtonStyle.Primary,
                    modifier = if (dismissLabel == null) Modifier.focusRequester(initialFocus) else Modifier,
                )
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { initialFocus.requestFocus() } }
}

/** Horizontal section title used above TV rows. */
@Composable
fun TvSectionTitle(text: String, modifier: Modifier = Modifier) {
    Box(modifier.padding(bottom = YallSpacing.sm)) {
        Text(text, style = YallTheme.typography.title, color = YallTheme.colors.textSecondary)
    }
}
