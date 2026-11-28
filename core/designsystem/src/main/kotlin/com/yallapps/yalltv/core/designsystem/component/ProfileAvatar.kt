package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yallapps.yalltv.core.designsystem.R
import com.yallapps.yalltv.core.designsystem.component.tv.TvToggleRow
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/** Profile colours, chosen for contrast with white initials on dark backgrounds. */
val ProfileColors = listOf(
    Color(0xFFE0782F),
    Color(0xFF2F8FE0),
    Color(0xFF3BA55C),
    Color(0xFFB04FD1),
    Color(0xFFD9475A),
    Color(0xFF1F9E9A),
)

/** Display name of a profile; the default profile has a blank name until renamed. */
@Composable
fun profileDisplayName(name: String): String = name.ifBlank { stringResource(R.string.yall_profile_default_name) }

@Composable
fun ProfileAvatar(name: String, colorIndex: Int, modifier: Modifier = Modifier, size: Dp = 64.dp) {
    val displayName = profileDisplayName(name)
    Box(
        modifier
            .size(size)
            .background(ProfileColors[colorIndex.mod(ProfileColors.size)], CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = displayName.trim().take(1).uppercase(),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.42f).sp,
        )
    }
}

/** Boolean setting row: whole-row D-pad target on TV, switch on mobile. */
@Composable
fun AdaptiveToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isTv: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    if (isTv) {
        TvToggleRow(title = title, checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, subtitle = subtitle)
        return
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = YallSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = YallTheme.typography.body, color = YallTheme.colors.textPrimary)
            subtitle?.let { Text(it, style = YallTheme.typography.caption, color = YallTheme.colors.textSecondary) }
        }
        Spacer(Modifier.width(YallSpacing.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = YallTheme.colors.accent, checkedThumbColor = YallTheme.colors.onAccent),
        )
    }
}
