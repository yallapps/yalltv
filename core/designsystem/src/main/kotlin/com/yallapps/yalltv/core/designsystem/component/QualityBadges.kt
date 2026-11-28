package com.yallapps.yalltv.core.designsystem.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yallapps.yalltv.core.designsystem.theme.YallShapes
import com.yallapps.yalltv.core.designsystem.theme.YallSpacing
import com.yallapps.yalltv.core.designsystem.theme.YallTheme

/** Small outlined labels such as "FHD" or "HEVC" next to a channel name. Renders nothing for an empty list. */
@Composable
fun QualityBadges(labels: List<String>, modifier: Modifier = Modifier, color: Color = YallTheme.colors.textSecondary) {
    if (labels.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(YallSpacing.xxs), verticalAlignment = Alignment.CenterVertically) {
        labels.forEach { label ->
            Text(
                text = label,
                style = YallTheme.typography.overline,
                color = color,
                maxLines = 1,
                modifier = Modifier
                    .border(1.dp, color.copy(alpha = 0.5f), YallShapes.small)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}
