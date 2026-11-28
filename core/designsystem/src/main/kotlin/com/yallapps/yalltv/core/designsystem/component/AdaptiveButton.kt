package com.yallapps.yalltv.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yallapps.yalltv.core.designsystem.component.mobile.YallButton
import com.yallapps.yalltv.core.designsystem.component.mobile.YallButtonStyle
import com.yallapps.yalltv.core.designsystem.component.tv.TvButton
import com.yallapps.yalltv.core.designsystem.component.tv.TvButtonStyle

enum class ActionStyle { Primary, Secondary, Destructive }

/** Picks the TV (focus-driven) or mobile (touch) button so shared screens stay form-factor correct. */
@Composable
fun AdaptiveButton(
    text: String,
    onClick: () -> Unit,
    isTv: Boolean,
    modifier: Modifier = Modifier,
    style: ActionStyle = ActionStyle.Primary,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    if (isTv) {
        TvButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            icon = icon,
            style = when (style) {
                ActionStyle.Primary -> TvButtonStyle.Primary
                ActionStyle.Secondary -> TvButtonStyle.Secondary
                ActionStyle.Destructive -> TvButtonStyle.Destructive
            },
        )
    } else {
        YallButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            icon = icon,
            style = when (style) {
                ActionStyle.Primary -> YallButtonStyle.Primary
                ActionStyle.Secondary -> YallButtonStyle.Secondary
                ActionStyle.Destructive -> YallButtonStyle.Destructive
            },
        )
    }
}
