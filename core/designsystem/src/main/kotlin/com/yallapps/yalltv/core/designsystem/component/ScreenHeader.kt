package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/** Screen title (+ optional subtitle), exposed as a heading to accessibility services. */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier) {
        Text(
            text = title,
            style = YallTheme.typography.headline,
            color = YallTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        if (subtitle != null) {
            Spacer(Modifier.height(YallSpacing.xxs))
            Text(text = subtitle, style = YallTheme.typography.body, color = YallTheme.colors.textSecondary)
        }
    }
}

/** Section label inside a screen (e.g. "Privacy"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = YallTheme.typography.caption,
        color = YallTheme.colors.accent,
        modifier = modifier.semantics { heading() },
    )
}
